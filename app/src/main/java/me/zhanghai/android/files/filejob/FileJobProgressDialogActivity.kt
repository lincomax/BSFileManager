// BS

package me.zhanghai.android.files.filejob

import android.os.Bundle
import android.view.View
import androidx.fragment.app.commit
import me.zhanghai.android.files.app.AppActivity
import me.zhanghai.android.files.util.args
import me.zhanghai.android.files.util.putArgs

class FileJobProgressDialogActivity : AppActivity() {
    private val args by args<FileJobProgressDialogFragment.Args>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val presenter = FileJobService.getJob(args.jobId)?.presenter
        if (presenter == null) {
            // It just finished.
            finish()
            return
        }
        // Calls ensureSubDecor().
        findViewById<View>(android.R.id.content)
        if (savedInstanceState == null) {
            presenter.onDialogCreated()
            supportFragmentManager.commit {
                add(
                    FileJobProgressDialogFragment().putArgs(args),
                    FileJobProgressDialogFragment::class.java.name
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()

        if (isFinishing) {
            FileJobService.getJob(args.jobId)?.presenter?.onDialogDestroyed()
        }
    }
}
