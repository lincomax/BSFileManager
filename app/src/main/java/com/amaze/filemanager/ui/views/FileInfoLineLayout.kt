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
import com.amaze.filemanager.R

/**
 * Info line under a file name: size or item count on the left, permissions in the middle and the
 * date on the right. When a long date would run into the permissions, they move left just enough.
 */
class FileInfoLineLayout
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
    ) : RelativeLayout(context, attrs) {
        private val gap = (8 * resources.displayMetrics.density).toInt()

        override fun onLayout(
            changed: Boolean,
            l: Int,
            t: Int,
            r: Int,
            b: Int,
        ) {
            super.onLayout(changed, l, t, r, b)
            val perm = findViewById<android.view.View>(R.id.permis) ?: return
            val date = findViewById<android.view.View>(R.id.date) ?: return
            if (perm.visibility != VISIBLE || perm.width == 0) return
            if (date.visibility != VISIBLE || date.width == 0) return
            val overlap = perm.right + gap - date.left
            if (overlap > 0) {
                perm.layout(perm.left - overlap, perm.top, perm.right - overlap, perm.bottom)
            }
        }
    }
