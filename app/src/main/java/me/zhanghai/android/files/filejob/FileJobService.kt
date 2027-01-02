/*
 * Copyright (c) 2019 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filejob

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.annotation.MainThread
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import java8.nio.file.Path
import me.zhanghai.android.files.file.MimeType
import me.zhanghai.android.files.provider.common.PosixFileModeBit
import me.zhanghai.android.files.provider.common.PosixGroup
import me.zhanghai.android.files.provider.common.PosixUser
import me.zhanghai.android.files.recyclebin.RecycledFile
import me.zhanghai.android.files.sevenzip.SevenZipFormat
import me.zhanghai.android.files.util.ForegroundNotificationManager
import me.zhanghai.android.files.util.WakeWifiLock
import me.zhanghai.android.files.util.removeFirst
import java.util.concurrent.Executors
import java.util.concurrent.Future
import me.zhanghai.android.files.compat.removeFirstCompat

class FileJobService : Service() {
    private lateinit var wakeWifiLock: WakeWifiLock

    internal lateinit var notificationManager: ForegroundNotificationManager
        private set

    private val executorService = Executors.newCachedThreadPool()

    private val runningJobs = mutableMapOf<FileJob, Future<*>>()

    // BS
    private val visibilityObserver = LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_START || event == Lifecycle.Event.ON_STOP) {
            val jobs = synchronized(runningJobs) { runningJobs.keys.toList() }
            jobs.forEach { it.presenter.onAppVisibilityChanged() }
        }
    }

    override fun onCreate() {
        super.onCreate()

        // BS
        ProcessLifecycleOwner.get().lifecycle.addObserver(visibilityObserver)

        wakeWifiLock = WakeWifiLock(FileJobService::class.java.simpleName)
        notificationManager = ForegroundNotificationManager(this)
        instance = this

        while (pendingJobs.isNotEmpty()) {
            startJob(pendingJobs.removeFirstCompat())
        }
    }

    override fun onBind(intent: Intent): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    private val jobCount: Int
        get() = synchronized(runningJobs) { runningJobs.size }

    private fun startJob(job: FileJob) {
        // Synchronize on runningJobs to prevent a job from removing itself before being added.
        synchronized(runningJobs) {
            val future = executorService.submit {
                job.runOn(this)
                synchronized(runningJobs) {
                    runningJobs.remove(job)
                    updateWakeWifiLockLocked()
                }
            }
            runningJobs[job] = future
            updateWakeWifiLockLocked()
        }
    }

    private fun cancelJob(id: Int) {
        synchronized(runningJobs) {
            runningJobs.removeFirst { it.key.id == id }?.value?.cancel(true)
            updateWakeWifiLockLocked()
        }
    }

    override fun onDestroy() {
        super.onDestroy()

        instance = null
        // BS
        ProcessLifecycleOwner.get().lifecycle.removeObserver(visibilityObserver)

        synchronized(runningJobs) {
            while (runningJobs.isNotEmpty()) {
                runningJobs.removeFirst().value.cancel(true)
            }
            updateWakeWifiLockLocked()
        }
    }

    // Synchronize on runningJobs to avoid the potential race condition that the lock is
    // acquired after all jobs are finished in a very short time.
    private fun updateWakeWifiLockLocked() {
        wakeWifiLock.isAcquired = jobCount > 0
    }

    companion object {
        private var instance: FileJobService? = null

        private val pendingJobs = mutableListOf<FileJob>()

        val runningJobCount: Int
            @MainThread
            get() = instance?.jobCount ?: 0

        @MainThread
        private fun startJob(job: FileJob, context: Context) {
            val instance = instance
            if (instance != null) {
                instance.startJob(job)
            } else {
                pendingJobs.add(job)
                context.startService(Intent(context, FileJobService::class.java))
            }
        }

        fun archive(
            sources: List<Path>,
            archiveFile: Path,
            format: Int,
            filter: Int,
            password: String?,
            context: Context,
            onAdded: ((List<Path>) -> Unit)? = null
        ) {
            startJob(
                ArchiveFileJob(sources, archiveFile, format, filter, password)
                    .apply { this.onAdded = onAdded }, context
            )
        }

        // BS
        fun archiveSevenZip(
            sources: List<Path>,
            archiveFile: Path,
            format: SevenZipFormat,
            password: String?,
            hideNames: Boolean,
            context: Context,
            onAdded: ((List<Path>) -> Unit)? = null
        ) {
            startJob(
                SevenZipFileJob(sources, archiveFile, format, password, hideNames)
                    .apply { this.onAdded = onAdded }, context
            )
        }

        fun copy(
            sources: List<Path>,
            targetDirectory: Path,
            context: Context,
            onAdded: ((List<Path>) -> Unit)? = null
        ) {
            startJob(CopyFileJob(sources, targetDirectory).apply { this.onAdded = onAdded }, context)
        }

        fun create(
            path: Path,
            createDirectory: Boolean,
            context: Context,
            onAdded: ((List<Path>) -> Unit)? = null
        ) {
            startJob(CreateFileJob(path, createDirectory).apply { this.onAdded = onAdded }, context)
        }

        fun delete(paths: List<Path>, context: Context, onFinished: (() -> Unit)? = null) {
            startJob(DeleteFileJob(paths, onFinished), context)
        }

        // BS
        fun recycle(paths: List<Path>, context: Context) {
            startJob(RecycleFileJob(paths), context)
        }

        // BS
        fun restoreRecycled(files: List<RecycledFile>, context: Context, onFinished: () -> Unit) {
            startJob(RestoreRecycledFileJob(files, onFinished), context)
        }

        fun move(
            sources: List<Path>,
            targetDirectory: Path,
            context: Context,
            onAdded: ((List<Path>) -> Unit)? = null
        ) {
            startJob(MoveFileJob(sources, targetDirectory).apply { this.onAdded = onAdded }, context)
        }

        fun installApk(file: Path, context: Context) {
            startJob(InstallApkJob(file), context)
        }

        fun open(file: Path, mimeType: MimeType, withChooser: Boolean, context: Context) {
            startJob(OpenFileJob(file, mimeType, withChooser), context)
        }

        fun rename(path: Path, newName: String, context: Context) {
            startJob(RenameFileJob(path, newName), context)
        }

        fun restoreSeLinuxContext(path: Path, recursive: Boolean, context: Context) {
            startJob(RestoreFileSeLinuxContextJob(path, recursive), context)
        }

        fun save(source: Path, target: Path, context: Context) {
            startJob(SaveFileJob(source, target), context)
        }

        fun setGroup(path: Path, group: PosixGroup, recursive: Boolean, context: Context) {
            startJob(SetFileGroupJob(path, group, recursive), context)
        }

        fun setMode(
            path: Path,
            mode: Set<PosixFileModeBit>,
            recursive: Boolean,
            uppercaseX: Boolean,
            context: Context
        ) {
            startJob(SetFileModeJob(path, mode, recursive, uppercaseX), context)
        }

        fun setOwner(path: Path, owner: PosixUser, recursive: Boolean, context: Context) {
            startJob(SetFileOwnerJob(path, owner, recursive), context)
        }

        fun setSeLinuxContext(
            path: Path,
            seLinuxContext: String,
            recursive: Boolean,
            context: Context
        ) {
            startJob(SetFileSeLinuxContextJob(path, seLinuxContext, recursive), context)
        }

        fun write(
            file: Path,
            content: ByteArray,
            context: Context,
            listener: ((Boolean) -> Unit)?
        ) {
            startJob(WriteFileJob(file, content, listener), context)
        }

        // BS
        @MainThread
        fun getJob(id: Int): FileJob? =
            instance?.let { service ->
                synchronized(service.runningJobs) {
                    service.runningJobs.keys.firstOrNull { it.id == id }
                }
            }

        @MainThread
        fun cancelJob(id: Int) {
            pendingJobs.removeFirst { it.id == id }
            instance?.cancelJob(id)
        }
    }
}
