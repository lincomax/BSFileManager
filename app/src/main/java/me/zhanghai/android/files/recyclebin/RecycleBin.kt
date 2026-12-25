/*
 * BS: recycle bin. Deleted files are renamed into a hidden folder on the same storage:
 *
 *   <storage>/.xRecycleBS/<deletion time>-<depth>/<original folders>/<name>
 *
 * The path itself says when an item was deleted and where it came from (depth is how many original
 * folders come before the item), so there's no list file that could get lost or damaged.
 */

package me.zhanghai.android.files.recyclebin

import android.content.Context
import androidx.annotation.MainThread
import androidx.annotation.WorkerThread
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import java.io.IOException
import java8.nio.file.DirectoryIteratorException
import java8.nio.file.FileAlreadyExistsException
import java8.nio.file.FileVisitResult
import java8.nio.file.Files
import java8.nio.file.LinkOption
import java8.nio.file.Path
import java8.nio.file.Paths
import java8.nio.file.SimpleFileVisitor
import java8.nio.file.StandardCopyOption
import java8.nio.file.attribute.BasicFileAttributes
import me.zhanghai.android.files.compat.directoryCompat
import me.zhanghai.android.files.compat.isPrimaryCompat
import me.zhanghai.android.files.file.FileItem
import me.zhanghai.android.files.file.loadFileItem
import me.zhanghai.android.files.filejob.FileJobService
import me.zhanghai.android.files.provider.common.createDirectory
import me.zhanghai.android.files.provider.common.createFile
import me.zhanghai.android.files.provider.common.delete
import me.zhanghai.android.files.provider.common.exists
import me.zhanghai.android.files.provider.common.isDirectory
import me.zhanghai.android.files.provider.common.moveTo
import me.zhanghai.android.files.provider.common.newDirectoryStream
import me.zhanghai.android.files.provider.linux.isLinuxPath
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.storage.StorageVolumeListLiveData
import me.zhanghai.android.files.util.asFileName
import me.zhanghai.android.files.util.valueCompat

/** An item in the bin. [batch] is the <time>-<depth> folder holding it. */
class RecycledFile(
    val file: FileItem,
    val original: Path,
    /** Original folder inside its storage, empty for the top folder */
    val originalFolder: String,
    val deletedMillis: Long,
    val batch: Path
) {
    val path: Path
        get() = file.path
}

object RecycleBin {
    const val DIRECTORY_NAME = ".xRecycleBS"

    private val BATCH_NAME = Regex("(\\d{1,18})-(\\d{1,4})")

    /** Other names Android has for the main storage */
    private val PRIMARY_ALIASES = listOf("/sdcard", "/storage/self/primary", "/mnt/sdcard")

    /** Android gives these folders their own storage, so nothing can be renamed out of them */
    private val PRIVATE_ANDROID_DIRECTORIES = listOf("data", "obb")

    private val mutableChanges = MutableLiveData(Unit)

    /** Fires when something went into or out of the bin */
    val changes: LiveData<Unit> = mutableChanges

    /** Items a job is already deleting or restoring, so they aren't shown or picked up again */
    private val busyPaths = mutableSetOf<Path>()

    private var lastTime = 0L

    private class Volume(val root: Path, val isPrimary: Boolean)

    private val volumes: List<Volume>
        get() = StorageVolumeListLiveData.valueCompat.mapNotNull { volume ->
            volume.directoryCompat?.let { Volume(Paths.get(it.path), volume.isPrimaryCompat) }
        }

    /** A file's storage, and its path inside it */
    private class Location(val root: Path, val relativePath: Path)

    private fun locate(path: Path): Location? {
        if (!path.isLinuxPath || !path.isAbsolute) {
            return null
        }
        val volumes = volumes
        val primary = volumes.find { it.isPrimary }
        val roots = volumes.map { it.root to it.root } +
            if (primary != null) PRIMARY_ALIASES.map { Paths.get(it) to primary.root } else listOf()
        val (prefix, root) = roots.find { (prefix, _) -> path != prefix && path.startsWith(prefix) }
            ?: return null
        val relativePath = prefix.relativize(path)
        val names = relativePath.nameStrings
        if (names.first() == DIRECTORY_NAME) {
            return null
        }
        if (names.size >= 2 && names[0].equals("Android", true)
            && PRIVATE_ANDROID_DIRECTORIES.any { names[1].equals(it, true) }) {
            return null
        }
        return Location(root, relativePath)
    }

