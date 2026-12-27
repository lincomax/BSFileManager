/*
 * BS: how many items a folder holds, shown under its name in lists
 */

package me.zhanghai.android.files.filelist

import android.util.LruCache
import java8.nio.file.Path
import java8.nio.file.attribute.FileTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import me.zhanghai.android.files.provider.common.EPOCH
import me.zhanghai.android.files.provider.common.isHidden
import me.zhanghai.android.files.provider.common.newDirectoryStream

class FolderItemCount(
    private val lastModifiedTime: FileTime,
    private val visibleCount: Int,
    private val hiddenCount: Int
) {
    /** A folder's modified date changes when items come or go. Without a date there's no telling. */
    fun isUpToDate(lastModifiedTime: FileTime): Boolean =
        lastModifiedTime == this.lastModifiedTime && lastModifiedTime != FileTime::class.EPOCH

    fun getCount(includeHidden: Boolean): Int =
        if (includeHidden) visibleCount + hiddenCount else visibleCount
}

object FolderItemCounts {
    private const val CACHE_SIZE = 2000
    private const val MAX_PARALLEL_LOADS = 4

    private val cache = LruCache<Path, FolderItemCount>(CACHE_SIZE)

    private val dispatcher = Dispatchers.IO.limitedParallelism(MAX_PARALLEL_LOADS)

    /** Network storage would need another trip to the server for every folder */
    fun isSupported(path: Path): Boolean = path.isLocalPath

    fun getCached(path: Path): FolderItemCount? = cache[path]

    /** Null if the folder can't be read */
    suspend fun load(path: Path, lastModifiedTime: FileTime): FolderItemCount? =
        withContext(dispatcher) {
            try {
                var visibleCount = 0
                var hiddenCount = 0
                path.newDirectoryStream().use { directoryStream ->
                    for (child in directoryStream) {
                        ensureActive()
                        if (child.isHidden) ++hiddenCount else ++visibleCount
                    }
                }
                FolderItemCount(lastModifiedTime, visibleCount, hiddenCount)
                    .also { cache.put(path, it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Android keeps some folders closed to apps, so this isn't worth logging.
                null
            }
        }
}
