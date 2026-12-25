/*
 * BS: settings that hold passwords live in their own file, which backup_rules.xml and
 * data_extraction_rules.xml keep out of backups
 */

package me.zhanghai.android.files.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.preference.PreferenceDataStore
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.app.defaultSharedPreferences

/** The file name is also in the two backup rules, so change all three together */
const val SECRET_PREFERENCES_NAME = "secrets"

val secretSharedPreferences: SharedPreferences by lazy {
    application.getSharedPreferences(SECRET_PREFERENCES_NAME, Context.MODE_PRIVATE)
        .also { moveSecretsFromDefault(it) }
}

/** Moves passwords saved by earlier builds, or restored from an older backup */
private fun moveSecretsFromDefault(secrets: SharedPreferences) {
    val keys = listOf(R.string.pref_key_storages, R.string.pref_key_ftp_server_password)
        .map { application.getString(it) }
        .filter { defaultSharedPreferences.contains(it) }
    if (keys.isEmpty()) {
        return
    }
    val editor = secrets.edit()
    for (key in keys) {
        if (!secrets.contains(key)) {
            editor.putString(key, defaultSharedPreferences.getString(key, null))
        }
    }
    // only forget the old copy once the new one is safely on disk
    if (editor.commit()) {
        defaultSharedPreferences.edit { keys.forEach { remove(it) } }
    }
}

/** Lets a preference on a settings screen save to [secretSharedPreferences] */
object SecretPreferenceDataStore : PreferenceDataStore() {
    override fun getString(key: String, defValue: String?): String? =
        secretSharedPreferences.getString(key, defValue)

    override fun putString(key: String, value: String?) {
        secretSharedPreferences.edit { putString(key, value) }
    }
}
