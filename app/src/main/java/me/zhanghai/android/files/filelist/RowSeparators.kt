/*
 * BS: the "Row separators" setting
 */

package me.zhanghai.android.files.filelist

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import androidx.lifecycle.LifecycleOwner
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.roundToInt
import me.zhanghai.android.files.R
import me.zhanghai.android.files.compat.getColorCompat
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.getDimensionPixelSize

/** Draws a line along the bottom of each row. It's inside the row, so it doesn't take any space. */
private class RowSeparators(context: Context) : RecyclerView.ItemDecoration() {
    private val height = context.getDimensionPixelSize(R.dimen.file_list_separator_height)
    private val margin = context.getDimensionPixelSize(R.dimen.file_list_separator_margin)
    private val color = context.getColorCompat(R.color.file_list_separator)
    private val paint = Paint().also { it.color = color }
    private val colorAlpha = paint.alpha

    var isVisible = false

    override fun onDrawOver(canvas: Canvas, parent: RecyclerView, state: RecyclerView.State) {
        if (!isVisible || isGrid(parent)) {
            return
        }
        for (index in 0..<parent.childCount) {
            val row = parent.getChildAt(index)
            val bottom = row.bottom + row.translationY
            // rows can be fading in or out
            paint.alpha = (colorAlpha * row.alpha).roundToInt()
            canvas.drawRect(
                (row.left + margin).toFloat(), bottom - height, (row.right - margin).toFloat(),
                bottom, paint
            )
        }
    }

    private fun isGrid(parent: RecyclerView): Boolean {
        val layoutManager = parent.layoutManager
        return layoutManager is GridLayoutManager && layoutManager.spanCount > 1
    }
}

fun RecyclerView.addRowSeparators(lifecycleOwner: LifecycleOwner) {
    val separators = RowSeparators(context)
    addItemDecoration(separators)
    Settings.FILE_LIST_SEPARATORS.observe(lifecycleOwner) {
        separators.isVisible = it
        invalidate()
    }
}
