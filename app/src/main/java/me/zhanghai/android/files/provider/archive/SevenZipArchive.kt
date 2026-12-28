/*
 * BS: a 7z or zip archive, which ArchiveFileSystem reads with 7-Zip because libarchive can't do
 * passwords for 7z, and starts over for every file. Other archives, zip archives with a password or
 * unclear names, and anything on a server still go to libarchive.
 */

package me.zhanghai.android.files.provider.archive

import java8.nio.file.FileSystemException
import java8.nio.file.Path
import java8.nio.file.attribute.FileTime
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.provider.archive.archiver.ReadArchive
import me.zhanghai.android.files.provider.common.PosixFileMode
import me.zhanghai.android.files.provider.common.PosixFileModeBit
import me.zhanghai.android.files.provider.common.PosixFileType
import me.zhanghai.android.files.provider.linux.isLinuxPath
import me.zhanghai.android.files.sevenzip.SevenZip
import me.zhanghai.android.files.sevenzip.SevenZipEntry
import me.zhanghai.android.files.sevenzip.SevenZipException
import me.zhanghai.android.files.sevenzip.SevenZipFormat
import me.zhanghai.android.files.sevenzip.SevenZipPasswordException
import me.zhanghai.android.files.sevenzip.SevenZipReader
import me.zhanghai.android.files.sevenzip.bundledSevenZip
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException

internal class SevenZipArchive private constructor(
    private val archiveFile: File,
    private val version: Pair<Long, Long>,
    private val reader: SevenZipReader
) : Closeable {
    private val sevenZipEntries = reader.entries.associateBy { it.toEntry() }

    /** In the order that 7-Zip unpacks them */
    val entries: List<ReadArchive.Entry> = sevenZipEntries.keys.toList()

    private val symbolicLinkTargets = mutableMapOf<ReadArchive.Entry, String>()

    /** Whether the archive was replaced or changed in the meantime */
    val isOutdated: Boolean
        get() = archiveFile.version != version

    /** Null if it's not a file in the archive */
    @Throws(IOException::class)
    fun newInputStream(entry: ReadArchive.Entry, password: String?, file: Path): InputStream? {
        val sevenZipEntry = sevenZipEntries[entry] ?: return null
        if (sevenZipEntry.isEncrypted && password == null) {
            throw ArchivePasswordRequiredException(file, null)
        }
        return EntryInputStream(reader.newInputStream(sevenZipEntry, password), file)
    }

    /** The target is encrypted like a file's content, so it's empty until there's a password */
    @Throws(IOException::class)
    fun readSymbolicLink(entry: ReadArchive.Entry, password: String?, link: Path): String {
        synchronized(symbolicLinkTargets) { symbolicLinkTargets[entry] }?.let { return it }
        if (entry.isEncrypted && password == null) {
            return ""
        }
        val target = newInputStream(entry, password, link)?.use { it.readBytes().decodeToString() }
            .orEmpty()
        synchronized(symbolicLinkTargets) { symbolicLinkTargets[entry] = target }
        return target
    }

    override fun close() {
        reader.close()
    }

    private class EntryInputStream(
        private val inputStream: InputStream,
        private val file: Path
    ) : InputStream() {
        @Throws(IOException::class)
        override fun read(): Int =
            try {
                inputStream.read()
            } catch (e: IOException) {
                throw e.toFileSystemException(file)
            }

        @Throws(IOException::class)
        override fun read(b: ByteArray, off: Int, len: Int): Int =
            try {
                inputStream.read(b, off, len)
            } catch (e: IOException) {
                throw e.toFileSystemException(file)
            }

        @Throws(IOException::class)
        override fun close() {
            inputStream.close()
        }
    }

    companion object {
        /**
         * @param passwords the last one is tried first
         * @param file what is being accessed in the archive, for exceptions
         * @return null if libarchive should open the archive
         */
        @Throws(IOException::class)
        fun open(
            archiveFile: Path,
            passwords: List<String>,
            isPasswordNew: Boolean,
            file: Path
        ): SevenZipArchive? {
            val sevenZip = bundledSevenZip
            if (sevenZip == null || !archiveFile.isLinuxPath) {
                return null
            }
            val javaFile = archiveFile.toFile()
            val areNamesEncrypted = try {
                SevenZipReader.areNamesEncrypted(javaFile)
            } catch (e: IOException) {
                // It might need root.
                return null
            }
            val version = javaFile.version
            if (areNamesEncrypted == null) {
                val entries = readZipEntries(sevenZip, javaFile) ?: return null
                val reader =
                    SevenZipReader(sevenZip, javaFile, entries, null, false, SevenZipFormat.ZIP)
                return SevenZipArchive(javaFile, version, reader)
            }
            if (!areNamesEncrypted) {
                val entries = try {
                    SevenZipReader.readEntries(sevenZip, javaFile, null)
                } catch (e: InterruptedIOException) {
                    throw e
                } catch (e: IOException) {
                    e.printStackTrace()
                    return null
                }
                // Libarchive knows Zstandard, for example.
                if (entries.none { it.isEncrypted } && entries.any { !it.isSupported }) {
                    return null
                }
                val reader = SevenZipReader(sevenZip, javaFile, entries, null, false)
                return SevenZipArchive(javaFile, version, reader)
            }
            for (password in passwords.asReversed()) {
                val entries = try {
                    SevenZipReader.readEntries(sevenZip, javaFile, password)
                } catch (e: SevenZipPasswordException) {
                    continue
                } catch (e: IOException) {
                    throw e.toFileSystemException(file)
                }
                val reader = SevenZipReader(sevenZip, javaFile, entries, password, true)
                return SevenZipArchive(javaFile, version, reader)
            }
            throw ArchivePasswordRequiredException(file, null, isPasswordNew)
        }

        /** Returns null if libarchive should open it */
        @Throws(InterruptedIOException::class)
        private fun readZipEntries(sevenZip: SevenZip, archiveFile: File): List<SevenZipEntry>? =
            try {
                if (SevenZipReader.isZip(archiveFile)) {
                    SevenZipReader.readEntries(sevenZip, archiveFile, null, SevenZipFormat.ZIP)
                        .takeIf { entries ->
                            entries.all { it.isSupported && !it.isEncrypted }
                                && entries.distinctBy { it.path }.size == entries.size
                        }
                } else {
                    null
                }
            } catch (e: InterruptedIOException) {
                throw e
            } catch (e: IOException) {
                e.printStackTrace()
                null
            }

        private val File.version: Pair<Long, Long>
            get() = lastModified() to length()
    }
}