    // Material's relative paths can't be looped over, or give a parent when there's only one name
    private val Path.nameStrings: List<String>
        get() = List(nameCount) { getName(it).toString() }

    /** False for network files, archives, the bin itself and other places with no bin */
    fun canRecycle(path: Path): Boolean = locate(path) != null

    /** The time to file a delete under. Never the same twice. */
    @Synchronized
    fun newTime(): Long {
        lastTime = maxOf(System.currentTimeMillis(), lastTime + 1)
        return lastTime
    }

    /** Moves a file or folder into the bin. It's a rename, so it's instant and all or nothing. */
    @Throws(IOException::class)
    fun recycle(path: Path, time: Long) {
        val location = locate(path) ?: throw IOException("No recycle bin for $path")
        val bin = location.root.resolve(DIRECTORY_NAME)
        createMissingDirectories(bin)
        // keeps deleted pictures and music out of galleries and players
        val noMedia = bin.resolve(".nomedia")
        if (!noMedia.exists()) {
            try {
                noMedia.createFile()
            } catch (e: IOException) {
                e.printStackTrace()
            }
        }
        val depth = location.relativePath.nameCount - 1
        val batch = bin.resolve("$time-$depth")
        val target = batch.resolve(location.relativePath)
        try {
            createMissingDirectories(target.parent)
            move(path, target)
        } catch (e: IOException) {
            removeEmptyParents(target, batch)
            throw e
        }
    }

    /**
     * Moves an item back to where it was, creating the folders again if they're gone. Never
     * replaces anything: if the name is taken, the item gets a number. Returns the new path.
     */
    @Throws(IOException::class)
    fun restore(file: RecycledFile): Path {
        val directory = file.original.parent
        createMissingDirectories(directory)
        var target = file.original
        var number = 1
        while (true) {
            try {
                move(file.path, target)
                break
            } catch (e: FileAlreadyExistsException) {
                target = directory.resolve(getNumberedName(file, number))
                ++number
            }
        }
        removeEmptyParents(file.path, file.batch)
        return target
    }

    // Files.createDirectories() loops over the path when more than one folder is missing, and
    // Material's paths throw UnsupportedOperationException for that
    @Throws(IOException::class)
    private fun createMissingDirectories(directory: Path) {
        if (directory.isDirectory()) {
            return
        }
        directory.parent?.let { createMissingDirectories(it) }
        try {
            directory.createDirectory()
        } catch (e: FileAlreadyExistsException) {
            // fine if something else created the same folder just now
            if (!directory.isDirectory()) {
                throw e
            }
        }
    }

    // fails with FileAlreadyExistsException instead of replacing the target
    @Throws(IOException::class)
    private fun move(source: Path, target: Path) {
        source.moveTo(target, LinkOption.NOFOLLOW_LINKS, StandardCopyOption.ATOMIC_MOVE)
    }

    private fun getNumberedName(file: RecycledFile, number: Int): String {
        val name = file.original.fileName.toString()
        if (file.file.attributesNoFollowLinks.isDirectory) {
            return "$name ($number)"
        }
        val fileName = name.asFileName()
        val extensions = fileName.extensions
        // a name like ".profile" is all extension
        return if (extensions.isEmpty() || fileName.baseName.isEmpty()) {
            "$name ($number)"
        } else {
            "${fileName.baseName} ($number).$extensions"
        }
    }

