/*
 * Copyright (c) 2019 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filejob

import android.os.Handler
import android.os.Looper
import java8.nio.file.Path
import java.io.IOException
import java.io.InterruptedIOException
import java.util.Random

abstract class FileJob {
    val id = Random().nextInt()

    internal lateinit var service: FileJobService
        private set

    // BS
    internal val presenter = FileJobPresenter(this)

    // BS: shown when it's done, unless it's null
    internal var successMessage: String? = null
    internal var failureMessage: String? = null

    // BS: called on the main thread with what the job added, also if it was canceled halfway
    internal var onAdded: ((List<Path>) -> Unit)? = null
    internal val addedPaths = mutableListOf<Path>()
    // BS: what's copied or moved right into this folder counts as added, but not what's further inside
    internal var addedDirectory: Path? = null

    fun runOn(service: FileJobService) {
        this.service = service
        try {
            run()
            // BS
            presenter.finish(true, successMessage)
        } catch (e: InterruptedIOException) {
            // TODO
            e.printStackTrace()
        } catch (e: Exception) {
            e.printStackTrace()
            // BS
            presenter.finish(false, listOfNotNull(failureMessage, e.toString()).joinToString("\n"))
        } finally {
            // BS: if it was canceled
            presenter.finish(false, null)
            val onAdded = onAdded
            if (onAdded != null && addedPaths.isNotEmpty()) {
                val paths = addedPaths.toList()
                Handler(Looper.getMainLooper()).post { onAdded(paths) }
            }
        }
    }

    @Throws(IOException::class)
    protected abstract fun run()
}
