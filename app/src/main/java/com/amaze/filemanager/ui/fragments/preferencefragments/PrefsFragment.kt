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

package com.amaze.filemanager.ui.fragments.preferencefragments

import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.preference.Preference
import com.amaze.filemanager.BuildConfig
import com.amaze.filemanager.R
import com.amaze.filemanager.utils.Utils
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import java.io.IOException

class PrefsFragment : BasePrefsFragment() {
    override val title = R.string.setting

    private val log: Logger = LoggerFactory.getLogger(PrefsFragment::class.java)

    private val saveLegacyIcon =
        registerForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
            if (uri != null) saveLegacyIconTo(uri)
        }

    override fun onCreatePreferences(
        savedInstanceState: Bundle?,
        rootKey: String?,
    ) {
        setPreferencesFromResource(R.xml.preferences, rootKey)

        findPreference<Preference>("appearance")?.onPreferenceClickListener =
            Preference.OnPreferenceClickListener {
                activity.pushFragment(AppearancePrefsFragment())
                true
            }

        findPreference<Preference>("ui")?.onPreferenceClickListener =
            Preference.OnPreferenceClickListener {
                activity.pushFragment(UiPrefsFragment())
                true
            }

        findPreference<Preference>("behavior")?.onPreferenceClickListener =
            Preference.OnPreferenceClickListener {
                activity.pushFragment(BehaviorPrefsFragment())
                true
            }

        findPreference<Preference>("security")?.onPreferenceClickListener =
            Preference.OnPreferenceClickListener {
                activity.pushFragment(SecurityPrefsFragment())
                true
            }

        findPreference<Preference>("backup")?.onPreferenceClickListener =
            Preference.OnPreferenceClickListener {
                activity.pushFragment(BackupPrefsFragment())
                true
            }

        findPreference<Preference>("about")?.apply {
            title = "v" + BuildConfig.VERSION_NAME
            onPreferenceClickListener =
                Preference.OnPreferenceClickListener {
                    Utils.openURL(URL_REPO, requireActivity())
                    true
                }
        }

        findPreference<Preference>("extract_legacy_icon")?.onPreferenceClickListener =
            Preference.OnPreferenceClickListener {
                saveLegacyIcon.launch(LEGACY_ICON_FILE_NAME)
                true
            }
    }

    /** Copies the full folder icon, stored unmodified in the APK, to the file the user picked. */
    private fun saveLegacyIconTo(uri: Uri) {
        val context = requireContext()
        val saved =
            try {
                context.resources.openRawResource(R.raw.bs_legacy_icon).use { input ->
                    context.contentResolver.openOutputStream(uri)?.use { output ->
                        input.copyTo(output)
                        true
                    } ?: false
                }
            } catch (e: IOException) {
                log.warn("Failed to save legacy icon", e)
                false
            }
        Toast.makeText(
            context,
            if (saved) R.string.extract_legacy_icon_saved else R.string.extract_legacy_icon_failed,
            Toast.LENGTH_SHORT,
        ).show()
    }

    companion object {
        private const val URL_REPO = "https://github.com/lincomax/BSFileManager"
        private const val LEGACY_ICON_FILE_NAME = "BS_Files_Icon.png"
    }
}
