// BS

package me.zhanghai.android.files.filejob

import android.app.Dialog
import android.content.DialogInterface
import android.os.Bundle
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDialogFragment
import androidx.core.view.isInvisible
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.parcelize.Parcelize
import me.zhanghai.android.files.R
import me.zhanghai.android.files.databinding.FileJobProgressDialogBinding
import me.zhanghai.android.files.util.ParcelableArgs
import me.zhanghai.android.files.util.args
import me.zhanghai.android.files.util.finish
import me.zhanghai.android.files.util.layoutInflater

class FileJobProgressDialogFragment : AppCompatDialogFragment() {
    private val args by args<Args>()

    private lateinit var binding: FileJobProgressDialogBinding

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val presenter = FileJobService.getJob(args.jobId)?.presenter
        val dialog = MaterialAlertDialogBuilder(requireContext(), theme)
            // There has to be one for setTitle() to work later.
            .setTitle(presenter?.progressLiveData?.value?.title ?: " ")
            .apply {
                binding = FileJobProgressDialogBinding.inflate(context.layoutInflater)
                setView(binding.root)
            }
            .setPositiveButton(R.string.file_job_hide) { _, _ -> hide() }
            .setNegativeButton(android.R.string.cancel) { _, _ ->
                FileJobService.getJob(args.jobId)?.presenter?.cancel()
                finish()
            }
            .create()
            .apply { setCanceledOnTouchOutside(false) }
        if (presenter != null) {
            presenter.progressLiveData.observe(this) { onProgressChanged(dialog, it) }
        } else {
            finish()
        }
        return dialog
    }

    private fun onProgressChanged(dialog: AlertDialog, progress: FileJobProgress?) {
        if (progress == null) {
            finish()
            return
        }
        dialog.setTitle(progress.title)
        binding.progressText.text = progress.text
        val hasPercent = !progress.isIndeterminate && progress.max > 0
        binding.percentText.isInvisible = !hasPercent
        if (hasPercent) {
            binding.percentText.text = getString(
                R.string.file_job_percent_format,
                (progress.progress * 100L / progress.max).coerceAtMost(100).toInt()
            )
        }
        binding.progress.isIndeterminate = !hasPercent
        binding.progress.max = progress.max
        binding.progress.progress = progress.progress
    }

    private fun hide() {
        FileJobService.getJob(args.jobId)?.presenter?.hide()
        finish()
    }

    // The back button hides it, because canceling by accident would be worse.
    override fun onCancel(dialog: DialogInterface) {
        super.onCancel(dialog)

        hide()
    }

    @Parcelize
    class Args(val jobId: Int) : ParcelableArgs
}