    /** Removes the folders that held an item, up to and including [batch], if they're empty */
    private fun removeEmptyParents(path: Path, batch: Path) {
        var directory = path.parent
        while (directory != null && directory.startsWith(batch)) {
            // it's missing if creating the folders failed partway
            if (directory.isDirectory(LinkOption.NOFOLLOW_LINKS)) {
                try {
                    // only ever removes an empty folder
                    directory.delete()
                } catch (e: IOException) {
                    return
                }
            }
            directory = directory.parent
        }
    }

    /** Everything in the bins of all storages */
    @WorkerThread
    fun list(): List<RecycledFile> {
        val files = mutableListOf<RecycledFile>()
        for (volume in volumes) {
            for (batch in listChildren(volume.root.resolve(DIRECTORY_NAME))) {
                val match = BATCH_NAME.matchEntire(batch.fileName.toString()) ?: continue
                val (time, depth) = match.destructured
                collect(batch, batch, depth.toInt(), time.toLong(), volume.root, files)
            }
        }
        return synchronized(busyPaths) { files.filter { it.path !in busyPaths } }
    }

    private fun collect(
        directory: Path,
        batch: Path,
        depth: Int,
        time: Long,
        root: Path,
        files: MutableList<RecycledFile>
    ) {
        for (child in listChildren(directory)) {
            if (depth > 0) {
                if (child.isDirectory(LinkOption.NOFOLLOW_LINKS)) {
                    collect(child, batch, depth - 1, time, root, files)
                }
                continue
            }
            val file = try {
                child.loadFileItem()
            } catch (e: IOException) {
                e.printStackTrace()
                continue
            }
            val relativePath = batch.relativize(child)
            files += RecycledFile(
                file, root.resolve(relativePath),
                relativePath.nameStrings.dropLast(1).joinToString("/"), time, batch
            )
        }
    }

    private fun listChildren(directory: Path): List<Path> =
        try {
            directory.newDirectoryStream().use { it.toList() }
        } catch (e: IOException) {
            // Most often there's just no bin yet.
            emptyList()
        } catch (e: DirectoryIteratorException) {
            e.printStackTrace()
            emptyList()
        }

    /** Size of a file, or of everything in a folder. [checkActive] may throw to stop. */
    @WorkerThread
    fun getSize(path: Path, checkActive: () -> Unit): Long {
        var size = 0L
        try {
            Files.walkFileTree(path, object : SimpleFileVisitor<Path>() {
                override fun visitFile(
                    file: Path,
                    attributes: BasicFileAttributes
                ): FileVisitResult {
                    checkActive()
                    size += attributes.size()
                    return FileVisitResult.CONTINUE
                }

                override fun visitFileFailed(file: Path, exception: IOException): FileVisitResult =
                    FileVisitResult.CONTINUE
            })
        } catch (e: IOException) {
            e.printStackTrace()
        }
        return size
    }

    /** Whether auto-delete is on and this item has been in the bin longer than that */
    fun isExpired(file: RecycledFile): Boolean {
        val days = Settings.RECYCLE_BIN_AUTO_DELETE_DAYS.valueCompat.toIntOrNull() ?: 0
        return days > 0 &&
            System.currentTimeMillis() - file.deletedMillis > days * 24L * 60 * 60 * 1000
    }

    @MainThread
    fun startRestore(files: List<RecycledFile>, context: Context) {
        val paths = setBusy(files)
        FileJobService.restoreRecycled(files, context) { onJobFinished(paths) }
    }

    @MainThread
    fun startDelete(files: List<RecycledFile>, context: Context) {
        val paths = setBusy(files)
        FileJobService.delete(paths, context) {
            files.forEach { removeEmptyParents(it.path, it.batch) }
            onJobFinished(paths)
        }
    }

    private fun setBusy(files: List<RecycledFile>): List<Path> {
        val paths = files.map { it.path }
        synchronized(busyPaths) { busyPaths += paths }
        notifyChanged()
        return paths
    }

    // anything the job left behind, like after an error, shows up again
    private fun onJobFinished(paths: List<Path>) {
        synchronized(busyPaths) { busyPaths -= paths.toSet() }
        notifyChanged()
    }

    fun notifyChanged() {
        mutableChanges.postValue(Unit)
    }
}
