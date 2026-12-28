package me.zhanghai.android.files.viewer.text

import android.content.ComponentName
import android.content.pm.PackageManager
import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.app.packageManager
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.valueCompat

/**
 * Switches the text editor between being offered to every app, and only for files opened from this
 * app. The names and default states match the activity aliases in AndroidManifest.xml.
 */
object TextEditorAliases {
    private const val FOR_ALL_APPS = "me.zhanghai.android.files.viewer.text.TextEditorForAllApps"
    private const val FOR_OWN_FILES = "me.zhanghai.android.files.viewer.text.TextEditorForOwnFiles"

    fun sync() {
        val hidden = Settings.TEXT_EDITOR_HIDDEN_FROM_OTHER_APPS.valueCompat
        setEnabled(FOR_OWN_FILES, hidden, false)
        setEnabled(FOR_ALL_APPS, !hidden, true)
    }

    private fun setEnabled(className: String, enabled: Boolean, enabledInManifest: Boolean) {
        val component = ComponentName(application, className)
        val state = when (enabled) {
            enabledInManifest -> PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            true -> PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            false -> PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }
        if (packageManager.getComponentEnabledSetting(component) != state) {
            packageManager.setComponentEnabledSetting(
                component, state, PackageManager.DONT_KILL_APP
            )
        }
    }
}
