/*
 * BS windows: the Network window, and what it shares with the Recycle Bin window
 */

package me.zhanghai.android.files.filelist

import android.content.Context
import android.content.res.ColorStateList
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.fragment.app.commit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.google.android.material.floatingactionbutton.FloatingActionButton
import me.zhanghai.android.files.R
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.settings.SettingsActivity
import me.zhanghai.android.files.storage.AddStorageDialogActivity
import me.zhanghai.android.files.storage.FtpServer
import me.zhanghai.android.files.storage.SftpServer
import me.zhanghai.android.files.storage.SmbServer
import me.zhanghai.android.files.storage.Storage
import me.zhanghai.android.files.storage.WebDavServer
import me.zhanghai.android.files.util.createIntent
import me.zhanghai.android.files.util.putArgs
import me.zhanghai.android.files.util.startActivitySafe

private fun View.dp(value: Float): Int =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)
        .toInt()

private const val MENU_ADD_STORAGE = 1
private const val MENU_SETTINGS = 2

/** ⋮ menu for windows that aren't a file list */
internal fun Menu.addWindowItems(withAddStorage: Boolean) {
    if (withAddStorage) {
        add(Menu.NONE, MENU_ADD_STORAGE, Menu.NONE, R.string.storage_add_storage_title)
            .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
    }
    add(Menu.NONE, MENU_SETTINGS, Menu.NONE, R.string.settings_title)
        .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
}

/** The toolbar's own themed context, so the search box looks like the one on Local */
internal fun Fragment.menuContext(): Context =
    (requireActivity() as? AppCompatActivity)?.supportActionBar?.themedContext ?: requireContext()

internal fun Fragment.onWindowItemSelected(item: MenuItem): Boolean =
    when (item.itemId) {
        MENU_ADD_STORAGE -> {
            startActivitySafe(AddStorageDialogActivity::class.createIntent())
            true
        }
        MENU_SETTINGS -> {
            startActivitySafe(SettingsActivity::class.createIntent())
            true
        }
        else -> false
    }

/**
 * Lists the saved SMB, FTP, SFTP and WebDAV servers. Opening one browses it inside this window;
 * back from the server's top folder returns to the list.
 */
class LanWindowFragment : Fragment() {
    private lateinit var listLayout: LinearLayout
    private lateinit var serverList: LinearLayout
    private lateinit var addButton: FloatingActionButton
    private lateinit var serverContainer: FrameLayout
    private var storages: List<Storage> = emptyList()
    private val options = WindowListOptions(
        listOf(R.string.file_list_action_sort_by_name, R.string.file_list_action_sort_by_type), 0,
        true
    ) { showServers() }

    private inner class WindowBackOwner : LifecycleOwner {
        val registry = LifecycleRegistry(this).apply { currentState = Lifecycle.State.CREATED }
        override val lifecycle: Lifecycle
            get() = registry
    }

    private var windowBackOwner: WindowBackOwner? = null

    private val closeServerCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            closeServer()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        val context = requireContext()
        val root = FrameLayout(context)

        listLayout = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        listLayout.addView(createWindowPathBar(context, R.string.window_lan))
        serverList = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        listLayout.addView(
            ScrollView(context).apply { addView(serverList) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        )
        root.addView(listLayout)

        addButton = FloatingActionButton(context).apply {
            setImageResource(R.drawable.add_icon_white_24dp)
            setOnClickListener {
                startActivitySafe(AddStorageDialogActivity::class.createIntent())
            }
        }
        root.addView(
            addButton,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.END
            ).apply { setMargins(0, 0, root.dp(24f), root.dp(48f)) }
        )

