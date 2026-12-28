/*
 * BS windows: the windows you swipe between, shown as chips in the top bar
 */

package me.zhanghai.android.files.filelist

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import java8.nio.file.Path
import kotlin.math.abs
import me.zhanghai.android.files.R
import me.zhanghai.android.files.util.getDimensionPixelSize

/** Fragment argument holding which window a screen belongs to */
const val ARG_WINDOW_INDEX = "bs_window_index"

class WindowInfo(@DrawableRes val iconRes: Int, @StringRes val labelRes: Int)

val WINDOWS = listOf(
    WindowInfo(R.drawable.sd_card_icon_white_24dp, R.string.window_local),
    WindowInfo(R.drawable.delete_icon_control_normal_24dp, R.string.window_recycle_bin),
    WindowInfo(R.drawable.network_icon_white_24dp, R.string.window_lan)
)

const val WINDOW_LOCAL = 0
const val WINDOW_RECYCLE_BIN = 1
const val WINDOW_LAN = 2

/** Implemented by the activity holding the windows */
interface WindowHost {
    fun selectWindow(index: Int)

    /** The window in front is showing this folder, for the side menu's highlight */
    fun onWindowPathChanged(path: Path)
}

private fun Context.dp(value: Float): Int =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)
        .toInt()

private fun Context.textColorPrimary(): Int {
    val attrs = obtainStyledAttributes(intArrayOf(android.R.attr.textColorPrimary))
    try {
        return attrs.getColorStateList(0)?.defaultColor ?: Color.WHITE
    } finally {
        attrs.recycle()
    }
}

/** Row of chips that shrinks the current window's label when there isn't room for every icon */
private class WindowStripLayout(context: Context) : LinearLayout(context) {
    lateinit var label: TextView

    /** Width of everything but the label's text */
    var fixedWidth = 0

    private val measurePaint = Paint()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED) {
            val fullSize = sp(LABEL_SIZE)
            measurePaint.set(label.paint)
            measurePaint.textSize = fullSize
            val textWidth = measurePaint.measureText(label.text.toString())
            // a little to spare, so rounding doesn't cut off the last letter
            val available = MeasureSpec.getSize(widthMeasureSpec) - fixedWidth - context.dp(1f)
            val size = if (textWidth <= available) {
                fullSize
            } else {
                (fullSize * available / textWidth).coerceAtLeast(sp(LABEL_MIN_SIZE))
            }
            // only on a real change, as this asks for another layout
            if (abs(size - label.textSize) > 0.5f) {
                label.setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
            }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private fun sp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics)

    companion object {
        const val LABEL_SIZE = 15f
        const val LABEL_MIN_SIZE = 11f
    }
}

/**
 * Chip strip for a window's top bar: the current window as a chip with icon and name, the others
 * as dimmed icons that switch to that window when tapped.
 */
fun createWindowStrip(context: Context, host: WindowHost, current: Int): View {
    val color = context.textColorPrimary()
    val tint = ColorStateList.valueOf(color)
    val strip = WindowStripLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    WINDOWS.forEachIndexed { index, window ->
        if (index == current) {
            val chip = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(context.dp(8f), context.dp(5f), context.dp(10f), context.dp(5f))
                background = GradientDrawable().apply {
                    cornerRadius = context.dp(24f).toFloat()
                    setColor(Color.argb(40, Color.red(color), Color.green(color), Color.blue(color)))
                }
            }
            chip.addView(ImageView(context).apply {
                setImageResource(window.iconRes)
                imageTintList = tint
            }, LinearLayout.LayoutParams(context.dp(20f), context.dp(20f)))
            val label = TextView(context).apply {
                setText(window.labelRes)
                setTextColor(color)
                // one line, so the label doesn't wrap while the top bar is re-laid out
                setSingleLine()
                ellipsize = TextUtils.TruncateAt.END
                setTextSize(TypedValue.COMPLEX_UNIT_SP, WindowStripLayout.LABEL_SIZE)
                setPadding(context.dp(5f), 0, 0, 0)
            }
            chip.addView(label)
            strip.label = label
            strip.fixedWidth = chip.paddingLeft + chip.paddingRight + context.dp(20f) +
                label.paddingLeft + 2 * context.dp(2f) + (WINDOWS.size - 1) * context.dp(30f)
            // the weight makes the chip give way, never the icons, if the smallest text won't fit
            strip.addView(chip, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            ).apply { marginStart = context.dp(2f); marginEnd = context.dp(2f) })
        } else {
            strip.addView(ImageView(context).apply {
                setImageResource(window.iconRes)
                imageTintList = tint
                alpha = 0.45f
                contentDescription = context.getString(window.labelRes)
                setPadding(context.dp(5f), context.dp(5f), context.dp(5f), context.dp(5f))
                setOnClickListener { host.selectWindow(index) }
            }, LinearLayout.LayoutParams(context.dp(30f), context.dp(30f)))
        }
    }
    return strip
}

/** Path bar for windows that aren't a file list, showing the window's name */
fun createWindowPathBar(context: Context, @StringRes labelRes: Int): TextView =
    TextView(context).apply {
        setText(labelRes)
        setTextSize(
            TypedValue.COMPLEX_UNIT_PX,
            context.resources.getDimension(R.dimen.file_list_path_bar_text_size)
        )
        setTextColor(context.textColorPrimary())
        alpha = 0.8f
        setPadding(context.dp(20f), 0, context.dp(20f), 0)
        gravity = Gravity.CENTER_VERTICAL
        setHeight(context.getDimensionPixelSize(R.dimen.file_list_path_bar_height))
    }
