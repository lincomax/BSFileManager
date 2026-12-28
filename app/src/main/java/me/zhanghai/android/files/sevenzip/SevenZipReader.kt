/*
 * BS: lists a 7z archive and reads the files in it, with 7-Zip writing them to its output.
 *
 * Files in a 7z archive are packed together in blocks, and getting to one means unpacking all of
 * its block that comes before it. Starting over for every file would take forever when extracting a
 * lot of them, so once files are being read one after another, 7-Zip is told to unpack the whole
 * folder and then just waits for the next one to be read.
 *
 * Every file is checked against its checksum before its last bytes are handed out.
 */

package me.zhanghai.android.files.sevenzip

import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeParseException
import java.util.Timer
import java.util.zip.CRC32
import kotlin.concurrent.schedule

/** @param mode the likes of -rw-r--r--, or null if the archive doesn't have it */
class SevenZipEntry(
    val path: String,
    val isDirectory: Boolean,
    val size: Long,
    val lastModifiedTime: Instant?,
    val lastAccessTime: Instant?,
    val creationTime: Instant?,
    val mode: String?,
    val isEncrypted: Boolean,
    val isSupported: Boolean,
    internal val checksum: Long?,
    internal val block: String?
)

/**
 * @param entries for a zip archive, none of them can be encrypted
 * @param password can be changed until it's known to be right, and is null if there is none yet
 * @param isPasswordRight whether [password] was already needed to list the archive
 */