        serverContainer = FrameLayout(context).apply { id = R.id.lanServerContainer }
        root.addView(serverContainer)
        return root
    }

    @Deprecated("Deprecated in Java")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setHasOptionsMenu(true)
    }

    @Deprecated("Deprecated in Java")
    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        // a server open in this window brings its own file list menu
        if (childFragmentManager.findFragmentById(R.id.lanServerContainer) == null) {
            options.addTo(menu, menuContext())
            menu.addWindowItems(withAddStorage = true)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        options.onItemSelected(item) || onWindowItemSelected(item) ||
            super.onOptionsItemSelected(item)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        windowBackOwner = WindowBackOwner()
        requireActivity().onBackPressedDispatcher.addCallback(
            windowBackOwner!!, closeServerCallback
        )
        Settings.STORAGES.observe(viewLifecycleOwner) {
            storages = it
            showServers()
        }
        updateServerShown()
    }

    override fun onResume() {
        super.onResume()
        windowBackOwner?.registry?.currentState = Lifecycle.State.RESUMED
    }

    override fun onPause() {
        super.onPause()
        windowBackOwner?.registry?.currentState = Lifecycle.State.CREATED
    }

    override fun onDestroyView() {
        windowBackOwner?.registry?.currentState = Lifecycle.State.DESTROYED
        windowBackOwner = null
        super.onDestroyView()
    }

    private fun isServer(storage: Storage): Boolean =
        storage is SmbServer || storage is FtpServer || storage is SftpServer ||
            storage is WebDavServer

    /** Saved servers narrowed by the search box and put in the chosen order */
    private fun visibleServers(): List<Storage> {
        val context = requireContext()
        val query = options.query.trim()
        val servers = storages.filter { isServer(it) }.filter {
            query.isEmpty() || it.getName(context).contains(query, ignoreCase = true) ||
                it.description.contains(query, ignoreCase = true)
        }
        val byName = compareBy<Storage, String>(String.CASE_INSENSITIVE_ORDER) {
            it.getName(context)
        }
        val comparator = if (options.sortIndex == 1) {
            compareBy<Storage> { serverTypeOrder(it) }.then(byName)
        } else {
            byName
        }
        return servers.sortedWith(if (options.ascending) comparator else comparator.reversed())
    }

    private fun serverTypeOrder(storage: Storage): Int =
        when (storage) {
            is SmbServer -> 0
            is FtpServer -> 1
            is SftpServer -> 2
            else -> 3
        }

    private fun showServers() {
        if (view == null) {
            return
        }
        val context = requireContext()
        serverList.removeAllViews()
        val servers = visibleServers()
        if (servers.isEmpty()) {
            val anySaved = storages.any { isServer(it) }
            serverList.addView(TextView(context).apply {
                setText(if (anySaved) R.string.window_lan_no_match else R.string.window_lan_empty)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                setPadding(dp(24f), dp(24f), dp(24f), dp(24f))
            })
            return
        }
        val attrs = context.obtainStyledAttributes(
            intArrayOf(android.R.attr.textColorPrimary, android.R.attr.selectableItemBackground)
        )
        val textColor = attrs.getColorStateList(0)
        val rowBackground = attrs.getResourceId(1, 0)
        attrs.recycle()
        for (server in servers) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(20f), dp(14f), dp(20f), dp(14f))
                setBackgroundResource(rowBackground)
                setOnClickListener { openServer(server) }
                setOnLongClickListener {
                    startActivitySafe(server.createEditIntent())
                    true
                }
            }
            row.addView(ImageView(context).apply {
                setImageResource(server.iconRes)
                imageTintList = textColor ?: ColorStateList.valueOf(0xFFFFFFFF.toInt())
            }, LinearLayout.LayoutParams(row.dp(32f), row.dp(32f)))
            val texts = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(row.dp(20f), 0, 0, 0)
            }
            texts.addView(TextView(context).apply {
                text = server.getName(context)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                textColor?.let { setTextColor(it) }
            })
            texts.addView(TextView(context).apply {
                text = server.description
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                alpha = 0.7f
            })
            row.addView(texts)
            serverList.addView(row)
        }
    }

    private fun openServer(server: Storage) {
        val path = server.path ?: return
        val fragment = FileListFragment()
            .putArgs(FileListFragment.Args(FileListActivity.createViewIntent(path)))
        fragment.requireArguments().putInt(ARG_WINDOW_INDEX, WINDOW_LAN)
        childFragmentManager.commit { replace(R.id.lanServerContainer, fragment) }
        childFragmentManager.executePendingTransactions()
        updateServerShown()
    }

    private fun closeServer() {
        val fragment = childFragmentManager.findFragmentById(R.id.lanServerContainer) ?: return
        childFragmentManager.commit { remove(fragment) }
        childFragmentManager.executePendingTransactions()
        updateServerShown()
    }

    private fun updateServerShown() {
        val shown = childFragmentManager.findFragmentById(R.id.lanServerContainer) != null
        listLayout.visibility = if (shown) View.GONE else View.VISIBLE
        addButton.visibility = if (shown) View.GONE else View.VISIBLE
        closeServerCallback.isEnabled = shown
        activity?.invalidateOptionsMenu()
    }
}
