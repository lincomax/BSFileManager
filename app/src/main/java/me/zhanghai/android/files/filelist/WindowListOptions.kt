/*
 * BS windows: search and sort in the top bar of the windows that aren't a file list
 */

package me.zhanghai.android.files.filelist

import android.content.Context
import android.view.Menu
import android.view.MenuItem
import androidx.appcompat.widget.SearchView
import me.zhanghai.android.files.R
import me.zhanghai.android.files.ui.FixQueryChangeSearchView

private const val MENU_SEARCH = 10
private const val MENU_SORT = 11
private const val MENU_SORT_ASCENDING = 12
private const val MENU_SORT_FIRST = 20
private const val GROUP_SORT = 1

/**
 * The search box and sort menu that sit next to the ⋮ menu on Local, kept for a window that lists
 * its own items. [sortLabels] are the names of the ways to sort, starting with [sortIndex].
 * [onChanged] is called when the query or the sort changes.
 */
class WindowListOptions(
    private val sortLabels: List<Int>,
    sortIndex: Int,
    ascending: Boolean,
    private val onChanged: () -> Unit
) {
    var query = ""
        private set
    var sortIndex = sortIndex
        private set
    var ascending = ascending
        private set
    private var searchExpanded = false

    /** Adds search and sort in front of whatever else the window puts in the menu */
    fun addTo(menu: Menu, context: Context) {
        val searchItem = menu.add(Menu.NONE, MENU_SEARCH, Menu.NONE, R.string.search)
            .setIcon(R.drawable.search_icon_control_normal_24dp)
        val searchView = FixQueryChangeSearchView(context)
        searchItem.actionView = searchView
        searchItem.setShowAsAction(
            MenuItem.SHOW_AS_ACTION_ALWAYS or MenuItem.SHOW_AS_ACTION_COLLAPSE_ACTION_VIEW
        )
        // same order as the file list: the expand listener runs before SearchView resets its text
        searchView.setOnSearchClickListener {
            searchExpanded = true
            searchView.setQuery(query, false)
        }
        searchItem.setOnActionExpandListener(object : MenuItem.OnActionExpandListener {
            override fun onMenuItemActionExpand(item: MenuItem): Boolean = true

            override fun onMenuItemActionCollapse(item: MenuItem): Boolean {
                searchExpanded = false
                setQuery("")
                return true
            }
        })
        searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String): Boolean = true

            override fun onQueryTextChange(query: String): Boolean {
                if (searchView.shouldIgnoreQueryChange) {
                    return false
                }
                setQuery(query)
                return false
            }
        })
        if (searchExpanded) {
            searchItem.expandActionView()
        }

        val sortMenu = menu.addSubMenu(
            Menu.NONE, MENU_SORT, Menu.NONE, R.string.file_list_action_view_sort
        )
        sortMenu.item
            .setIcon(R.drawable.sort_icon_control_normal_24dp)
            .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
        sortLabels.forEachIndexed { index, label ->
            sortMenu.add(GROUP_SORT, MENU_SORT_FIRST + index, Menu.NONE, label)
        }
        // only counts for items already added
        sortMenu.setGroupCheckable(GROUP_SORT, true, true)
        sortMenu.findItem(MENU_SORT_FIRST + sortIndex).isChecked = true
        sortMenu.add(
            Menu.NONE, MENU_SORT_ASCENDING, Menu.NONE,
            R.string.file_list_action_sort_order_ascending
        ).apply {
            isCheckable = true
            isChecked = ascending
        }
    }

    fun onItemSelected(item: MenuItem): Boolean =
        when (item.itemId) {
            in MENU_SORT_FIRST until MENU_SORT_FIRST + sortLabels.size -> {
                item.isChecked = true
                sortIndex = item.itemId - MENU_SORT_FIRST
                onChanged()
                true
            }
            MENU_SORT_ASCENDING -> {
                ascending = !ascending
                item.isChecked = ascending
                onChanged()
                true
            }
            else -> false
        }

    private fun setQuery(newQuery: String) {
        if (newQuery != query) {
            query = newQuery
            onChanged()
        }
    }
}
