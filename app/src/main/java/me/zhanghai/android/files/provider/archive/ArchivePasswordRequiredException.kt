/*
 * Copyright (c) 2023 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.archive

import android.content.Context
import java8.nio.file.Path
import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.fileaction.ArchivePasswordDialogActivity
import me.zhanghai.android.files.fileaction.ArchivePasswordDialogFragment
import me.zhanghai.android.files.provider.common.UserAction
import me.zhanghai.android.files.provider.common.UserActionRequiredException
import me.zhanghai.android.files.provider.root.isRunningAsRoot
import me.zhanghai.android.files.util.createIntent
import me.zhanghai.android.files.util.putArgs
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume

class ArchivePasswordRequiredException(
    private val file: Path,
    reason: String?,
    // BS
    private val isPasswordWrong: Boolean = false
) :
    UserActionRequiredException(file.toString(), null, reason) {

    override fun getUserAction(continuation: Continuation<Boolean>, context: Context): UserAction {
        return UserAction(
            ArchivePasswordDialogActivity::class.createIntent().putArgs(
                ArchivePasswordDialogFragment.Args(file, isPasswordWrong) {
                    continuation.resume(it)
                }
            ), ArchivePasswordDialogFragment.getTitle(context),
            // BS: the archive's name, because the root of an archive doesn't have one
            ArchivePasswordDialogFragment.getMessage(file.archiveFile, context)
        )
    }

    // BS: this is what shows up in lists and error dialogs
    override fun toString(): String =
        if (isRunningAsRoot) {
            super.toString()
        } else {
            ArchivePasswordDialogFragment.getMessage(file.archiveFile, application)
        }
}