class SevenZipReader(
    private val sevenZip: SevenZip,
    private val archiveFile: File,
    entries: List<SevenZipEntry>,
    password: String?,
    isPasswordRight: Boolean,
    private val format: SevenZipFormat = SevenZipFormat.SEVEN_Z
) : Closeable {
    private val lock = Any()

    private var password = password

    private var isPasswordRight = isPasswordRight

    /** The files that have any content, in the order 7-Zip unpacks them */
    private val files = entries.filter { !it.isDirectory && it.size > 0 }

    private val fileIndices = files.withIndex().associate { (index, entry) -> entry to index }

    /** How much there is to unpack before a file, and before its block */
    private val offsets = LongArray(files.size)
    private val blockOffsets = LongArray(files.size)

    init {
        var offset = 0L
        for ((index, entry) in files.withIndex()) {
            offsets[index] = offset
            blockOffsets[index] =
                if (index > 0 && entry.block == files[index - 1].block) {
                    blockOffsets[index - 1]
                } else {
                    offset
                }
            offset += entry.size
        }
    }

    /**
     * Everything in the archive, with folders where their first file is, so that walking through
     * all of them comes across the files in the order 7-Zip unpacks them
     */
    val entries: List<SevenZipEntry>

    init {
        val firstFileIndices = mutableMapOf<String, Int>()
        for ((index, entry) in files.withIndex()) {
            for (directory in entry.path.ancestors) {
                if (directory in firstFileIndices) {
                    break
                }
                firstFileIndices[directory] = index
            }
        }
        this.entries = entries.sortedWith(
            compareBy(
                { fileIndices[it] ?: firstFileIndices[it.path] ?: Int.MAX_VALUE },
                { it.path.length }
            )
        )
    }

    private var lastReadIndex = -1

    /** What it cost to get to the start of files one by one, since the last whole folder */
    private var wastedSize = 0L

    /**
     * Whether 7-Zip has to be started for each file, because it can't be told where one ends when
     * it writes less than it should for a damaged one, or when there's no checksum to notice that
     */
    private var isSingleOnly = files.any { it.checksum == null }

    private var idleRun: Run? = null

    private var isClosed = false

    /** Nothing happens before the first read, which can take a while and be interrupted */
    fun newInputStream(entry: SevenZipEntry, password: String?): InputStream {
        synchronized(lock) {
            if (!isPasswordRight) {
                this.password = password
            }
        }
        return if (entry.size > 0) {
            EntryInputStream(fileIndices.getValue(entry))
        } else {
            ByteArray(0).inputStream()
        }
    }

    override fun close() {
        val run = synchronized(lock) {
            isClosed = true
            idleRun.also { idleRun = null }
        }
        run?.close()
    }

    /** Has 7-Zip at the start of the file */
    @Throws(IOException::class)
    private fun startReading(index: Int): Run {
        takeIdleRun(index)?.let { return it }
        findDirectoryToRead(index)?.let { directory ->
            val run = Run(directory)
            if (run.trySkipTo(index)) {
                return run
            }
            run.close()
        }
        val run = Run(index)
        var isSuccessful = false
        try {
            if (run.trySkipTo(index)) {
                isSuccessful = true
                return run
            }
            // Throws if there's an actual problem.
            run.process.waitForSuccess()
        } finally {
            if (!isSuccessful) {
                run.close()
            }
        }
        // 7-Zip didn't find the file by its name, because it has a line break or so. This doesn't
        // depend on names at all.
        val fullRun = Run("")
        if (fullRun.trySkipTo(index)) {
            return fullRun
        }
        fullRun.close()
        throw SevenZipException("Cannot find ${files[index].path} in the archive")
    }

    private fun takeIdleRun(index: Int): Run? {
        val (run, password) = synchronized(lock) { idleRun.also { idleRun = null } to password }
        run ?: return null
        if (run.password == password && run.isWorthSkippingTo(index) && run.trySkipTo(index)) {
            return run
        }
        run.close()
        return null
    }

    /** @param index the file that was just read from it */
    private fun giveBack(run: Run, index: Int) {
        val runToClose = synchronized(lock) {
            lastReadIndex = index
            if (files[index].isEncrypted) {
                isPasswordRight = true
            }
            if (isClosed || !run.hasNext) {
                run
            } else {
                run.idleSinceNanos = System.nanoTime()
                idleRun.also { idleRun = run }
            }
        }
        runToClose?.close()
        if (runToClose != run) {
            run.scheduleClosing()
        }
    }

    /**
     * Returns the topmost folder that can be unpacked without much more work than just for the
     * file, which is empty for the whole archive, or null to only unpack the file. What counts as
     * too much work goes up with what was already spent on doing files one by one.
     */
    private fun findDirectoryToRead(index: Int): String? {
        val maxSize = synchronized(lock) {
            if (isSingleOnly || lastReadIndex == -1 || index <= lastReadIndex) {
                return null
            }
            RESTART_SIZE + wastedSize
        }
        val directory = (files[index].path.ancestors + "").toList().asReversed()
            .firstOrNull { getEarlierBlocksSize(index, it, maxSize) <= maxSize }
        synchronized(lock) {
            if (directory != null) {
                wastedSize = 0
            } else {
                wastedSize += RESTART_SIZE + offsets[index] - blockOffsets[index]
            }
        }
        return directory
    }

    /**
     * How much 7-Zip has to unpack from the blocks before the file's own when it unpacks a folder
     *
     * @return anything above [maxSize] if it's more than that
     */
    private fun getEarlierBlocksSize(index: Int, directory: String, maxSize: Long): Long {
        var size = 0L
        var lastBlockOffset = blockOffsets[index]
        for (earlierIndex in index - 1 downTo 0) {
            val blockOffset = blockOffsets[earlierIndex]
            // A block is unpacked up to the last file that's needed from it.
            if (blockOffset != lastBlockOffset && files[earlierIndex].path.isIn(directory)) {
                size += offsets[earlierIndex] + files[earlierIndex].size - blockOffset
                if (size > maxSize) {
                    break
                }
                lastBlockOffset = blockOffset
            }
        }
        return size
    }

    /**
     * @param path the file or folder that is unpacked, or empty for everything
     * @param isInRun which files that includes
     */
    private inner class Run private constructor(
        path: String,
        private val isInRun: (Int) -> Boolean
    ) : Closeable {
        val password = synchronized(lock) { this@SevenZipReader.password }

        val process: SevenZipProcess

        /** The file whose content comes next, or -1 */
        var nextIndex = -1
            private set

        val hasNext: Boolean
            get() = nextIndex != -1

        var idleSinceNanos = 0L

        private var isClosingScheduled = false

        constructor(index: Int) : this(files[index].path, { it == index })

        constructor(directory: String) : this(directory, { files[it].path.isIn(directory) })

        init {
            moveToNext()
            val arguments = buildList {
                this += "-so"
                // Faster than most storage already, and more threads need a lot more memory.
                this += "-mmt=2"
                this += "--"
                this += archiveFile.path
                if (path.isNotEmpty()) {
                    this += path
                }
            }
            process = sevenZip.start("x", arguments, password, format = format)
        }

        fun moveToNext() {
            do {
                ++nextIndex
            } while (nextIndex < files.size && !isInRun(nextIndex))
            if (nextIndex == files.size) {
                nextIndex = -1
            }
        }

        fun isWorthSkippingTo(index: Int): Boolean =
            hasNext && index >= nextIndex && isInRun(index)
                && (blockOffsets[index] == blockOffsets[nextIndex]
                    || offsets[index] - offsets[nextIndex] <= RESTART_SIZE)

        /** Returns whether 7-Zip got to the start of the file, and all files before it were good */
        @Throws(IOException::class)
        fun trySkipTo(index: Int): Boolean {
            try {
                while (nextIndex != -1 && nextIndex < index) {
                    if (!trySkip()) {
                        synchronized(lock) { isSingleOnly = true }
                        return false
                    }
                    moveToNext()
                }
                return nextIndex == index && process.output.waitForData()
            } catch (e: IOException) {
                close()
                throw e
            }
        }

        private fun trySkip(): Boolean {
            val entry = files[nextIndex]
            val checksum = CRC32()
            val bytes = ByteArray(64 * 1024)
            var remainingSize = entry.size
            while (remainingSize > 0) {
                val size = process.output.read(
                    bytes, 0, remainingSize.coerceAtMost(bytes.size.toLong()).toInt()
                )
                if (size == -1) {
                    return false
                }
                checksum.update(bytes, 0, size)
                remainingSize -= size
            }
            return entry.checksum == null || entry.checksum == checksum.value
        }

        /** 7-Zip keeps its memory while it waits for the next file, so it can't do that forever */
        fun scheduleClosing() {
            synchronized(lock) {
                if (!isClosingScheduled) {
                    isClosingScheduled = true
                    scheduleClosing(IDLE_MILLIS)
                }
            }
        }

        private fun scheduleClosing(delayMillis: Long) {
            timer.schedule(delayMillis) {
                synchronized(lock) {
                    if (idleRun !== this@Run) {
                        // It's in use, and this is scheduled again once it isn't.
                        isClosingScheduled = false
                        return@schedule
                    }
                    val idleMillis = (System.nanoTime() - idleSinceNanos) / 1_000_000
                    if (idleMillis < IDLE_MILLIS) {
                        scheduleClosing(IDLE_MILLIS - idleMillis)
                        return@schedule
                    }
                    idleRun = null
                }
                close()
            }
        }

        override fun close() {
            process.close()
        }
    }

    private inner class EntryInputStream(private val index: Int) : InputStream() {
        private val entry = files[index]

        private var run: Run? = null

        private val checksum = CRC32()

        private var remainingSize = entry.size

        @Throws(IOException::class)
        override fun read(): Int {
            val bytes = ByteArray(1)
            return if (read(bytes) != -1) bytes[0].toInt() and 0xFF else -1
        }

        @Throws(IOException::class)
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) {
                return 0
            }
            if (remainingSize == 0L) {
                return -1
            }
            var isSuccessful = false
            try {
                val run = run ?: startReading(index).also { run = it }
                val size = run.process.output.read(
                    b, off, remainingSize.coerceAtMost(len.toLong()).toInt()
                )
                if (size == -1) {
                    // Throws if 7-Zip says what's wrong.
                    run.process.waitForSuccess()
                    throw createDamagedException()
                }
                checksum.update(b, off, size)
                if (remainingSize == size.toLong() && entry.checksum != null
                    && entry.checksum != checksum.value) {
                    throw createDamagedException()
                }
                remainingSize -= size
                if (remainingSize == 0L) {
                    if (entry.checksum == null) {
                        // This was the only file, so 7-Zip is about to say whether it was good.
                        run.process.output.waitForData()
                        run.process.waitForSuccess()
                    }
                    this.run = null
                    run.moveToNext()
                    giveBack(run, index)
                }
                isSuccessful = true
                return size
            } catch (e: SevenZipPasswordException) {
                // 7-Zip suggests that for any damaged file that's encrypted.
                throw createDamagedException()
            } finally {
                if (!isSuccessful) {
                    close()
                }
            }
        }

        /** A wrong password looks the same, unless the right one is already known */
        private fun createDamagedException(): IOException {
            synchronized(lock) {
                if (entry.isEncrypted && !isPasswordRight) {
                    return SevenZipPasswordException("Wrong password for ${entry.path}")
                }
                isSingleOnly = true
                return SevenZipException("${entry.path} is damaged")
            }
        }

        override fun close() {
            run?.close()
            run = null
        }
    }

    companion object {
        /** Unpacking this much more is about as much work as starting 7-Zip again */
        private const val RESTART_SIZE = 16 * 1024 * 1024L

        private const val IDLE_MILLIS = 5000L

        private val timer by lazy { Timer("7-Zip", true) }

        private val SIGNATURE = byteArrayOf(0x37, 0x7A, 0xBC.toByte(), 0xAF.toByte(), 0x27, 0x1C)
        private const val START_HEADER_SIZE = 32
        private const val PACKED_HEADER_ID = 0x17.toByte()
        private val ENCRYPTION_ID = byteArrayOf(0x06, 0xF1.toByte(), 0x07, 0x01)

        @Throws(IOException::class)
        fun isZip(archiveFile: File): Boolean {
            RandomAccessFile(archiveFile, "r").use { file ->
                // The start of the first file.
                return file.length() >= 4 && file.readInt() == 0x504B0304
            }
        }

        /**
         * Returns null if it isn't a 7z archive
         *
         * See also DOC/7zFormat.txt in 7-Zip's source.
         */
        @Throws(IOException::class)
        fun areNamesEncrypted(archiveFile: File): Boolean? {
            RandomAccessFile(archiveFile, "r").use { file ->
                val length = file.length()
                if (length < START_HEADER_SIZE) {
                    return null
                }
                val startHeader = ByteArray(START_HEADER_SIZE)
                file.readFully(startHeader)
                if (!startHeader.copyOf(SIGNATURE.size).contentEquals(SIGNATURE)) {
                    return null
                }
                val buffer = ByteBuffer.wrap(startHeader).order(ByteOrder.LITTLE_ENDIAN)
                val headerOffset = buffer.getLong(12)
                val headerSize = buffer.getLong(20)
                val maxOffset = length - START_HEADER_SIZE
                if (headerOffset !in 0..maxOffset || headerSize !in 1..maxOffset - headerOffset) {
                    return false
                }
                file.seek(START_HEADER_SIZE + headerOffset)
                // How it's packed comes first.
                val header = ByteArray(headerSize.coerceAtMost(1024).toInt())
                file.readFully(header)
                return header[0] == PACKED_HEADER_ID && header.asList()
                    .windowed(ENCRYPTION_ID.size).any { it == ENCRYPTION_ID.asList() }
            }
        }

        /** @param password only used if names are encrypted */
        @Throws(IOException::class)
        fun readEntries(
            sevenZip: SevenZip,
            archiveFile: File,
            password: String?,
            format: SevenZipFormat = SevenZipFormat.SEVEN_Z
        ): List<SevenZipEntry> {
            val items = readItems(sevenZip, archiveFile, password, format, emptyList())
            // An empty folder looks just like an empty file if the archive has no attributes.
            val directories = if (items.none { "Attributes" in it }) {
                readItems(sevenZip, archiveFile, password, format, listOf("-xtf"))
                    .mapTo(mutableSetOf()) { it.getValue("Path") }
            } else {
                emptySet()
            }
            return items.map { createEntry(it, directories) }
        }

        /** Returns the properties of everything in the archive */
        @Throws(IOException::class)
        private fun readItems(
            sevenZip: SevenZip,
            archiveFile: File,
            password: String?,
            format: SevenZipFormat,
            switches: List<String>
        ): List<Map<String, String>> {
            // Its messages go to the error output here, because the list always goes to the output.
            val arguments =
                listOf("-slt", "-slmu", "-ba", "-bso2") + switches + "--" + archiveFile.path
            // Old zip archives have times without a time zone, which this leaves as they are.
            val environment = mapOf("TZ" to "UTC")
            return sevenZip.start(
                "l", arguments, password, format = format, environment = environment
            ).use { process ->
                val items = mutableListOf<MutableMap<String, String>>()
                process.output.forEachLine { line ->
                    val nameEnd = line.indexOf(" = ")
                    if (line.startsWith("Path = ")) {
                        items += mutableMapOf()
                    }
                    if (nameEnd != -1 && items.isNotEmpty()) {
                        items.last()[line.substring(0, nameEnd)] = line.substring(nameEnd + 3)
                    }
                }
                process.waitForSuccess()
                items
            }
        }

        private fun createEntry(
            properties: Map<String, String>,
            directories: Set<String>
        ): SevenZipEntry {
            val path = properties.getValue("Path")
            val attributes = properties["Attributes"].orEmpty()
            val mode = MODE_REGEX.find(attributes)?.value?.trim()
            return SevenZipEntry(
                path,
                properties["Folder"]?.let { it == "+" }
                    ?: (DIRECTORY_REGEX.containsMatchIn(attributes) || path in directories),
                properties["Size"]?.toLongOrNull() ?: 0,
                properties["Modified"]?.toInstantOrNull()?.let {
                    if (isTimeLocal(properties)) it.fromLocalTime() else it
                },
                properties["Accessed"]?.toInstantOrNull(),
                properties["Created"]?.toInstantOrNull(),
                mode,
                properties["Encrypted"] == "+",
                isMethodKnown(properties) && isNameClear(properties),
                properties["CRC"]?.toLongOrNull(16),
                // In a zip archive every file is on its own.
                (properties["Block"] ?: properties["Offset"])?.ifEmpty { null }
            )
        }

        /** 7-Zip only has an ID for methods that it doesn't know */
        private fun isMethodKnown(properties: Map<String, String>): Boolean =
            properties["Method"].orEmpty().split(' ').none { METHOD_ID_REGEX.matches(it) }

        /** Names in zip archives can be in any encoding, and don't have to make sense as a path */
        private fun isNameClear(properties: Map<String, String>): Boolean {
            val characteristics = properties["Characteristics"] ?: return true
            val path = properties.getValue("Path")
            return (path.all { it.code in 0x20..0x7E }
                || "UTF8" in characteristics.split(' ', ':'))
                && '\\' !in path && path.split('/').none { it.isEmpty() || it == "." || it == ".." }
        }

        /** Only extra fields of zip archives have times in UTC */
        private fun isTimeLocal(properties: Map<String, String>): Boolean {
            val characteristics = properties["Characteristics"] ?: return false
            return characteristics.split(' ', ':').none { it == "UT" || it == "NTFS" }
        }

        private fun Instant.fromLocalTime(): Instant =
            atOffset(ZoneOffset.UTC).toLocalDateTime().atZone(ZoneId.systemDefault()).toInstant()

        private fun String.toInstantOrNull(): Instant? =
            try {
                Instant.parse(replace(' ', 'T'))
            } catch (e: DateTimeParseException) {
                null
            }

        // The likes of "D drwxr-xr-x", first the attributes for Windows and then those for Linux.
        private val DIRECTORY_REGEX = Regex("^[A-Za-z]*D[A-Za-z]*(?: |$)")
        private val METHOD_ID_REGEX = Regex("[0-9A-F]+")
        private val MODE_REGEX = Regex("(?:^| )[-dlbcps](?:[-r][-w][-xsStT]){3}$")
    }
}

/** Only splits at line feeds, because a name can have a carriage return */
@Throws(IOException::class)
private fun InputStream.forEachLine(action: (String) -> Unit) {
    val line = ByteArrayOutputStream()
    val bytes = ByteArray(64 * 1024)
    while (true) {
        val size = read(bytes)
        if (size == -1) {
            break
        }
        var start = 0
        for (index in 0..<size) {
            if (bytes[index] == '\n'.code.toByte()) {
                line.write(bytes, start, index - start)
                action(line.toByteArray().decodeToString())
                line.reset()
                start = index + 1
            }
        }
        line.write(bytes, start, size - start)
    }
    if (line.size() > 0) {
        action(line.toByteArray().decodeToString())
    }
}

/** The folders a path is in, from the innermost to the outermost */
private val String.ancestors: Sequence<String>
    get() = generateSequence(substringBeforeLast('/', "")) { it.substringBeforeLast('/', "") }
        .takeWhile { it.isNotEmpty() }

private fun String.isIn(directory: String): Boolean =
    directory.isEmpty()
        || (length > directory.length && startsWith(directory) && this[directory.length] == '/')
