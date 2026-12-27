/*
 * Copyright (c) 2018 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filelist

import android.os.AsyncTask
import android.os.Handler
import android.os.Looper
import androidx.annotation.MainThread
import androidx.annotation.WorkerThread
import java8.nio.file.DirectoryIteratorException
import java8.nio.file.Path
import me.zhanghai.android.files.file.FileItem
import me.zhanghai.android.files.file.loadFileItem
import me.zhanghai.android.files.provider.common.newDirectoryStream
import me.zhanghai.android.files.provider.linux.isLinuxPath
import me.zhanghai.android.files.util.CloseableLiveData
import me.zhanghai.android.files.util.Failure
import me.zhanghai.android.files.util.Loading
import me.zhanghai.android.files.util.Stateful
import me.zhanghai.android.files.util.Success
import me.zhanghai.android.files.util.valueCompat
import java.io.IOException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Future

class FileListLiveData(private val path: Path) : CloseableLiveData<Stateful<List<FileItem>>>() {
    private var future: Future<Unit>? = null

    private val observer: PathObserver

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var isChangedWhileInactive = false

    init {
        loadValue()
        observer = PathObserver(path) { onChangeObserved() }
    }

    fun loadValue() {
        future?.cancel(true)
        value = Loading(value?.value)
        future = (AsyncTask.THREAD_POOL_EXECUTOR as ExecutorService).submit<Unit> {
            val value = try {
                path.newDirectoryStream().use { directoryStream ->
                    val fileList = mutableListOf<FileItem>()
                    for (path in directoryStream) {
                        try {
                            fileList.add(path.loadFileItem())
                        } catch (e: DirectoryIteratorException) {
                            // TODO: Ignoring such a file can be misleading and we need to support
                            //  files without information.
                            e.printStackTrace()
                        } catch (e: IOException) {
                            e.printStackTrace()
                        }
                    }
                    Success(fileList as List<FileItem>)
                }
            } catch (e: Exception) {
                Failure(valueCompat.value, e)
            }
            postValue(value)
            // BS: the dates just loaded may be old ones, see loadChangedDirectory()
            if (value is Success && path.isLinuxPath) {
                refreshDirectories(value)
            }
        }
    }

    /**
     * BS: updates folders that had items added or removed, which [observer] doesn't report, without
     * showing it as loading
     */
    @MainThread
    fun refreshDirectories() {
        // Anything else is either still loading or has nothing to update.
        val value = value as? Success ?: return
        future?.cancel(true)
        future = (AsyncTask.THREAD_POOL_EXECUTOR as ExecutorService).submit<Unit> {
            refreshDirectories(value)
        }
    }

    @WorkerThread
    private fun refreshDirectories(oldValue: Success<List<FileItem>>) {
        if (!path.isLocalPath) {
            return
        }
        var isChanged = false
        val files = oldValue.value.map { file ->
            if (Thread.currentThread().isInterrupted) {
                return
            }
            val changedFile = if (file.attributes.isDirectory) loadChangedDirectory(file) else null
            if (changedFile != null) {
                isChanged = true
            }
            changedFile ?: file
        }
        if (!isChanged) {
            return
        }
        mainHandler.post {
            // A load that started in the meantime knows better.
            if (value === oldValue) {
                value = Success(files)
            }
        }
    }

    /** Null if the modified date is still the same */
    @WorkerThread
    private fun loadChangedDirectory(file: FileItem): FileItem? {
        val path = file.path
        if (path.isLinuxPath) {
            // Android remembers the dates of folders in shared storage, and may not notice when
            // another app changes one. Reading from the folder makes it look again.
            try {
                path.newDirectoryStream().use { it.iterator().hasNext() }
            } catch (e: DirectoryIteratorException) {
                // Ignored.
            } catch (e: IOException) {
                // Ignored.
            }
        }
        val newFile = try {
            path.loadFileItem()
        } catch (e: IOException) {
            return null
        }
        return newFile.takeIf {
            it.attributes.lastModifiedTime() != file.attributes.lastModifiedTime()
        }
    }

    private fun onChangeObserved() {
        if (hasActiveObservers()) {
            loadValue()
        } else {
            isChangedWhileInactive = true
        }
    }

    override fun onActive() {
        if (isChangedWhileInactive) {
            loadValue()
            isChangedWhileInactive = false
        }
    }

    override fun close() {
        observer.close()
        future?.cancel(true)
    }
}
