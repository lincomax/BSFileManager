/*
 * BS: settings screen to reorder and hide the items of a ⋮ menu
 */

package me.zhanghai.android.files.custommenu

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.fragment.app.add
import androidx.fragment.app.commit
import me.zhanghai.android.files.app.AppActivity

class CustomMenuActivity : AppActivity() {
    val customMenu: CustomMenu
        get() = CustomMenu.valueOf(intent.getStringExtra(EXTRA_MENU)!!)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setTitle(customMenu.titleRes)
        // Calls ensureSubDecor().
        findViewById<View>(android.R.id.content)
        if (savedInstanceState == null) {
            supportFragmentManager.commit { add<CustomMenuFragment>(android.R.id.content) }
        }
    }

    companion object {
        private const val EXTRA_MENU = "menu"

        fun createIntent(context: Context, menu: CustomMenu): Intent =
            Intent(context, CustomMenuActivity::class.java).putExtra(EXTRA_MENU, menu.name)
    }
}
