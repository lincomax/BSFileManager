/*
 * Copyright (c) 2018 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filelist

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.view.ContextThemeWrapper
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.appbar.MaterialToolbar
import androidx.activity.result.contract.ActivityResultContract
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.commit
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import me.zhanghai.android.files.R
import java8.nio.file.Path
import me.zhanghai.android.files.app.AppActivity
import me.zhanghai.android.files.file.MimeType
import me.zhanghai.android.files.util.createIntent
import me.zhanghai.android.files.util.extraPath
import me.zhanghai.android.files.util.getColorByAttr
import me.zhanghai.android.files.util.getDimensionPixelSize
import me.zhanghai.android.files.util.getResourceIdByAttr
import me.zhanghai.android.files.util.putArgs
import android.view.Gravity
import androidx.activity.OnBackPressedCallback
import androidx.core.view.GravityCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.MutableLiveData
import android.util.DisplayMetrics
import android.view.animation.DecelerateInterpolator
import androidx.recyclerview.widget.LinearSmoothScroller
import androidx.recyclerview.widget.PagerSnapHelper
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import me.zhanghai.android.files.navigation.NavigationFragment
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.ui.NavigationFrameLayout
import me.zhanghai.android.files.util.valueCompat

class FileListActivity : AppActivity(), WindowHost, NavigationFragment.Listener {
    private lateinit var fragment: FileListFragment

    // BS windows: set when the app is opened from the launcher
    private var windowPager: ViewPager2? = null
    private var windowsAdapter: WindowsAdapter? = null
    private var windowDrawer: DrawerLayout? = null
    private val windowPathLiveData = MutableLiveData<Path>()

    private val closeDrawerCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            windowDrawer?.closeDrawer(GravityCompat.START)
        }
    }

    // first back press at the top shows a toast, a second one within 2 seconds leaves the app
    private var lastExitBackPress = 0L
    private val exitCallback = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            val now = SystemClock.elapsedRealtime()
            if (now - lastExitBackPress < EXIT_BACK_PRESS_WINDOW_MILLIS) {
                lastExitBackPress = 0L
                // leave the way Android normally would
                isEnabled = false
                onBackPressedDispatcher.onBackPressed()
                isEnabled = true
            } else {
                lastExitBackPress = now
                Toast.makeText(
                    this@FileListActivity, R.string.window_back_again_to_exit, Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Calls ensureSubDecor().
        findViewById<View>(android.R.id.content)
        if (intent.action == Intent.ACTION_MAIN) {
            setUpWindows(savedInstanceState)
            return
        }
        if (savedInstanceState == null) {
            fragment = FileListFragment().putArgs(FileListFragment.Args(intent))
            supportFragmentManager.commit { add(android.R.id.content, fragment) }
        } else {
            fragment = supportFragmentManager.findFragmentById(android.R.id.content)
                as FileListFragment
        }
    }

    /**
     * One fixed top bar (side menu button, window chips, the front window's menu) above the
     * windows, which swipe underneath it with their own path bar and list. One side menu
     * covers the whole screen and acts on the window in front.
     */
    private fun setUpWindows(savedInstanceState: Bundle?) {
        // added before any window's own back handling, so it only runs when nothing else does
        onBackPressedDispatcher.addCallback(this, exitCallback)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // same colours and theme as the file list's own app bar
        val barContext = ContextThemeWrapper(
            this, getResourceIdByAttr(androidx.appcompat.R.attr.actionBarTheme)
        )
        val appBar = AppBarLayout(barContext)
        appBar.setBackgroundColor(getColorByAttr(R.attr.colorAppBarSurface))
        val toolbar = MaterialToolbar(barContext)
        // window chips start right after the side menu button
        toolbar.contentInsetStartWithNavigation = 0
        toolbar.setContentInsetsRelative(0, 0)
        toolbar.popupTheme = getResourceIdByAttr(androidx.appcompat.R.attr.actionBarPopupTheme)
        val strip = FrameLayout(barContext)
        toolbar.addView(
            strip,
            androidx.appcompat.widget.Toolbar.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        val toolbarHeight = getDimensionPixelSize(R.dimen.file_list_toolbar_height)
        // keeps the buttons centred, as they can be lower than the bar
        toolbar.minimumHeight = toolbarHeight
        appBar.addView(
            toolbar,
            AppBarLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, toolbarHeight)
        )
        ViewCompat.setOnApplyWindowInsetsListener(appBar) { view, insets ->
            view.updatePadding(top = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top)
            insets
        }
        root.addView(appBar)

        val adapter = WindowsAdapter(this, intent)
        savedInstanceState?.getIntArray(STATE_WINDOW_ORDER)?.let {
            adapter.order.clear()
            adapter.order.addAll(it.toList())
        }
        val pager = ViewPager2(this).apply {
            id = R.id.windowPager
            offscreenPageLimit = WINDOWS.size
            this.adapter = adapter
            // no move or slide animation when the order is rotated
            (getChildAt(0) as? RecyclerView)?.let {
                it.itemAnimator = null
                // finish a swipe at the speed the finger let go, instead of a fixed glide
                it.onFlingListener = null
                ReleaseSpeedSnapHelper(it).attachToRecyclerView(it)
            }
        }
        if (savedInstanceState == null) {
            pager.setCurrentItem(adapter.order.indexOf(WINDOW_LOCAL), false)
        }
        // the top bar already covers the status bar, so the windows don't pad for it again
        val pagerContainer = FrameLayout(this)
        pagerContainer.addView(pager)
        ViewCompat.setOnApplyWindowInsetsListener(pagerContainer) { _, insets ->
            val top = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
            ViewCompat.dispatchApplyWindowInsets(pager, insets.inset(0, top, 0, 0))
            WindowInsetsCompat.CONSUMED
        }
        root.addView(
            pagerContainer,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        )

        // one side menu over the whole screen
        val drawer = DrawerLayout(this)
        drawer.addView(
            root,
            DrawerLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        val navigation = NavigationFrameLayout(this).apply {
            id = R.id.windowNavigation
            setBackgroundColor(getColorByAttr(com.google.android.material.R.attr.colorSurface))
            fitsSystemWindows = true
        }
        drawer.addView(
            navigation,
            DrawerLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.START
            )
        )
        drawer.addDrawerListener(object : DrawerLayout.SimpleDrawerListener() {
            override fun onDrawerOpened(drawerView: View) {
                // re-added so it comes before the windows' own back handlers
                closeDrawerCallback.remove()
                onBackPressedDispatcher.addCallback(this@FileListActivity, closeDrawerCallback)
                closeDrawerCallback.isEnabled = true
            }

            override fun onDrawerClosed(drawerView: View) {
                closeDrawerCallback.isEnabled = false
            }
        })
        setContentView(drawer)
        windowDrawer = drawer
        val navigationFragment =
            supportFragmentManager.findFragmentById(R.id.windowNavigation) as? NavigationFragment
                ?: NavigationFragment().also {
                    supportFragmentManager.commit { add(R.id.windowNavigation, it) }
                }
        navigationFragment.listener = this

        setSupportActionBar(toolbar)
        supportActionBar?.apply {
            setDisplayShowTitleEnabled(false)
            setDisplayHomeAsUpEnabled(true)
            setHomeAsUpIndicator(R.drawable.menu_icon_control_normal_24dp)
        }
        fun showStrip(window: Int) {
            strip.removeAllViews()
            strip.addView(createWindowStrip(strip.context, this@FileListActivity, window))
        }
        showStrip(adapter.order[pager.currentItem])
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                showStrip(adapter.order[position])
                invalidateOptionsMenu()
            }

            override fun onPageScrollStateChanged(state: Int) {
                if (state == ViewPager2.SCROLL_STATE_IDLE) {
                    recenterWindows()
                }
            }
        })
        windowPager = pager
        windowsAdapter = adapter
    }

    /**
     * Keeps the window in front in the middle of the strip, with its neighbours on either side,
     * so swiping past the last window carries on to the first, and back. Only the window that has
     * to go from one end to the other is moved; the one in front isn't redrawn or shifted.
     */
    private fun recenterWindows() {
        val pager = windowPager ?: return
        val adapter = windowsAdapter ?: return
        val middle = adapter.order.size / 2
        val last = adapter.order.size - 1
        var shift = pager.currentItem - middle
        if (shift == 0) {
            return
        }
        while (shift > 0) {
            adapter.order.add(adapter.order.removeAt(0))
            adapter.notifyItemMoved(0, last)
            shift--
        }
        while (shift < 0) {
            adapter.order.add(0, adapter.order.removeAt(last))
            adapter.notifyItemMoved(last, 0)
            shift++
        }
        // the pager normally follows the move by itself; this only steps in if it didn't
        pager.post {
            if (pager.currentItem != middle) {
                pager.setCurrentItem(middle, false)
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        windowsAdapter?.let { outState.putIntArray(STATE_WINDOW_ORDER, it.order.toIntArray()) }
    }

    override fun onSupportNavigateUp(): Boolean {
        val drawer = windowDrawer ?: return super.onSupportNavigateUp()
        drawer.openDrawer(GravityCompat.START)
        return true
    }

    private fun windowFragment(window: Int): Fragment? =
        // FragmentStateAdapter tags each page "f" + its id, which is the window
        supportFragmentManager.findFragmentByTag("f$window")

    /** The file list in front: Local, or a server opened in LAN */
    private fun frontFileList(): FileListFragment? {
        val pager = windowPager ?: return null
        val adapter = windowsAdapter ?: return null
        return when (val front = windowFragment(adapter.order[pager.currentItem])) {
            is FileListFragment -> front
            is LanWindowFragment ->
                front.childFragmentManager.findFragmentById(R.id.lanServerContainer)
                    as? FileListFragment
            else -> null
        }
    }

    /** Where the side menu should open things: the front file list, otherwise Local */
    private fun targetFileList(): FileListFragment? =
        frontFileList() ?: run {
            selectWindow(WINDOW_LOCAL)
            windowFragment(WINDOW_LOCAL) as? FileListFragment
        }

    override val currentPath: Path
        get() = (frontFileList() ?: windowFragment(WINDOW_LOCAL) as? FileListFragment)
            ?.currentPath ?: Settings.FILE_LIST_DEFAULT_DIRECTORY.valueCompat

    override fun navigateTo(path: Path) {
        targetFileList()?.navigateTo(path)
    }

    override fun navigateToRoot(path: Path) {
        targetFileList()?.navigateToRoot(path)
    }

    override fun navigateToDefaultRoot() {
        targetFileList()?.navigateToDefaultRoot()
    }

    override fun observeCurrentPath(owner: LifecycleOwner, observer: (Path) -> Unit) {
        windowPathLiveData.observe(owner, observer)
    }

    override fun closeNavigationDrawer() {
        windowDrawer?.closeDrawer(GravityCompat.START)
    }

    override fun onWindowPathChanged(path: Path) {
        windowPathLiveData.value = path
    }

    override fun selectWindow(index: Int) {
        val position = windowsAdapter?.order?.indexOf(index) ?: return
        if (position >= 0) {
            windowPager?.setCurrentItem(position, true)
        }
    }

    override fun onKeyShortcut(keyCode: Int, event: KeyEvent): Boolean {
        val pager = windowPager
        val current = if (pager != null) {
            // FragmentStateAdapter tags each page "f" + its id
            frontFileList()
        } else {
            fragment
        }
        if (current != null && current.onKeyShortcut(keyCode, event)) {
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    companion object {
        fun createViewIntent(path: Path): Intent =
            FileListActivity::class.createIntent()
                .setAction(Intent.ACTION_VIEW)
                .apply { extraPath = path }
    }

    class OpenFileContract : ActivityResultContract<List<MimeType>, Path?>() {
        override fun createIntent(context: Context, input: List<MimeType>): Intent =
            FileListActivity::class.createIntent()
                .setAction(Intent.ACTION_OPEN_DOCUMENT)
                .setType(MimeType.ANY.value)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .putExtra(Intent.EXTRA_MIME_TYPES, input.map { it.value }.toTypedArray())

        override fun parseResult(resultCode: Int, intent: Intent?): Path? =
            if (resultCode == RESULT_OK) intent?.extraPath else null
    }

    class CreateFileContract : ActivityResultContract<Triple<MimeType, String?, Path?>, Path?>() {
        override fun createIntent(
            context: Context,
            input: Triple<MimeType, String?, Path?>
        ): Intent =
            FileListActivity::class.createIntent()
                .setAction(Intent.ACTION_CREATE_DOCUMENT)
                .setType(input.first.value)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .apply {
                    input.second?.let { putExtra(Intent.EXTRA_TITLE, it) }
                    input.third?.let { extraPath = it }
                }

        override fun parseResult(resultCode: Int, intent: Intent?): Path? =
            if (resultCode == RESULT_OK) intent?.extraPath else null
    }

    class OpenDirectoryContract : ActivityResultContract<Path?, Path?>() {
        override fun createIntent(context: Context, input: Path?): Intent =
            FileListActivity::class.createIntent()
                .setAction(Intent.ACTION_OPEN_DOCUMENT_TREE)
                .apply { input?.let { extraPath = it } }

        override fun parseResult(resultCode: Int, intent: Intent?): Path? =
            if (resultCode == RESULT_OK) intent?.extraPath else null
    }
}

private const val STATE_WINDOW_ORDER = "bs_window_order"
private const val EXIT_BACK_PRESS_WINDOW_MILLIS = 2000L

/**
 * Local, Recycle Bin and LAN, side by side. Pages are identified by window, so the order can be
 * rotated to wrap around without recreating the windows.
 */
private class WindowsAdapter(activity: FragmentActivity, private val launchIntent: Intent) :
    FragmentStateAdapter(activity) {
    val order = mutableListOf(WINDOW_LAN, WINDOW_LOCAL, WINDOW_RECYCLE_BIN)

    override fun getItemCount(): Int = order.size

    override fun getItemId(position: Int): Long = order[position].toLong()

    override fun containsItem(itemId: Long): Boolean = order.contains(itemId.toInt())

    override fun createFragment(position: Int): Fragment =
        when (order[position]) {
            WINDOW_LOCAL -> FileListFragment().putArgs(FileListFragment.Args(launchIntent)).also {
                it.requireArguments().putInt(ARG_WINDOW_INDEX, WINDOW_LOCAL)
            }
            WINDOW_RECYCLE_BIN -> RecycleBinWindowFragment()
            else -> LanWindowFragment()
        }
}

/**
 * Page snapping for the windows that carries on at the speed the finger was moving when it let go,
 * so a quick flick settles quickly. A slow release still takes a little longer.
 */
private class ReleaseSpeedSnapHelper(private val recycler: RecyclerView) : PagerSnapHelper() {
    private var releaseVelocity = 0

    override fun onFling(velocityX: Int, velocityY: Int): Boolean {
        releaseVelocity = abs(velocityX)
        return super.onFling(velocityX, velocityY)
    }

    override fun createScroller(
        layoutManager: RecyclerView.LayoutManager
    ): RecyclerView.SmoothScroller? {
        if (layoutManager !is RecyclerView.SmoothScroller.ScrollVectorProvider) {
            return null
        }
        return object : LinearSmoothScroller(recycler.context) {
            override fun onTargetFound(
                targetView: View, state: RecyclerView.State, action: Action
            ) {
                val distances = calculateDistanceToFinalSnap(layoutManager, targetView) ?: return
                val distance = max(abs(distances[0]), abs(distances[1]))
                // keeps going at the finger's speed and eases only slightly at the end:
                // this curve starts at 1.5x its average speed, so 1.5x the time starts at the
                // release speed
                val velocity = max(releaseVelocity, MIN_RELEASE_VELOCITY)
                val time = min(
                    max(distance * 1500 / velocity, MIN_SETTLE_MILLIS), MAX_SETTLE_MILLIS
                )
                if (time > 0) {
                    action.update(distances[0], distances[1], time, SETTLE_INTERPOLATOR)
                }
            }

            override fun calculateSpeedPerPixel(displayMetrics: DisplayMetrics): Float =
                25f / displayMetrics.densityDpi
        }
    }

    private companion object {
        const val MIN_RELEASE_VELOCITY = 1500
        const val MIN_SETTLE_MILLIS = 60
        const val MAX_SETTLE_MILLIS = 250
        val SETTLE_INTERPOLATOR = DecelerateInterpolator(0.75f)
    }
}
