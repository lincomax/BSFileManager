/*
 * Copyright (C) 2014-2023 Arpit Khurana <arpitkh96@gmail.com>, Vishal Nehra <vishalmeham2@gmail.com>,
 * Emmanuel Messulam<emmanuelbendavid@gmail.com>, Raymond Lai <airwave209gt at gmail.com> and Contributors.
 *
 * This file is part of Amaze File Manager.
 *
 * Amaze File Manager is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.amaze.filemanager.ui.views

import android.content.Context
import android.util.AttributeSet
import android.widget.RelativeLayout
import android.widget.TextView
import com.amaze.filemanager.R
import com.amaze.filemanager.utils.Utils
import java.util.Calendar
import kotlin.math.ceil

/**
 * Info line under a file name: size or item count on the left, permissions in a fixed column and
 * the date on the right.
 *
 * The permissions column sits a little left of the screen's center, the same on every row. If the widest date
 * wouldn't fit to the right of it (bigger text sizes), the whole column sits further left so it
 * still lines up from row to row.
 */
class FileInfoLineLayout
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
    ) : RelativeLayout(context, attrs) {
        private val gap = (6 * resources.displayMetrics.density).toInt()
        private val location = IntArray(2)

        override fun onLayout(
            changed: Boolean,
            l: Int,
            t: Int,
            r: Int,
            b: Int,
        ) {
            super.onLayout(changed, l, t, r, b)
            val perm = findViewById<TextView>(R.id.permis) ?: return
            val date = findViewById<TextView>(R.id.date) ?: return
            if (perm.visibility != VISIBLE || perm.width == 0) return

            getLocationInWindow(location)
            var center = (rootView.width * COLUMN_POSITION).toInt() - location[0]
            if (date.visibility != GONE) {
                val widestDate = ceil(date.paint.measureText(sampleDate(context))).toInt()
                center = minOf(center, width - widestDate - gap - perm.width / 2)
            }
            val left = center - perm.width / 2
            perm.layout(left, perm.top, left + perm.width, perm.bottom)
        }

        private companion object {
            /** Where the permissions column is centered, as a fraction of the screen width */
            const val COLUMN_POSITION = 0.42f

            private var sample: String? = null

            /** A date as wide as dates get (two-digit month and day, two-digit hour) */
            fun sampleDate(context: Context): String =
                sample ?: Calendar.getInstance().run {
                    set(2026, Calendar.DECEMBER, 28, 22, 28)
                    Utils.getDate(context, timeInMillis)
                }.also { sample = it }
        }
    }
