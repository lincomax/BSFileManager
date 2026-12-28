/*
 * BS: makes 7z and zip archives with the real 7-Zip, and compares every file in them
 * with the original. Needs the SEVEN_ZIP environment variable to be the path of 7zz for this
 * computer.
 */

package me.zhanghai.android.files.sevenzip

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.LinkOption
import java.util.Base64
import java.util.Random
import kotlin.concurrent.thread

class SevenZipTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val random = Random(1)

    private lateinit var log: File
    private lateinit var sevenZip: SevenZip
    private lateinit var directory: File
    private lateinit var archiveFile: File

    @Before
    fun setUp() {
        val program = System.getenv("SEVEN_ZIP")
        assumeNotNull(program)
        // Keeps count of how often it's started.
        log = folder.newFile("log")
        val script = folder.newFile("7zz.sh")
        script.writeText("#!/bin/sh\necho \"$1\" >> '$log'\nexec '$program' \"$@\"\n")
        script.setExecutable(true)
        sevenZip = SevenZip(script)
        directory = folder.newFolder("files")
        archiveFile = folder.root.resolve("archive.7z")
    }

    @After
    fun tearDown() {
        if (::directory.isInitialized) {
            assertEquals(
                "temporary files were left behind", emptyList<String>(),
                folder.root.list()!!.filter { it.endsWith(".tmp") }
            )
        }
    }

    @Test
    fun hiddenNames() {
        createTrickyFiles()
        val password = " pä'ss \"wörd\\ 🔑 -p "
        archive(password, true)

        assertEquals(true, SevenZipReader.areNamesEncrypted(archiveFile))
        assertThrows(IOException::class.java) { read(null, archiveFile) }
        assertThrows(SevenZipPasswordException::class.java) { read("wrong", archiveFile) }
        assertFalse("name" in archiveFile.readBytes().toString(Charsets.UTF_16LE))
        assertSameFiles(password)
    }

    @Test
    fun visibleNames() {
        createTrickyFiles()
        archive("right", false)

        assertEquals(false, SevenZipReader.areNamesEncrypted(archiveFile))
        val entries = SevenZipReader.readEntries(sevenZip, archiveFile, null)
        val reader = SevenZipReader(sevenZip, archiveFile, entries, null, false)
        val entry = entries.first { it.path == "files/deep/er/name.txt" }
        assertThrows(SevenZipPasswordException::class.java) {
            reader.newInputStream(entry, "wrong").readBytes()
        }
        assertArrayEquals(
            directory.resolve("deep/er/name.txt").readBytes(),
            reader.newInputStream(entry, "right").readBytes()
        )
        // The right one is known by now.
        assertArrayEquals(
            directory.resolve("random").readBytes(),
            reader.newInputStream(entries.first { it.path == "files/random" }, "other").readBytes()
        )
        reader.close()
        assertSameFiles("right")
    }

    @Test
    fun withoutPassword() {
        createTrickyFiles()
        archive(null, true)

        assertEquals(false, SevenZipReader.areNamesEncrypted(archiveFile))
        val entries = read(null, archiveFile)
        assertTrue(entries.none { it.isEncrypted } && entries.all { it.isSupported })
        assertSameFiles(null)
    }

    @Test
    fun zip() {
        createTrickyFiles()
        // 7-Zip can't keep these in a zip archive.
        for (name in listOf("back\\slash", "line\nbreak", "carriage\rreturn")) {
            directory.resolve(name).delete()
        }
        directory.resolve("deep/er/name.txt").setLastModified(1234567890000)
        for (password in listOf(null, " p'ss \"word -p ")) {
            archiveFile = folder.root.resolve("archive ${password != null}.zip")
            val sources = getSources(listOf(directory))
            SevenZipArchiver(sevenZip, folder.root, SevenZipFormat.ZIP)
                .archive(listOf(directory), sources, archiveFile, password, true) {}
            assertTrue(SevenZipReader.isZip(archiveFile))
            val entries =
                SevenZipReader.readEntries(sevenZip, archiveFile, null, SevenZipFormat.ZIP)
            assertEquals(sources.keys, entries.map { it.path }.toSet())
            assertTrue(entries.all { it.isSupported })
            assertEquals(password != null, entries.any { it.isEncrypted })
            assertEquals(
                1234567890000, entries.first { it.path == "files/deep/er/name.txt" }
                    .lastModifiedTime!!.toEpochMilli()
            )
            SevenZipReader(
                sevenZip, archiveFile, entries, password, false, SevenZipFormat.ZIP
            ).use { reader ->
                for (entry in reader.entries.filter { it.mode!![0] != 'l' }) {
                    assertSameFile(reader, entry, password ?: "password")
                }
            }
        }
    }

    @Test
    fun properties() {
        createTrickyFiles()
        val file = directory.resolve("deep/er/name.txt")
        file.setLastModified(1234567890123)
        file.setExecutable(true, true)
        archive("password", true)

        val entries = read("password", archiveFile).associateBy { it.path }
        val entry = entries.getValue("files/deep/er/name.txt")
        assertEquals(1234567890123, entry.lastModifiedTime!!.toEpochMilli())
        assertEquals("-rwx", entry.mode!!.take(4))
        assertTrue(entry.isEncrypted)
        assertTrue(entries.getValue("files/empty folder").isDirectory)
        assertEquals('l', entries.getValue("files/link").mode!![0])
        assertEquals('l', entries.getValue("files/folder link").mode!![0])
        assertFalse(entries.getValue("files/folder link").isDirectory)
    }

    @Test
    fun missingAttributes() {
        // Made by Apache Commons Compress.
        archiveFile.writeBytes(
            Base64.getDecoder().decode(
                "N3q8ryccAAIUafO/AAAAAAAAAABIAAAAAAAAAH35gisBBAgAAAUDDgHgDwEgETcAZQBtAHAAdAB5"
                    + "ACAAZABpAHIAAABkAGkAcgAAAGQAaQByAC8AZgBpAGwAZQAuAHQAeAB0AAAAAAA="
            )
        )
        val entries = read(null, archiveFile).associateBy { it.path }
        assertEquals(setOf("empty dir", "dir", "dir/file.txt"), entries.keys)
        assertTrue(entries.getValue("empty dir").isDirectory)
        assertTrue(entries.getValue("dir").isDirectory)
        assertFalse(entries.getValue("dir/file.txt").isDirectory)
        assertNull(entries.getValue("dir").mode)
    }

    @Test
    fun extractingInOneGo() {
        createFolders()
        archive("password", true)

        val entries = read("password", archiveFile)
        log.writeText("")
        SevenZipReader(sevenZip, archiveFile, entries, "password", true).use { reader ->
            for (entry in reader.entries) {
                assertSameFile(reader, entry)
            }
        }
        // Once for the first file, and once for all the others.
        assertEquals(listOf("x", "x"), log.readLines())

        // The same for a folder in the middle, and skipping some of the files.
        log.writeText("")
        SevenZipReader(sevenZip, archiveFile, entries, "password", true).use { reader ->
            val folderEntries = reader.entries.filter { it.path.startsWith("files/3/") }
            for ((index, entry) in folderEntries.withIndex()) {
                if (index % 5 != 3) {
                    assertSameFile(reader, entry)
                }
            }
        }
        assertEquals(listOf("x", "x"), log.readLines())
    }

    @Test
    fun extractingFromTheMiddle() {
        // In blocks of 4 MB, and without any folders that could be unpacked instead.
        for (index in 0..<200) {
            val file = directory.resolve("%03d".format(index))
            file.writeBytes(ByteArray(500_000) { index.toByte() })
        }
        val files = directory.listFiles()!!.sorted()
        sevenZip.start(
            "a", listOf("-p", "-mhe=on", "-ms=4m", "--", archiveFile.path) + files.map { it.path },
            "password", 2
        ).use {
            it.output.readBytes()
            it.waitForSuccess()
        }

        val entries = read("password", archiveFile)
        log.writeText("")
        SevenZipReader(sevenZip, archiveFile, entries, "password", true).use { reader ->
            for (entry in reader.entries.drop(100)) {
                assertArrayEquals(
                    directory.resolve(entry.path).readBytes(),
                    reader.newInputStream(entry, "password").readBytes()
                )
            }
        }
        assertTrue(log.readText(), log.readLines().size <= 5)
    }

    @Test
    fun extractingFoldersOneByOne() {
        createFolders()
        archive("password", true)

        val entries = read("password", archiveFile)
        log.writeText("")
        SevenZipReader(sevenZip, archiveFile, entries, "password", true).use { reader ->
            // Backwards, so that each folder is a new start.
            val folders = reader.entries.groupBy { it.path.split('/').getOrNull(1) }
            for (folderEntries in folders.values.reversed()) {
                for (entry in folderEntries) {
                    assertSameFile(reader, entry)
                }
            }
        }
        assertTrue(log.readText(), log.readLines().size <= 2 * 12)
    }

    @Test
    fun extractingInAnyOrder() {
        createFolders()
        archive("password", true)

        val entries = read("password", archiveFile)
        SevenZipReader(sevenZip, archiveFile, entries, "password", true).use { reader ->
            for (entry in reader.entries.shuffled(random).take(80)) {
                if (random.nextInt(10) == 0) {
                    // Not reading all of it shouldn't confuse what comes after.
                    reader.newInputStream(entry, "password").use { it.read() }
                }
                assertSameFile(reader, entry)
            }
        }
    }

    @Test
    fun idleProcessEnds() {
        createFolders()
        archive("password", true)

        val entries = read("password", archiveFile)
        val reader = SevenZipReader(sevenZip, archiveFile, entries, "password", true)
        val files = reader.entries.filter { it.size > 0 }
        assertSameFile(reader, files[0])
        assertSameFile(reader, files[1])
        assertEquals(1, processCount)
        Thread.sleep(3000)
        assertSameFile(reader, files[2])
        Thread.sleep(3000)
        assertEquals(1, processCount)
        Thread.sleep(3500)
        assertEquals(0, processCount)
        assertSameFile(reader, files[3])
    }

    @Test
    fun damagedArchive() {
        createFolders()
        archive("password", true)
        RandomAccessFile(archiveFile, "rw").use {
            it.seek(archiveFile.length() / 2)
            it.write(ByteArray(16))
        }

        val entries = read("password", archiveFile)
        var damagedCount = 0
        SevenZipReader(sevenZip, archiveFile, entries, "password", true).use { reader ->
            for (entry in reader.entries) {
                try {
                    assertSameFile(reader, entry)
                } catch (e: SevenZipException) {
                    ++damagedCount
                }
            }
        }
        assertTrue("$damagedCount damaged", damagedCount in 1..<entries.size)
    }

    @Test
    fun existingArchiveIsKept() {
        createTrickyFiles()
        archiveFile.writeText("existing")
        assertNull(SevenZipReader.areNamesEncrypted(archiveFile))
        assertThrows(SevenZipException::class.java) { archive("password", true) }
        assertEquals("existing", archiveFile.readText())
    }

    @Test
    fun missingFile() {
        createTrickyFiles()
        val exception = assertThrows(SevenZipException::class.java) {
            archive("password", true, listOf(directory, folder.root.resolve("missing")))
        }
        assertTrue(exception.message, exception.message!!.contains("missing"))
        assertFalse(archiveFile.exists())
    }

    @Test
    fun changedFile() {
        createTrickyFiles()
        val sources = getSources(listOf(directory)).toMutableMap()
        sources["files/random"] = SevenZipSource(false, 1)
        val exception = assertThrows(SevenZipException::class.java) {
            archive("password", true, sources = sources)
        }
        assertTrue(exception.message, exception.message!!.contains("files/random was changed"))
        assertFalse(archiveFile.exists())
    }

    @Test
    fun canceling() {
        // Enough to still be at it.
        directory.resolve("random").writeBytes(ByteArray(50_000_000).also { random.nextBytes(it) })
        var exception: Exception? = null
        var hasProgress = false
        val thread = thread {
            try {
                archive("password", true) { hasProgress = it.percent > 0 }
            } catch (e: Exception) {
                exception = e
            }
        }
        while (!hasProgress) {
            Thread.sleep(10)
        }
        thread.interrupt()
        thread.join(5000)
        assertFalse(thread.isAlive)
        assertTrue(exception.toString(), exception is InterruptedIOException)
        assertFalse(archiveFile.exists())
        assertEquals(0, processCount)
    }

    @Test
    fun manyFiles() {
        val names = List(12000) { "a name that is long enough to need a lot of space $it.txt " }
        val files = names.map { name -> directory.resolve(name).apply { writeText(name) } }
        archive("password", true, files)

        val entries = read("password", archiveFile)
        assertEquals(names.toSet(), entries.map { it.path }.toSet())
        SevenZipReader(sevenZip, archiveFile, entries, "password", true).use { reader ->
            for (entry in reader.entries) {
                assertEquals(
                    entry.path, reader.newInputStream(entry, "password").use { it.readBytes() }
                        .decodeToString()
                )
            }
        }
    }

    @Test
    fun progress() {
        createFolders()
        val progress = mutableListOf<SevenZipProgress>()
        archive("password", true) { progress += it }
        assertTrue(progress.all { it.percent in 0..100 })
        val (creating, checking) = progress.partition { !it.isChecking }
        assertEquals(creating.map { it.percent }.sorted(), creating.map { it.percent })
        assertTrue(creating.last().fileCount in 1..getSources(listOf(directory)).size)
        assertTrue(checking.isNotEmpty())
    }

    private fun createTrickyFiles() {
        val files = listOf(
            "deep/er/name.txt", " space ", "-dash", "@at", "*?[a]", "\"quotes\"", "'",
            "back\\slash", "line\nbreak", "carriage\rreturn", "Fötos 日本 🎉", "100% cotton",
            ".hidden", "name = 1"
        )
        for (name in files) {
            directory.resolve(name).apply { parentFile!!.mkdirs() }.writeText("content of $name")
        }
        directory.resolve("empty").createNewFile()
        directory.resolve("empty folder/also empty").mkdirs()
        directory.resolve("random").writeBytes(ByteArray(3_000_000).also { random.nextBytes(it) })
        directory.resolve("text").writeText("text ".repeat(4_000_000))
        Files.createSymbolicLink(directory.resolve("link").toPath(), File("random").toPath())
        Files.createSymbolicLink(directory.resolve("folder link").toPath(), File("deep").toPath())
    }

    /** More than a block of 256 MB, but quick to compress */
    private fun createFolders() {
        for (folderIndex in 0..<10) {
            for (index in 0..<30) {
                val file = directory.resolve("$folderIndex/${index % 3}/$index")
                file.parentFile!!.mkdirs()
                val pattern = ByteArray(1000).also { random.nextBytes(it) }
                val size = random.nextInt(if (index % 2 == 0) 2_000_000 else 2_000)
                file.writeBytes(ByteArray(size) { pattern[it % pattern.size] })
            }
        }
        directory.resolve("big").writeBytes(ByteArray(120_000_000) { (it % 251).toByte() })
    }

    private fun getSources(files: List<File>): Map<String, SevenZipSource> =
        files.flatMap { file ->
            Files.walk(file.toPath()).use { paths ->
                paths.toList().map {
                    val path = it.toString().removePrefix("${file.parent}/")
                    val isDirectory = Files.isDirectory(it, LinkOption.NOFOLLOW_LINKS)
                    val isRegularFile = Files.isRegularFile(it, LinkOption.NOFOLLOW_LINKS)
                    path to SevenZipSource(isDirectory, if (isRegularFile) Files.size(it) else null)
                }
            }
        }.toMap()

    private fun archive(
        password: String?,
        hideNames: Boolean,
        files: List<File> = listOf(directory),
        sources: Map<String, SevenZipSource> = getSources(files.filter { it.exists() }),
        listener: (SevenZipProgress) -> Unit = {}
    ) {
        SevenZipArchiver(sevenZip, folder.root)
            .archive(files, sources, archiveFile, password, hideNames, listener)
    }

    private fun read(password: String?, file: File): List<SevenZipEntry> =
        SevenZipReader.readEntries(sevenZip, file, password)

    private fun assertSameFiles(password: String?) {
        val entries = read(password, archiveFile)
        val paths = getSources(listOf(directory)).keys
        assertEquals(
            paths.map { it.replace('\n', '_') }.sorted(), entries.map { it.path }.sorted()
        )
        SevenZipReader(sevenZip, archiveFile, entries, password, true).use { reader ->
            for (entry in reader.entries.filter { it.mode!![0] != 'l' }) {
                assertSameFile(reader, entry)
            }
            for (entry in reader.entries.filter { it.mode!![0] != 'l' }.shuffled(random)) {
                assertSameFile(reader, entry)
            }
            val links = mapOf("files/link" to "random", "files/folder link" to "deep")
            for ((path, target) in links) {
                val entry = reader.entries.first { it.path == path }
                assertEquals(
                    target, reader.newInputStream(entry, password).readBytes().decodeToString()
                )
            }
        }
    }

    private fun assertSameFile(
        reader: SevenZipReader,
        entry: SevenZipEntry,
        password: String = "password"
    ) {
        val path = if (entry.path == "files/line_break") "files/line\nbreak" else entry.path
        val file = folder.root.resolve(path)
        assertEquals(path, file.isDirectory, entry.isDirectory)
        if (entry.isDirectory) {
            return
        }
        assertNotNull(entry.mode)
        val bytes = reader.newInputStream(entry, password).use { it.readBytes() }
        assertArrayEquals(path, file.readBytes(), bytes)
    }

    /** Of 7-Zip processes for [archiveFile] */
    private val processCount: Int
        get() = File("/proc").listFiles { file -> file.name.all { it.isDigit() } }!!.count {
            try {
                val command = it.resolve("cmdline").readText()
                command.startsWith(System.getenv("SEVEN_ZIP")!!)
                    && folder.root.path in command
            } catch (e: IOException) {
                false
            }
        }
}
