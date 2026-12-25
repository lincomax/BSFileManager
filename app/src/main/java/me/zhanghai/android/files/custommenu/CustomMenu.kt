/*
 * BS: ⋮ menus whose items can be reordered and hidden in Settings
 */

package me.zhanghai.android.files.custommenu

import android.view.Menu
import androidx.annotation.IdRes
import androidx.annotation.StringRes
import me.zhanghai.android.files.R
import me.zhanghai.android.files.settings.SettingLiveData
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.valueCompat

/** [key] is what gets saved, so it must not change */
class CustomMenuItem(val key: String, @IdRes val id: Int, @StringRes val titleRes: Int)

class CustomMenuEntry(val item: CustomMenuItem, val isShown: Boolean)

enum class CustomMenu(@StringRes val titleRes: Int, private val items: List<CustomMenuItem>) {
    TOP_BAR(
        R.string.custom_menu_top_bar_title, listOf(
            CustomMenuItem("new_window", R.id.action_new_task, R.string.file_list_action_new_task),
            CustomMenuItem(
                "go_up", R.id.action_navigate_up, R.string.file_list_action_navigate_up
            ),
            CustomMenuItem(
                "go_to", R.id.action_navigate_to, R.string.file_list_action_navigate_to
            ),
            CustomMenuItem("refresh", R.id.action_refresh, R.string.refresh),
            CustomMenuItem("select_all", R.id.action_select_all, R.string.select_all),
            CustomMenuItem(
                "show_hidden", R.id.action_show_hidden_files,
                R.string.file_list_action_show_hidden_files
            ),
            CustomMenuItem("share", R.id.action_share, R.string.share),
            CustomMenuItem("copy_path", R.id.action_copy_path, R.string.file_list_action_copy_path),
            CustomMenuItem(
                "terminal", R.id.action_open_in_terminal, R.string.file_list_action_open_in_terminal
            ),
            CustomMenuItem(
                "bookmark", R.id.action_add_bookmark, R.string.file_list_action_add_bookmark
            ),
            CustomMenuItem(
                "shortcut", R.id.action_create_shortcut, R.string.file_list_action_create_shortcut
            )
        )
    ),
    FILE(
        R.string.custom_menu_file_title, listOf(
            CustomMenuItem("open_with", R.id.action_open_with, R.string.file_item_action_open_with),
            CustomMenuItem("cut", R.id.action_cut, R.string.cut),
            CustomMenuItem("copy", R.id.action_copy, R.string.copy),
            CustomMenuItem("delete", R.id.action_delete, R.string.delete),
            CustomMenuItem("rename", R.id.action_rename, R.string.rename),
            CustomMenuItem("pin", R.id.action_pin, R.string.file_item_action_pin),
            CustomMenuItem("extract", R.id.action_extract, R.string.file_item_action_extract),
            CustomMenuItem("archive", R.id.action_archive, R.string.file_item_action_archive),
            CustomMenuItem("share", R.id.action_share, R.string.share),
            CustomMenuItem("copy_path", R.id.action_copy_path, R.string.file_item_action_copy_path),
            CustomMenuItem(
                "bookmark", R.id.action_add_bookmark, R.string.file_item_action_add_bookmark
            ),
            CustomMenuItem(
                "shortcut", R.id.action_create_shortcut, R.string.file_item_action_create_shortcut
            ),
            CustomMenuItem(
                "properties", R.id.action_properties, R.string.file_item_action_properties
            )
        )
    );

    /** Keys in order, separated by commas, with a - in front of hidden ones. Empty is default. */
    val setting: SettingLiveData<String>
        get() = when (this) {
            TOP_BAR -> Settings.CUSTOM_MENU_TOP_BAR
            FILE -> Settings.CUSTOM_MENU_FILE
        }

    /** All items in the chosen order. Items the saved order doesn't know keep their usual place. */
    val entries: List<CustomMenuEntry>
        get() {
            val saved = setting.valueCompat.split(',').mapNotNull { text ->
                items.find { it.key == text.removePrefix("-") }
                    ?.let { CustomMenuEntry(it, !text.startsWith("-")) }
            }.distinctBy { it.item.key }.toMutableList()
            items.forEachIndexed { index, item ->
                if (saved.none { it.item.key == item.key }) {
                    saved.add(index.coerceAtMost(saved.size), CustomMenuEntry(item, true))
                }
            }
            return saved
        }

    fun isShown(@IdRes id: Int): Boolean = entries.none { it.item.id == id && !it.isShown }

    fun move(fromPosition: Int, toPosition: Int) {
        save(entries.toMutableList().apply { add(toPosition, removeAt(fromPosition)) })
    }

    fun setShown(item: CustomMenuItem, isShown: Boolean) {
        save(entries.map { if (it.item.key == item.key) CustomMenuEntry(item, isShown) else it })
    }

    fun reset() {
        setting.putValue("")
    }

    private fun save(entries: List<CustomMenuEntry>) {
        setting.putValue(entries.joinToString(",") { (if (it.isShown) "" else "-") + it.item.key })
    }

    /**
     * Puts the items of an inflated options menu in the chosen order and hides the unchecked ones.
     * Android can't move a menu item, so each is taken out and added again at the end.
     */
    fun applyTo(menu: Menu) {
        for (entry in entries) {
            val old = menu.findItem(entry.item.id) ?: continue
            menu.removeItem(old.itemId)
            menu.add(old.groupId, old.itemId, old.order, old.title).apply {
                isCheckable = old.isCheckable
                isChecked = old.isChecked
                isEnabled = old.isEnabled
                alphabeticShortcut = old.alphabeticShortcut
                isVisible = old.isVisible && entry.isShown
            }
        }
    }
}
