/*
 * BS: type where a standard folder is. Left empty, it goes back to the usual place.
 */

package me.zhanghai.android.files.settings

import android.view.LayoutInflater
import androidx.annotation.StringRes
import androidx.fragment.app.Fragment
import java8.nio.file.Path
import kotlinx.parcelize.Parcelize
import kotlinx.parcelize.WriteWith
import me.zhanghai.android.files.R
import me.zhanghai.android.files.filelist.NameDialogFragment
import me.zhanghai.android.files.filelist.PathDialogFragment
import me.zhanghai.android.files.filelist.toUserFriendlyString
import me.zhanghai.android.files.navigation.StandardDirectory
import me.zhanghai.android.files.util.ParcelableArgs
import me.zhanghai.android.files.util.ParcelableParceler
import me.zhanghai.android.files.util.args
import me.zhanghai.android.files.util.putArgs
import me.zhanghai.android.files.util.show

class StandardDirectoryPathDialogFragment : PathDialogFragment() {
    private val args by args<Args>()

    override val listener: Listener
        get() = super.listener as Listener

    @StringRes
    override val titleRes: Int = R.string.settings_standard_directory_path_title

    override val initialName: String?
        get() = args.path.toUserFriendlyString()

    private val defaultName: String
        get() = args.defaultPath.toUserFriendlyString()

    override val name: String
        get() = super.name.ifEmpty { defaultName }

    override fun onInflateBinding(inflater: LayoutInflater): Binding =
        super.onInflateBinding(inflater).apply { nameLayout.placeholderText = defaultName }

    override fun onOk(path: Path) {
        listener.setStandardDirectoryPath(args.key, path.takeIf { it != args.defaultPath })
    }

    companion object {
        fun show(standardDirectory: StandardDirectory, fragment: Fragment) {
            StandardDirectoryPathDialogFragment().putArgs(
                Args(standardDirectory.key, standardDirectory.path, standardDirectory.defaultPath)
            ).show(fragment)
        }
    }

    @Parcelize
    class Args(
        val key: String,
        val path: @WriteWith<ParcelableParceler> Path,
        val defaultPath: @WriteWith<ParcelableParceler> Path
    ) : ParcelableArgs

    interface Listener : NameDialogFragment.Listener {
        /** [customPath] is null for the usual place */
        fun setStandardDirectoryPath(key: String, customPath: Path?)
    }
}
