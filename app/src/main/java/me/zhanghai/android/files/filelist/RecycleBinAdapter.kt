/*
 * BS: rows of the Recycle Bin window, using the file list's own row layout
 */

package me.zhanghai.android.files.filelist

import android.text.TextUtils
import android.text.format.DateUtils
import android.view.Menu
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.widget.PopupMenu
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import coil.dispose
import coil.load
import java8.nio.file.Path
import me.zhanghai.android.files.R
import me.zhanghai.android.files.databinding.FileItemListBinding
import me.zhanghai.android.files.file.asFileSize
import me.zhanghai.android.files.recyclebin.RecycledFile
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.ui.CheckableItemBackground
import me.zhanghai.android.files.ui.ListAdapter
import me.zhanghai.android.files.util.layoutInflater
import me.zhanghai.android.files.util.valueCompat

/** [size] is null until it's worked out, [folder] is where the item came from */
class RecycleBinRow(
    val file: RecycledFile,
    val size: Long?,
    val folder: String,
    val isChecked: Boolean
)

class RecycleBinAdapter(
    private val listener: Listener
) : ListAdapter<RecycleBinRow, RecycleBinAdapter.ViewHolder>(CALLBACK) {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = FileItemListBinding.inflate(parent.context.layoutInflater, parent, false)
        binding.itemLayout.background = CheckableItemBackground.create(0f, 0f, parent.context)
        binding.appIconBadgeImage.isVisible = false
        binding.badgeImage.isVisible = false
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val row = getItem(position)
        val file = row.file
        val binding = holder.binding
        binding.itemLayout.isChecked = row.isChecked
        binding.iconImage.setFileIconSize(Settings.FILE_LIST_LARGE_ICONS.valueCompat)
        binding.itemLayout.setOnClickListener { listener.onClick(file) }
        binding.itemLayout.setOnLongClickListener {
            listener.toggleSelected(file)
            true
        }
        binding.iconLayout.setOnClickListener { listener.toggleSelected(file) }
        val isBsIcon = BsIcons.isEnabled
        if (holder.boundPath != file.path || holder.isBsIcon != isBsIcon) {
            holder.boundPath = file.path
            holder.isBsIcon = isBsIcon
            bindIcon(binding, file)
        }
        binding.nameText.setFileNameEllipsize(
            if (Settings.FILE_NAME_WRAP.valueCompat) null else TextUtils.TruncateAt.MIDDLE
        )
        binding.nameText.text = file.original.fileName.toString()
        val context = binding.root.context
        val deleted = DateUtils.getRelativeTimeSpanString(
            file.deletedMillis, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS
        )
        val size = row.size?.asFileSize()?.formatHumanReadable(context)
            ?: context.getString(R.string.recycle_bin_size_unknown)
        binding.descriptionText.text = listOf(deleted, size, row.folder)
            .joinToString(context.getString(R.string.file_item_description_separator))
        binding.menuButton.setOnClickListener { showMenu(it, file) }
    }

    private fun showMenu(button: View, file: RecycledFile) {
        val popupMenu = PopupMenu(button.context, button)
        popupMenu.menu.add(
            Menu.NONE, R.id.action_recycle_bin_restore, 0, R.string.recycle_bin_restore
        )
        popupMenu.menu.add(
            Menu.NONE, R.id.action_recycle_bin_delete, 1, R.string.recycle_bin_delete
        )
        popupMenu.setOnMenuItemClickListener {
            when (it.itemId) {
                R.id.action_recycle_bin_restore -> listener.restore(listOf(file))
                R.id.action_recycle_bin_delete -> listener.confirmDelete(listOf(file))
            }
            true
        }
        popupMenu.show()
    }

    private fun bindIcon(binding: FileItemListBinding, file: RecycledFile) {
        val fileItem = file.file
        binding.iconImage.isVisible = true
        binding.iconImage.setFileIcon(fileItem, file.original.fileName.toString())
        val supportsThumbnail = fileItem.supportsThumbnail
        binding.thumbnailImage.apply {
            dispose()
            setImageDrawable(null)
            isVisible = supportsThumbnail
            if (supportsThumbnail) {
                load(fileItem.path to fileItem.attributes) {
                    listener { _, _ -> binding.iconImage.isVisible = false }
                }
            }
        }
    }

    class ViewHolder(val binding: FileItemListBinding) : RecyclerView.ViewHolder(binding.root) {
        var boundPath: Path? = null
        var isBsIcon = false
    }

    interface Listener {
        fun onClick(file: RecycledFile)
        fun toggleSelected(file: RecycledFile)
        fun restore(files: List<RecycledFile>)
        fun confirmDelete(files: List<RecycledFile>)
    }

    companion object {
        private val CALLBACK = object : DiffUtil.ItemCallback<RecycleBinRow>() {
            override fun areItemsTheSame(oldItem: RecycleBinRow, newItem: RecycleBinRow): Boolean =
                oldItem.file.path == newItem.file.path

            override fun areContentsTheSame(
                oldItem: RecycleBinRow,
                newItem: RecycleBinRow
            ): Boolean = oldItem.size == newItem.size && oldItem.isChecked == newItem.isChecked
        }
    }
}
