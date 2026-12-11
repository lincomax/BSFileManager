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

package com.amaze.filemanager.ui.theme

import android.content.SharedPreferences
import android.util.TypedValue
import android.widget.TextView
import com.amaze.filemanager.ui.fragments.preferencefragments.PreferencesConstants.PREFERENCE_FILE_LIST_TEXT_SIZE

/** File list text size, set in Settings > Appearance. The info line is 3sp smaller than the name. */
object FileListTextSize {
    const val DEFAULT = 15

    /** Name sizes in sp, in the order of R.array.file_list_text_sizes */
    @JvmField
    val SIZES = intArrayOf(13, 14, 15, 16, 17, 19)

    @JvmStatic
    fun get(prefs: SharedPreferences): Int =
        prefs.getString(PREFERENCE_FILE_LIST_TEXT_SIZE, null)?.toIntOrNull() ?: DEFAULT

    @JvmStatic
    fun apply(
        nameSp: Int,
        name: TextView,
        vararg info: TextView,
    ) {
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, nameSp.toFloat())
        val infoSp = maxOf(10, nameSp - 3).toFloat()
        for (view in info) view.setTextSize(TypedValue.COMPLEX_UNIT_SP, infoSp)
    }
}
