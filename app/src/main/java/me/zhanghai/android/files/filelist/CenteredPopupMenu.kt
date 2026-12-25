/*
 * BS: a file's ⋮ menu opened in the middle of the screen, so it is never squashed against the
 * bottom and doesn't need scrolling
 */

package me.zhanghai.android.files.filelist

import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import androidx.appcompat.widget.PopupMenu
import me.zhanghai.android.files.util.dpToDimensionPixelSize
import me.zhanghai.android.files.util.getDimensionPixelSizeByAttr

/**
 * Opens this menu as the normal Android menu, at the button's right edge, but dropped from an
 * invisible point placed so the menu ends up vertically centred on the screen. The items and their
 * handling stay this menu's own.
 */
fun PopupMenu.showCentered(button: View) {
    val context = button.context
    val content = button.rootView.findViewById<View>(android.R.id.content) as? FrameLayout
    val visibleCount = (0 until menu.size()).count { menu.getItem(it).isVisible }
    if (content == null || visibleCount == 0) {
        show()
        return
    }

    // the menu's height: its rows plus the popup's padding above and below
    val rowHeight =
        context.getDimensionPixelSizeByAttr(androidx.appcompat.R.attr.listPreferredItemHeightSmall)
    val menuHeight = visibleCount * rowHeight + context.dpToDimensionPixelSize(16)
    val contentOnScreen = IntArray(2).also { content.getLocationOnScreen(it) }
    val buttonOnScreen = IntArray(2).also { button.getLocationOnScreen(it) }
    val screenHeight = button.rootView.height
    val top = ((screenHeight - menuHeight) / 2).coerceAtLeast(0)

    val anchor = View(context)
    content.addView(anchor, FrameLayout.LayoutParams(button.width, 1))
    anchor.x = (buttonOnScreen[0] - contentOnScreen[0]).toFloat()
    anchor.y = (top - contentOnScreen[1]).toFloat()

    anchor.post {
        val popup = PopupMenu(context, anchor, Gravity.END)
        for (index in 0 until menu.size()) {
            val item = menu.getItem(index)
            popup.menu.add(item.groupId, item.itemId, index, item.title).apply {
                isVisible = item.isVisible
                isEnabled = item.isEnabled
            }
        }
        // runs this menu's own click listener, as tapping its item would
        popup.setOnMenuItemClickListener { menu.performIdentifierAction(it.itemId, 0) }
        popup.setOnDismissListener { content.removeView(anchor) }
        popup.show()
    }
}
