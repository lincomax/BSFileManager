/*
 * Copyright (c) 2018 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filelist

import android.app.Dialog
import android.os.Bundle
import androidx.appcompat.app.AppCompatDialogFragment
import androidx.fragment.app.Fragment
import kotlinx.parcelize.Parcelize
import me.zhanghai.android.files.R
import me.zhanghai.android.files.recyclebin.createDeleteDialog
import me.zhanghai.android.files.util.ParcelableArgs
import me.zhanghai.android.files.util.args
import me.zhanghai.android.files.util.getQuantityString
import me.zhanghai.android.files.util.putArgs
import me.zhanghai.android.files.util.show

class ConfirmDeleteFilesDialogFragment : AppCompatDialogFragment() {
    private val args by args<Args>()

    private val listener: Listener
        get() = requireParentFragment() as Listener

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val files = args.files
        val recycleMessage: String
        val deleteMessage: String
        if (files.size == 1) {
            val file = files.single()
            val isDirectory = file.attributesNoFollowLinks.isDirectory
            recycleMessage = getString(
                if (isDirectory) {
                    R.string.recycle_bin_move_message_directory_format
                } else {
                    R.string.recycle_bin_move_message_file_format
                }, file.name
            )
            deleteMessage = getString(
                if (isDirectory) {
                    R.string.file_delete_message_directory_format
                } else {
                    R.string.file_delete_message_file_format
                }, file.name
            )
        } else {
            val allDirectories = files.all { it.attributesNoFollowLinks.isDirectory }
            val allFiles = files.none { it.attributesNoFollowLinks.isDirectory }
            recycleMessage = getQuantityString(
                when {
                    allDirectories -> R.plurals.recycle_bin_move_message_directories_format
                    allFiles -> R.plurals.recycle_bin_move_message_files_format
                    else -> R.plurals.recycle_bin_move_message_mixed_format
                }, files.size, files.size
            )
            deleteMessage = getQuantityString(
                when {
                    allDirectories -> R.plurals.file_delete_message_multiple_directories_format
                    allFiles -> R.plurals.file_delete_message_multiple_files_format
                    else -> R.plurals.file_delete_message_multiple_mixed_format
                }, files.size, files.size
            )
        }
        // folders have to be added up first
        val size = if (files.none { it.attributesNoFollowLinks.isDirectory }) {
            files.sumOf { it.attributesNoFollowLinks.size() }
        } else {
            null
        }
        return createDeleteDialog(files.map { it.path }, size, recycleMessage, deleteMessage) {
            listener.deleteFiles(files, it)
        }
    }

    companion object {
        fun show(files: FileItemSet, fragment: Fragment) {
            ConfirmDeleteFilesDialogFragment().putArgs(Args(files)).show(fragment)
        }
    }

    @Parcelize
    class Args(val files: FileItemSet) : ParcelableArgs

    interface Listener {
        fun deleteFiles(files: FileItemSet, permanently: Boolean)
    }
}
