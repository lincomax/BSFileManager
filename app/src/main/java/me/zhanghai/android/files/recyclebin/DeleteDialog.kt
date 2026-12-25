/*
 * BS: the delete dialog: a checkbox chooses between the recycle bin and
 * deleting for good, and the title and question follow it
 */

package me.zhanghai.android.files.recyclebin

import android.widget.FrameLayout
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java8.nio.file.Path
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.zhanghai.android.files.R
import me.zhanghai.android.files.file.asFileSize
import me.zhanghai.android.files.util.dpToDimensionPixelSize

/**
 * The box is always checked at first, so deleting for good takes a deliberate tap. Where there's no
 * bin there's no box, only a warning. [knownSize] is null if it still has to be added up.
 */
fun DialogFragment.createDeleteDialog(
    paths: List<Path>,
    knownSize: Long?,
    recycleMessage: String,
    deleteMessage: String,
    onConfirmed: (permanently: Boolean) -> Unit
): AlertDialog {
    val canRecycle = paths.all { RecycleBin.canRecycle(it) }
    val builder = MaterialAlertDialogBuilder(requireContext(), theme)
    val context = builder.context
    val checkBox = if (canRecycle) {
        MaterialCheckBox(context).apply {
            setText(R.string.recycle_bin_move_title)
            isChecked = true
        }
    } else {
        null
    }
    if (checkBox != null) {
        val padding = context.dpToDimensionPixelSize(16)
        builder.setView(FrameLayout(context).apply {
            setPaddingRelative(padding, padding / 2, padding, 0)
            addView(checkBox)
        })
    }

    fun isRecycling(): Boolean = checkBox != null && checkBox.isChecked

    var size = knownSize

    fun getTitle(): String =
        getString(if (isRecycling()) R.string.recycle_bin_move_title else R.string.delete)

    fun getMessage(): String {
        val lines = mutableListOf(if (isRecycling()) recycleMessage else deleteMessage)
        val sizeText = size?.asFileSize()?.formatHumanReadable(context)
        if (sizeText != null) {
            lines += getString(R.string.recycle_bin_size_format, sizeText)
        } else if (canRecycle) {
            // being added up below
            lines += getString(
                R.string.recycle_bin_size_format, getString(R.string.recycle_bin_size_unknown)
            )
        }
        if (!canRecycle) {
            lines += getString(R.string.recycle_bin_unavailable_message)
        }
        return lines.joinToString("\n\n")
    }

    val dialog = builder
        .setTitle(getTitle())
        .setMessage(getMessage())
        .setPositiveButton(android.R.string.ok) { _, _ -> onConfirmed(!isRecycling()) }
        .setNegativeButton(android.R.string.cancel, null)
        .create()

    fun update() {
        dialog.setTitle(getTitle())
        dialog.setMessage(getMessage())
    }

    checkBox?.setOnCheckedChangeListener { _, _ -> update() }
    // not for network folders, where going through everything could take minutes
    if (size == null && canRecycle) {
        lifecycleScope.launch {
            size = withContext(Dispatchers.IO) {
                paths.sumOf { RecycleBin.getSize(it) { ensureActive() } }
            }
            update()
        }
    }
    return dialog
}
