/*
 * BS: the 7-Zip that comes with the app. It's a program, but Android only installs (and allows to
 * run) files named like a library.
 */

package me.zhanghai.android.files.sevenzip

import android.os.Build
import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.provider.root.isRunningAsRoot
import java.io.File

/** Null if it can't run here */
val bundledSevenZip: SevenZip? by lazy {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N || isRunningAsRoot) {
        null
    } else {
        File(application.applicationInfo.nativeLibraryDir, "lib7zz.so")
            .takeIf { it.canExecute() }
            ?.let { SevenZip(it) }
    }
}
