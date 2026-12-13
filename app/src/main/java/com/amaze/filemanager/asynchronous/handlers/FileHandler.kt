/*
 * Copyright (C) 2014-2020 Arpit Khurana <arpitkh96@gmail.com>, Vishal Nehra <vishalmeham2@gmail.com>,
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

package com.amaze.filemanager.asynchronous.handlers

import android.os.Handler
import android.os.Looper
import android.os.Message
import androidx.recyclerview.widget.RecyclerView
import com.amaze.filemanager.filesystem.CustomFileObserver
import com.amaze.filemanager.ui.fragments.MainFragment
import java.lang.ref.WeakReference

class FileHandler(
    mainFragment: MainFragment,
    private val listView: RecyclerView,
    private val useThumbs: Boolean,
) : Handler(
        Looper.getMainLooper(),
    ) {
    private val mainFragment: WeakReference<MainFragment> = WeakReference(mainFragment)

    override fun handleMessage(msg: Message) {
        super.handleMessage(msg)
        val main = mainFragment.get() ?: return
        if (main.mainFragmentViewModel == null || main.activity == null) {
            return
        }

        when (msg.what) {
            CustomFileObserver.GOBACK -> {
                main.goBack()
            }
            CustomFileObserver.NEW_ITEM, CustomFileObserver.DELETED_ITEM -> {
                // reload from disk without the spinner or rows dropping in
                main.updateListQuietly(false)
            }
            else -> {
                super.handleMessage(msg)
            }
        }
    }
}
