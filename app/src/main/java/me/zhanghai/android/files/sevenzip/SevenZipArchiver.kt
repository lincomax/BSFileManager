/*
 * BS: makes a 7z or zip and checks it. The archive is written under a temporary name and only gets
 * its real one after 7-Zip has unpacked it as a test with the same password, and it holds exactly
 * the files it should. Otherwise it's deleted. The files themselves are only read.
 */

package me.zhanghai.android.files.sevenzip

import java.io.Closeable
import java.io.File
import java.io.IOException

/** @param size null for anything that isn't a regular file */
class SevenZipSource(val isDirectory: Boolean, val size: Long?)

class SevenZipProgress(val isChecking: Boolean, val percent: Int, val fileCount: Int)

class SevenZipArchiver(
    private val sevenZip: SevenZip,
    private val temporaryDirectory: File,
    private val format: SevenZipFormat = SevenZipFormat.SEVEN_Z
) {
    /**
     * @param files the files and folders to archive
     * @param sources everything that has to end up in the archive, by its path in there
     * @param hideNames only works for 7z, and with a password
     */
    @Throws(IOException::class)
    fun archive(
        files: List<File>,
        sources: Map<String, SevenZipSource>,
        archiveFile: File,
        password: String?,
        hideNames: Boolean,
        listener: (SevenZipProgress) -> Unit
    ) {
        if (archiveFile.exists()) {
            throw SevenZipException("${archiveFile.name} already exists")
        }
        val temporaryFile = getTemporaryFile(archiveFile)
        try {
            create(files, temporaryFile, password, hideNames, listener)
            test(temporaryFile, password, listener)
            checkEntries(temporaryFile, password, sources)
            if (archiveFile.exists()) {
                throw SevenZipException("${archiveFile.name} already exists")
            }
            if (!temporaryFile.renameTo(archiveFile)) {
                throw SevenZipException("Cannot rename the archive to ${archiveFile.name}")
            }
        } finally {
            // It's gone if everything went well.
            temporaryFile.delete()
        }
    }

    private fun getTemporaryFile(archiveFile: File): File {
        // File names can't be longer than 255 bytes.
        val name = archiveFile.name.takeIf { it.toByteArray().size <= 240 } ?: "archive"
        return generateSequence(1) { it + 1 }
            .map { archiveFile.resolveSibling(if (it == 1) "$name.tmp" else "$name.$it.tmp") }
            .first { !it.exists() }
    }

    private val formatSwitches: List<String>
        get() = when (format) {
            // The normal level, but with half its dictionary, in independent parts of 32 MB, so
            // that more threads can work on it with less memory, and of 256 MB, so that opening a
            // file doesn't mean unpacking everything before it.
            SevenZipFormat.SEVEN_Z -> listOf("-m0=lzma2:d=16m:c=32m", "-ms=256m")
            // This level is as fast and about as small as zlib's default. Names are always marked
            // as UTF-8, and times are stored the way other programs understand them.
            SevenZipFormat.ZIP -> listOf("-mx=1", "-mcu=on", "-mtp=1")
        }

    @Throws(IOException::class)
    private fun create(
        files: List<File>,
        archiveFile: File,
        password: String?,
        hideNames: Boolean,
        listener: (SevenZipProgress) -> Unit
    ) {
        FileArguments(files.map { it.path }).use { fileArguments ->
            val arguments = buildList {
                addAll(formatSwitches)
                this += MEMORY_LIMIT
                // Keep symbolic links instead of what they point to.
                this += "-snl"
                // Don't touch the archive's name.
                this += "-sae"
                // Only the progress goes to the output.
                this += "-bso0"
                this += "-bsp1"
                if (password != null) {
                    this += "-p"
                    if (format == SevenZipFormat.ZIP) {
                        this += "-mem=AES256"
                    } else if (hideNames) {
                        this += "-mhe=on"
                    }
                }
                addAll(fileArguments.switches)
                this += "--"
                this += archiveFile.path
                addAll(fileArguments.names)
            }
            sevenZip.start("a", arguments, password, 2, format).use {
                it.output.readProgress(false, listener)
                // Includes warnings, for example when a file can't be read and would be missing.
                it.waitForSuccess()
            }
        }
    }

    @Throws(IOException::class)
    private fun test(
        archiveFile: File,
        password: String?,
        listener: (SevenZipProgress) -> Unit
    ) {
        val arguments = listOf(MEMORY_LIMIT, "-bso0", "-bsp1", "--", archiveFile.path)
        sevenZip.start("t", arguments, password, format = format).use {
            it.output.readProgress(true, listener)
            it.waitForSuccess()
        }
    }

    @Throws(IOException::class)
    private fun checkEntries(
        archiveFile: File,
        password: String?,
        sources: Map<String, SevenZipSource>
    ) {
        val entries = SevenZipReader.readEntries(sevenZip, archiveFile, password, format)
            .associateBy { it.path }
        // 7-Zip lists line breaks in names this way.
        val expectedEntries = sources.mapKeys { it.key.replace('\n', '_') }
        for ((path, source) in expectedEntries) {
            val entry = entries[path] ?: throw SevenZipException("$path is missing in the archive")
            if (entry.isDirectory != source.isDirectory
                || (source.size != null && entry.size != source.size)) {
                throw SevenZipException("$path was changed while it was being compressed")
            }
        }
        val unexpectedPath = entries.keys.firstOrNull { it !in expectedEntries }
        if (unexpectedPath != null) {
            throw SevenZipException("$unexpectedPath was added while compressing")
        }
    }

    /**
     * Android limits how long a command can be, which a selection of many thousand files can
     * exceed, so their names are passed in a file in that case.
     */
    private inner class FileArguments(paths: List<String>) : Closeable {
        private val listFile: File?

        val switches: List<String>
        val names: List<String>

        init {
            if (paths.sumOf { it.toByteArray().size + 9L } <= MAX_ARGUMENTS_SIZE) {
                listFile = null
                switches = emptyList()
                names = paths
            } else {
                paths.firstOrNull { '\n' in it || '\r' in it }?.let {
                    throw SevenZipException("$it has a line break in its name")
                }
                listFile = File.createTempFile("7-Zip", null, temporaryDirectory)
                // Quotes keep spaces at the start and end.
                listFile.writeText(paths.joinToString("\n") { "\"$it\"" })
                switches = listOf("-i@${listFile.path}")
                names = emptyList()
            }
        }

        override fun close() {
            listFile?.delete()
        }
    }

    companion object {
        /** 7-Zip has limits for zip archives that other programs don't have */
        fun isZipPasswordSupported(password: String): Boolean =
            password.length <= 99 && password.all { it.code in 0x20..0x7E }

        private const val MAX_ARGUMENTS_SIZE = 512 * 1024L

        /** Uses as many threads as fit into 15% of the phone's memory */
        private const val MEMORY_LIMIT = "-mmemuse=p15"
    }
}

/**
 * 7-Zip writes the likes of " 12% 3 + name", and backspaces before the next one. A percentage only
 * counts at the start, because names can have one too.
 */
@Throws(IOException::class)
private fun ProcessOutputStream.readProgress(
    isChecking: Boolean,
    listener: (SevenZipProgress) -> Unit
) {
    val line = StringBuilder()
    var fileCount = 0
    val bytes = ByteArray(1024)
    while (true) {
        val size = read(bytes)
        if (size == -1) {
            break
        }
        for (index in 0..<size) {
            val char = bytes[index].toInt().toChar()
            if (char == '\b' || char == '\r' || char == '\n') {
                line.setLength(0)
            } else if (line.length < 32) {
                line.append(char)
            }
        }
        val match = PROGRESS_REGEX.find(line) ?: continue
        val (percentText, fileCountText) = match.destructured
        fileCount = fileCountText.toIntOrNull() ?: fileCount
        listener(SevenZipProgress(isChecking, percentText.toInt(), fileCount))
    }
}

private val PROGRESS_REGEX = Regex("^ *(\\d{1,3})%(?: (\\d+) )?")
