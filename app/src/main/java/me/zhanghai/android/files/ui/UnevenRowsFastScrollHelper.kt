/*
 * BS: fast scrolling for lists with rows of different heights, such as wrapped file names
 */

package me.zhanghai.android.files.ui

import android.graphics.Canvas
import android.view.MotionEvent
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.roundToInt
import me.zhanghai.android.fastscroll.FastScroller
import me.zhanghai.android.fastscroll.PopupTextProvider
import me.zhanghai.android.fastscroll.Predicate

/**
 * The library's own helper takes every row to be as high as the first one on the screen, so the
 * handle jumps, and dragging it can stop short of the end. Heights are only known for rows that are
 * on the screen, so this goes by the number of rows: with the handle at 30%, the point 30% down the
 * screen shows what's 30% down the list. That way both ends always line up.
 */
class UnevenRowsFastScrollHelper(
    private val recyclerView: RecyclerView
) : FastScroller.ViewHelper {
    private val layoutManager: LinearLayoutManager
        get() = recyclerView.layoutManager as LinearLayoutManager

    private val spanCount: Int
        get() = (layoutManager as? GridLayoutManager)?.spanCount ?: 1

    private val rowCount: Int
        get() = (layoutManager.itemCount + spanCount - 1) / spanCount

    private val top: Int
        get() = recyclerView.paddingTop

    private val height: Int
        get() = recyclerView.height - recyclerView.paddingTop - recyclerView.paddingBottom

    override fun addOnPreDrawListener(onPreDraw: Runnable) {
        recyclerView.addItemDecoration(object : RecyclerView.ItemDecoration() {
            override fun onDraw(canvas: Canvas, parent: RecyclerView, state: RecyclerView.State) {
                onPreDraw.run()
            }
        })
    }

    override fun addOnScrollChangedListener(onScrollChanged: Runnable) {
        recyclerView.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                onScrollChanged.run()
            }
        })
    }

    override fun addOnTouchEventListener(onTouchEvent: Predicate<MotionEvent>) {
        recyclerView.addOnItemTouchListener(object : RecyclerView.SimpleOnItemTouchListener() {
            override fun onInterceptTouchEvent(
                recyclerView: RecyclerView,
                event: MotionEvent
            ): Boolean = onTouchEvent.test(event)

            override fun onTouchEvent(recyclerView: RecyclerView, event: MotionEvent) {
                onTouchEvent.test(event)
            }
        })
    }

    override fun getScrollRange(): Int {
        val canScroll = height > 0
            && (recyclerView.canScrollVertically(-1) || recyclerView.canScrollVertically(1))
        // The library subtracts the height again.
        return if (canScroll) recyclerView.height + OFFSET_RANGE else 0
    }

    override fun getScrollOffset(): Int = (getProgress() * OFFSET_RANGE).roundToInt()

    private fun getProgress(): Float {
        if (!recyclerView.canScrollVertically(-1)) {
            return 0f
        }
        if (!recyclerView.canScrollVertically(1)) {
            return 1f
        }
        val layoutManager = layoutManager
        // How many rows the list is ahead of where it should be for a progress. Starts out positive
        // at the top of the screen, and the current progress is where it gets to zero.
        var lastProgress = 0f
        var lastAhead = 0f
        var lastRow = RecyclerView.NO_POSITION
        for (index in 0..<layoutManager.childCount) {
            val child = layoutManager.getChildAt(index)!!
            val row = layoutManager.getPosition(child) / spanCount
            val childTop = layoutManager.getDecoratedTop(child)
            val childHeight = layoutManager.getDecoratedBottom(child) - childTop
            if (row == lastRow || childHeight <= 0 || childTop + childHeight <= top) {
                continue
            }
            if (lastRow == RecyclerView.NO_POSITION) {
                lastAhead = row + (top - childTop).toFloat() / childHeight
            }
            lastRow = row
            val progress = ((childTop + childHeight - top).toFloat() / height).coerceAtMost(1f)
            val rowAtProgress = row + (top + progress * height - childTop) / childHeight
            val ahead = rowAtProgress - progress * rowCount
            if (ahead <= 0) {
                val fraction = if (lastAhead > ahead) lastAhead / (lastAhead - ahead) else 0f
                return (lastProgress + (progress - lastProgress) * fraction).coerceIn(0f, 1f)
            }
            lastProgress = progress
            lastAhead = ahead
        }
        return lastProgress
    }

    override fun scrollTo(offset: Int) {
        recyclerView.stopScroll()
        val layoutManager = layoutManager
        val rowCount = rowCount
        if (rowCount == 0) {
            return
        }
        val progress = (offset.toFloat() / OFFSET_RANGE).coerceIn(0f, 1f)
        if (progress == 1f) {
            // RecyclerView takes this as far as the end of the list.
            layoutManager.scrollToPositionWithOffset(layoutManager.itemCount - 1, 0)
            return
        }
        val row = progress * rowCount
        val position = row.toInt() * spanCount
        val rowTop = progress * height - (row - row.toInt()) * getRowHeight(position)
        // This is relative to the top padding.
        layoutManager.scrollToPositionWithOffset(position, rowTop.roundToInt())
    }

    /** An average for a row that isn't on the screen yet */
    private fun getRowHeight(position: Int): Float {
        val layoutManager = layoutManager
        layoutManager.findViewByPosition(position)?.let {
            return layoutManager.getDecoratedMeasuredHeight(it).toFloat()
        }
        val childCount = layoutManager.childCount
        if (childCount == 0) {
            return 0f
        }
        return (0..<childCount)
            .sumOf { layoutManager.getDecoratedMeasuredHeight(layoutManager.getChildAt(it)!!) }
            .toFloat() / childCount
    }

    override fun getPopupText(): CharSequence? {
        val popupTextProvider = recyclerView.adapter as? PopupTextProvider ?: return null
        val child = layoutManager.getChildAt(0) ?: return null
        return popupTextProvider.getPopupText(recyclerView, layoutManager.getPosition(child))
    }

    companion object {
        private const val OFFSET_RANGE = 1000000
    }
}
