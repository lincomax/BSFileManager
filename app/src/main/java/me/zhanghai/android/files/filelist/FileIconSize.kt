/*
 * BS: the "Large icons" setting, and where the mark of a pinned file goes
 */

package me.zhanghai.android.files.filelist

import android.view.ViewGroup
import android.widget.ImageView
import androidx.core.view.updateLayoutParams
import me.zhanghai.android.files.R
import me.zhanghai.android.files.util.dpToDimensionPixelOffset
import me.zhanghai.android.files.util.dpToDimensionPixelSize

/**
 * The drawings leave a margin around the icon, so filling the whole 48dp touch area makes the icon
 * itself 40dp, the same as thumbnails. BS Icons don't have that margin.
 */
fun ImageView.setFileIconSize(isLarge: Boolean) {
    val size = resources.getDimensionPixelSize(
        when {
            !isLarge -> R.dimen.icon_size
            BsIcons.isEnabled -> R.dimen.large_icon_size
            else -> R.dimen.touch_target_size
        }
    )
    if (layoutParams.width != size) {
        updateLayoutParams {
            width = size
            height = size
        }
    }
}

/** Puts the mark of a pinned file in the top left corner of its icon or thumbnail, just inside it */
fun ImageView.setPinPosition(isDirectory: Boolean, isLargeIcon: Boolean, isThumbnail: Boolean) {
    // in dp, from the corner of the 40dp area that thumbnails fill
    val (start, top) = when {
        isThumbnail || (isLargeIcon && BsIcons.isEnabled) -> 3f to 4f
        !isLargeIcon && BsIcons.isEnabled -> 9.8f to 10.4f
        isLargeIcon -> if (isDirectory) 6f to 9.5f else 9f to 5.5f
        else -> if (isDirectory) 12.9f to 15.3f else 14.3f to 12.6f
    }
    val scale = if (isThumbnail || isLargeIcon) 1f else 0.72f
    val newWidth = context.dpToDimensionPixelSize(10 * scale)
    val newHeight = context.dpToDimensionPixelSize(9 * scale)
    val newStart = context.dpToDimensionPixelOffset(start)
    val newTop = context.dpToDimensionPixelOffset(top)
    val params = layoutParams as ViewGroup.MarginLayoutParams
    if (params.width != newWidth || params.marginStart != newStart || params.topMargin != newTop) {
        updateLayoutParams<ViewGroup.MarginLayoutParams> {
            width = newWidth
            height = newHeight
            marginStart = newStart
            topMargin = newTop
        }
    }
}
