/*
 * BS: files and folders pinned to the top of the list they're in
 */

package me.zhanghai.android.files.pinnedfiles

import android.os.Handler
import android.os.Looper
import androidx.annotation.AnyThread
import androidx.annotation.MainThread
import java8.nio.file.Path
import me.zhanghai.android.files.provider.linux.isLinuxPath
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.valueCompat
import org.json.JSONArray
import org.json.JSONException

object PinnedFiles {
    private val mainHandler = Handler(Looper.getMainLooper())

    /** What a file is remembered by. Network files need the server as well as the path. */
    fun getKey(path: Path): String =
        if (path.isLinuxPath) path.toString() else path.toUri().toString()

    val keys: Set<String>
        get() = parseKeys(Settings.PINNED_FILES.valueCompat)

    fun parseKeys(value: String): Set<String> {
        if (value.isEmpty()) {
            return emptySet()
        }
        return try {
            val array = JSONArray(value)
            (0..<array.length()).mapTo(linkedSetOf()) { array.getString(it) }
        } catch (e: JSONException) {
            e.printStackTrace()
            emptySet()
        }
    }

    @MainThread
    fun setPinned(paths: List<Path>, isPinned: Boolean) {
        val changedKeys = paths.mapTo(mutableSetOf()) { getKey(it) }
        saveKeys(if (isPinned) keys + changedKeys else keys - changedKeys)
    }

    /** Keeps a pin when the file, or a folder it's in, gets a new name */
    @AnyThread
    fun onRenamed(oldPath: Path, newPath: Path) {
        val oldKey = getKey(oldPath)
        val newKey = getKey(newPath)
        mainHandler.post {
            val oldKeys = keys
            val newKeys = oldKeys.mapTo(linkedSetOf()) {
                if (it == oldKey || it.startsWith("$oldKey/")) newKey + it.substring(oldKey.length)
                else it
            }
            if (newKeys != oldKeys) {
                saveKeys(newKeys)
            }
        }
    }

    private fun saveKeys(keys: Set<String>) {
        Settings.PINNED_FILES.putValue(if (keys.isEmpty()) "" else JSONArray(keys).toString())
    }
}
