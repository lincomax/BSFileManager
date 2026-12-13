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

import android.content.Context
import android.graphics.Color
import androidx.preference.PreferenceManager
import com.amaze.filemanager.ui.fragments.preferencefragments.PreferencesConstants

/** Fixed colors of the BS Black theme. */
object BsBlackTheme {
    const val TOOLBAR = 0xFF333333.toInt()
    const val BACKGROUND = Color.BLACK
    const val DRAWER = 0xFF2D2D2D.toInt()
    const val DRAWER_SECTION_TITLE = 0xFF333333.toInt()
    const val DRAWER_DIVIDER = 0xFF3E3E3E.toInt()
    const val DRAWER_CHEVRON = 0xFF989898.toInt()
    const val TEXT_SECONDARY = 0xFFCCCCCC.toInt()
    const val ACCENT = 0xFF0582F4.toInt()

    /** Whether the user's theme preference is BS Black. */
    @JvmStatic
    fun isActive(context: Context): Boolean {
        val themeId =
            PreferenceManager.getDefaultSharedPreferences(context)
                .getString(PreferencesConstants.FRAGMENT_THEME, AppThemePreference.DEFAULT_ID)
        return themeId == AppThemePreference.BS_BLACK_INDEX.toString()
    }
}
