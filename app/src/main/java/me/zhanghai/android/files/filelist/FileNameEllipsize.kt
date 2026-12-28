/*
 * BS: the "Wrap long file names" setting
 */

package me.zhanghai.android.files.filelist

import android.text.TextUtils
import android.widget.TextView
import me.zhanghai.android.files.compat.isSingleLineCompat

/** Null shows the whole name, on as many lines as it takes. */
fun TextView.setFileNameEllipsize(nameEllipsize: TextUtils.TruncateAt?) {
    val isSingleLine = nameEllipsize != null
    if (isSingleLineCompat != isSingleLine) {
        setSingleLine(isSingleLine)
    }
    ellipsize = nameEllipsize
    isSelected = nameEllipsize == TextUtils.TruncateAt.MARQUEE
}
