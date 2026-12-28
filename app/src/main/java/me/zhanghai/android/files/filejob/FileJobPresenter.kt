/*
 * BS: shows the progress of a file job in a dialog, which becomes a notification with its hide
 * button. Only while the app isn't on screen there's always a notification, because Android would
 * stop the job without one. It ends with a toast, and if there was a notification, another one
 * with the result.
 */

package me.zhanghai.android.files.filejob

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.notificationManager
import me.zhanghai.android.files.util.createIntent
import me.zhanghai.android.files.util.putArgs
import me.zhanghai.android.files.util.showToast
import me.zhanghai.android.files.util.startActivitySafe

class FileJobProgress(
    val title: CharSequence,
    val text: CharSequence?,
    val max: Int,
    val progress: Int,
    val isIndeterminate: Boolean,
    val canCancel: Boolean
)

class FileJobPresenter(private val job: FileJob) {
    private val lock = Any()

    private val _progressLiveData = MutableLiveData<FileJobProgress?>()

    /** Null once it's finished */
    val progressLiveData: LiveData<FileJobProgress?>
        get() = _progressLiveData

    private var progress: FileJobProgress? = null

    /** When it started, or got its last answer from a dialog */
    private var startNanos = System.nanoTime()

    private var isDialogShown = false
    private var isHidden = false
    private var isCanceled = false
    private var isNotified = false
    private var isFinished = false

    private val isAppVisible: Boolean
        get() = ProcessLifecycleOwner.get().lifecycle.currentState
            .isAtLeast(Lifecycle.State.STARTED)

    fun update(progress: FileJobProgress) {
        val shouldShowDialog = synchronized(lock) {
            if (isFinished) {
                return
            }
            this.progress = progress
            _progressLiveData.postValue(progress)
            updateNotificationLocked()
            (!isDialogShown && !isHidden && !isCanceled && isAppVisible
                && System.nanoTime() - startNanos >= DIALOG_DELAY_NANOS)
                .also { if (it) isDialogShown = true }
        }
        if (shouldShowDialog) {
            job.service.startActivitySafe(createDialogIntent())
        }
    }

    /** Only count time that isn't spent waiting for an answer, so that dialogs don't pile up */
    fun <T> awaitUser(block: suspend CoroutineScope.() -> T): T =
        try {
            runBlocking(block = block)
        } finally {
            synchronized(lock) { startNanos = System.nanoTime() }
        }

    fun hide() {
        synchronized(lock) {
            isHidden = true
            updateNotificationLocked()
        }
    }

    fun cancel() {
        synchronized(lock) { isCanceled = true }
        FileJobService.cancelJob(job.id)
    }

    /** From tapping the notification */
    fun onDialogCreated() {
        synchronized(lock) {
            isDialogShown = true
            isHidden = false
            updateNotificationLocked()
        }
    }

    /** It may have been swiped away with the app, and has to come back then */
    fun onDialogDestroyed() {
        synchronized(lock) { isDialogShown = false }
    }

    fun onAppVisibilityChanged() {
        synchronized(lock) { updateNotificationLocked() }
    }

    /** @param message null for nothing to say, for example because the user canceled it */
    fun finish(isSuccessful: Boolean, message: String?) {
        val service = job.service
        val progress: FileJobProgress?
        val wasNotified: Boolean
        synchronized(lock) {
            if (isFinished) {
                return
            }
            isFinished = true
            progress = this.progress
            wasNotified = isNotified
            service.notificationManager.cancel(job.id)
            _progressLiveData.postValue(null)
        }
        message?.let { service.showToast(it) }
        if (wasNotified && (isSuccessful || message != null)) {
            notifyResult(isSuccessful, message ?: progress!!.title)
        }
    }

    private fun updateNotificationLocked() {
        val progress = progress
        if (progress == null || isFinished) {
            return
        }
        val service = job.service
        if (isHidden || !isAppVisible) {
            try {
                service.notificationManager.notify(job.id, createNotification(progress))
                isNotified = true
            } catch (e: IllegalStateException) {
                // Android doesn't always allow the first one in the background.
                e.printStackTrace()
            }
        } else if (isNotified) {
            service.notificationManager.cancel(job.id)
            isNotified = false
        }
    }

    private fun createNotification(progress: FileJobProgress) =
        fileJobNotificationTemplate.createBuilder(job.service).apply {
            setContentTitle(progress.title)
            setContentText(progress.text)
            setProgress(progress.max, progress.progress, progress.isIndeterminate)
            setContentIntent(
                PendingIntent.getActivity(
                    job.service, job.id, createDialogIntent(), PENDING_INTENT_FLAGS
                )
            )
            if (progress.canCancel) {
                addAction(
                    R.drawable.close_icon_white_24dp,
                    job.service.getString(android.R.string.cancel),
                    PendingIntent.getBroadcast(
                        job.service, job.id + 1, FileJobReceiver.createIntent(job.id),
                        PENDING_INTENT_FLAGS
                    )
                )
            }
        }.build()

    @SuppressLint("MissingPermission")
    private fun notifyResult(isSuccessful: Boolean, text: CharSequence) {
        val service = job.service
        val launchIntent = service.packageManager.getLaunchIntentForPackage(service.packageName)
        val notification = fileJobNotificationTemplate.createBuilder(service)
            .setOngoing(false)
            .setAutoCancel(true)
            .setContentTitle(
                service.getString(
                    if (isSuccessful) R.string.file_job_finished else R.string.file_job_failed
                )
            )
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .apply {
                launchIntent?.let {
                    setContentIntent(
                        PendingIntent.getActivity(service, job.id, it, PENDING_INTENT_FLAGS)
                    )
                }
            }
            .build()
        // With its own ID, because the progress may only be about to disappear.
        notificationManager.notify(job.id.inv(), notification)
    }

    private fun createDialogIntent(): Intent =
        FileJobProgressDialogActivity::class.createIntent()
            .putArgs(FileJobProgressDialogFragment.Args(job.id))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    companion object {
        private const val DIALOG_DELAY_NANOS = 500_000_000L

        private const val PENDING_INTENT_FLAGS =
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    }
}