/** An exception that shows the user its message, and nothing else */
class SevenZipFileSystemException(file: Path, message: String?) :
    FileSystemException(file.toString(), null, message) {
    override fun toString(): String = reason ?: super.toString()
}

/** For what libarchive says about an archive that is on a server, or that 7-Zip can't run for */
fun createSevenZipUnsupportedException(file: Path): FileSystemException =
    SevenZipFileSystemException(file, application.getString(R.string.seven_zip_unsupported))

private fun IOException.toFileSystemException(file: Path): IOException {
    val exception = when (this) {
        is SevenZipPasswordException -> ArchivePasswordRequiredException(file, message, true)
        is SevenZipException -> SevenZipFileSystemException(file, message)
        else -> return this
    }
    exception.initCause(this)
    return exception
}

private fun SevenZipEntry.toEntry(): ReadArchive.Entry {
    val type = when (mode?.first()) {
        'l' -> PosixFileType.SYMBOLIC_LINK
        'b' -> PosixFileType.BLOCK_DEVICE
        'c' -> PosixFileType.CHARACTER_DEVICE
        'p' -> PosixFileType.FIFO
        's' -> PosixFileType.SOCKET
        else -> if (isDirectory) PosixFileType.DIRECTORY else PosixFileType.REGULAR_FILE
    }
    val mode = mode?.toMode()
        ?: if (isDirectory) PosixFileMode.DIRECTORY_DEFAULT else PosixFileMode.FILE_DEFAULT
    return ReadArchive.Entry(
        path, isEncrypted, lastModifiedTime?.let { FileTime.from(it) },
        lastAccessTime?.let { FileTime.from(it) }, creationTime?.let { FileTime.from(it) }, type,
        size, null, null, mode, null
    )
}

/** Of the likes of -rwxr-xr-x */
private fun String.toMode(): Set<PosixFileModeBit> =
    buildSet {
        val permissions = listOf(
            PosixFileModeBit.OWNER_READ, PosixFileModeBit.OWNER_WRITE,
            PosixFileModeBit.OWNER_EXECUTE, PosixFileModeBit.GROUP_READ,
            PosixFileModeBit.GROUP_WRITE, PosixFileModeBit.GROUP_EXECUTE,
            PosixFileModeBit.OTHERS_READ, PosixFileModeBit.OTHERS_WRITE,
            PosixFileModeBit.OTHERS_EXECUTE
        )
        for ((index, permission) in permissions.withIndex()) {
            // S and T are for the likes of set-user-ID without being executable.
            if (this@toMode[index + 1] !in "-ST") {
                this += permission
            }
        }
        if (this@toMode[3] in "sS") {
            this += PosixFileModeBit.SET_USER_ID
        }
        if (this@toMode[6] in "sS") {
            this += PosixFileModeBit.SET_GROUP_ID
        }
        if (this@toMode[9] in "tT") {
            this += PosixFileModeBit.STICKY
        }
    }
