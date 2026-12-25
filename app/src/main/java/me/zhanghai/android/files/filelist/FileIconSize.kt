/*
 * BS: the "Large icons" setting
 */

package me.zhanghai.android.files.filelist

import android.widget.ImageView
import androidx.core.view.updateLayoutParams
import me.zhanghai.android.files.R

/**
 * The drawings leave a margin around the icon, so filling the whole 48dp touch area makes the icon
 * itself 40dp, the same as thumbnails.
 */
fun ImageView.setFileIconSize(isLarge: Boolean) {
    val size = resources.getDimensionPixelSize(
        if (isLarge) R.dimen.touch_target_size else R.dimen.icon_size
    )
    if (layoutParams.width != size) {
        updateLayoutParams {
            width = size
            height = size
        }
    }
}
