/*
 * BS: the Recycle Bin window. Tap an item for its details, long-press to select several.
 */

package me.zhanghai.android.files.filelist

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnAttach
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.text.DateFormat
import java.util.Date
import java8.nio.file.Path
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.zhanghai.android.files.R
import me.zhanghai.android.files.databinding.RecycleBinFragmentBinding
import me.zhanghai.android.files.file.asFileSize
import me.zhanghai.android.files.recyclebin.RecycleBin
import me.zhanghai.android.files.recyclebin.RecycledFile
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.ui.ScrollingViewOnApplyWindowInsetsListener
import me.zhanghai.android.files.util.getQuantityString
import me.zhanghai.android.files.util.showToast

private const val MENU_EMPTY = 3

private const val SORT_NAME = 0
private const val SORT_DELETED = 1
private const val SORT_SIZE = 2

class RecycleBinWindowFragment : Fragment(), RecycleBinAdapter.Listener {
    private lateinit var binding: RecycleBinFragmentBinding
    private lateinit var titleText: TextView

    private val adapter = RecycleBinAdapter(this)

    private val options = WindowListOptions(
        listOf(
            R.string.file_list_action_sort_by_name, R.string.recycle_bin_sort_by_deleted,
            R.string.file_list_action_sort_by_size
        ), SORT_DELETED, false
    ) { showFiles() }

    private var files = listOf<RecycledFile>()
    private var isLoaded = false
    private val sizes = mutableMapOf<Path, Long>()
    private val selectedPaths = mutableSetOf<Path>()

    private var loadJob: Job? = null
    private var dialog: Dialog? = null

    private val clearSelectionCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            clearSelection()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setHasOptionsMenu(true)
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        binding = RecycleBinFragmentBinding.inflate(inflater, container, false)
        titleText = createWindowPathBar(inflater.context, R.string.window_recycle_bin)
        binding.root.addView(
            titleText, 0,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.recyclerView.layoutManager = LinearLayoutManager(requireContext())
        // rows just appear, vanish and move up
        binding.recyclerView.itemAnimator = null
        binding.recyclerView.adapter = adapter
        binding.recyclerView.addRowSeparators(viewLifecycleOwner)
        binding.recyclerView.setOnApplyWindowInsetsListener(
            ScrollingViewOnApplyWindowInsetsListener(binding.recyclerView)
        )
        ViewCompat.setOnApplyWindowInsetsListener(binding.selectToolbar) { toolbar, insets ->
            toolbar.updatePadding(
                bottom = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom
            )
            insets
        }
        view.doOnAttach { ViewCompat.requestApplyInsets(it) }
        binding.selectToolbar.inflateMenu(R.menu.recycle_bin_select)
        binding.selectToolbar.setNavigationOnClickListener { clearSelection() }
        binding.selectToolbar.setOnMenuItemClickListener {
            when (it.itemId) {
                R.id.action_recycle_bin_restore -> restore(selectedFiles)
                R.id.action_recycle_bin_delete -> confirmDelete(selectedFiles)
                R.id.action_recycle_bin_select_all -> {
                    visibleFiles().forEach { file -> selectedPaths.add(file.path) }
                    showFiles()
                }
            }
            true
        }
        RecycleBin.changes.observe(viewLifecycleOwner) { load() }
        Settings.FILE_LIST_LARGE_ICONS.observe(viewLifecycleOwner) {
            adapter.notifyDataSetChanged()
        }
        Settings.BS_ICONS.observe(viewLifecycleOwner) { adapter.notifyDataSetChanged() }
        Settings.FILE_NAME_WRAP.observe(viewLifecycleOwner) { adapter.notifyDataSetChanged() }
    }

    override fun onResume() {
        super.onResume()

        // another app may have changed something, and auto-delete may be due
        load()
        // added here so it comes before the "press back again to exit" one
        requireActivity().onBackPressedDispatcher.addCallback(clearSelectionCallback)
    }

    override fun onPause() {
        super.onPause()

        clearSelectionCallback.remove()
    }

    override fun onDestroyView() {
        super.onDestroyView()

        dialog?.dismiss()
        dialog = null
        binding.recyclerView.adapter = null
    }

    @Deprecated("Deprecated in Java")
    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        options.addTo(menu, menuContext())
        menu.add(Menu.NONE, MENU_EMPTY, Menu.NONE, R.string.recycle_bin_empty)
            .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
        menu.addWindowItems(withAddStorage = false)
    }

    @Deprecated("Deprecated in Java")
    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        if (item.itemId == MENU_EMPTY) {
            if (files.isEmpty()) {
                showToast(R.string.recycle_bin_empty_message)
            } else {
                // everything, not only what a search is showing
                confirmDelete(files)
            }
            true
        } else {
            options.onItemSelected(item) || onWindowItemSelected(item) ||
                super.onOptionsItemSelected(item)
        }

    private fun load() {
        loadJob?.cancel()
        loadJob = viewLifecycleOwner.lifecycleScope.launch {
            val allFiles = withContext(Dispatchers.IO) { RecycleBin.list() }
            val (expiredFiles, keptFiles) = allFiles.partition { RecycleBin.isExpired(it) }
            files = keptFiles
            isLoaded = true
            val paths = files.mapTo(mutableSetOf()) { it.path }
            sizes.keys.retainAll(paths)
            selectedPaths.retainAll(paths)
            showFiles()
            // only while the app is on screen, as Android won't start the job otherwise
            val isStarted =
                this@RecycleBinWindowFragment.lifecycle.currentState.isAtLeast(
                    Lifecycle.State.STARTED
                )
            if (expiredFiles.isNotEmpty() && isStarted) {
                RecycleBin.startDelete(expiredFiles, requireContext())
                return@launch
            }
            // files are quick, but a folder has to be added up
            val newFiles = files.filter { it.path !in sizes }
            if (newFiles.isNotEmpty()) {
                val newSizes = withContext(Dispatchers.IO) {
                    newFiles.map { it.path to RecycleBin.getSize(it.path) { ensureActive() } }
                }
                sizes.putAll(newSizes)
                showFiles()
            }
        }
    }

    private fun visibleFiles(): List<RecycledFile> {
        val query = options.query.trim()
        val comparator: Comparator<RecycledFile> = when (options.sortIndex) {
            SORT_NAME -> compareBy { it.file.nameCollationKey }
            SORT_SIZE -> compareBy { sizes[it.path] ?: 0L }
            else -> compareBy { it.deletedMillis }
        }
        return files
            .filter {
                query.isEmpty() || it.original.fileName.toString().contains(query, true) ||
                    getFolder(it).contains(query, true)
            }
            // things deleted together stay in name order either way round
            .sortedBy { it.file.nameCollationKey }
            .sortedWith(if (options.ascending) comparator else comparator.reversed())
    }

    private fun showFiles() {
        if (view == null) {
            return
        }
        val rows = visibleFiles().map {
            RecycleBinRow(it, sizes[it.path], getFolder(it), it.path in selectedPaths)
        }
        adapter.replace(rows, false)
        binding.emptyText.isVisible = isLoaded && rows.isEmpty()
        binding.emptyText.setText(
            if (files.isEmpty()) {
                R.string.recycle_bin_empty_message
            } else {
                R.string.recycle_bin_no_match
            }
        )
        titleText.text = if (files.isEmpty()) {
            getString(R.string.window_recycle_bin)
        } else {
            getQuantityString(
                R.plurals.recycle_bin_title_format, files.size, files.size, getTotalSize(files)
            )
        }
        val isSelecting = selectedPaths.isNotEmpty()
        binding.selectToolbar.isVisible = isSelecting
        binding.selectToolbar.title =
            getString(R.string.file_list_select_title_format, selectedPaths.size)
        clearSelectionCallback.isEnabled = isSelecting
    }

    private fun getFolder(file: RecycledFile): String =
        file.originalFolder.ifEmpty { getString(R.string.storage_internal_title) }

    private fun getTotalSize(files: List<RecycledFile>): String =
        if (files.all { it.path in sizes }) {
            files.sumOf { sizes[it.path] ?: 0L }.asFileSize().formatHumanReadable(requireContext())
        } else {
            getString(R.string.recycle_bin_size_unknown)
        }

    private val selectedFiles: List<RecycledFile>
        get() = files.filter { it.path in selectedPaths }

    private fun clearSelection() {
        selectedPaths.clear()
        showFiles()
    }

    override fun toggleSelected(file: RecycledFile) {
        if (!selectedPaths.remove(file.path)) {
            selectedPaths.add(file.path)
        }
        showFiles()
    }

    override fun onClick(file: RecycledFile) {
        if (selectedPaths.isNotEmpty()) {
            toggleSelected(file)
            return
        }
        val deleted = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
            .format(Date(file.deletedMillis))
        showDialog(
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(file.original.fileName.toString())
                .setMessage(
                    getString(
                        R.string.recycle_bin_details_format, file.original.parent.toString(),
                        deleted, getTotalSize(listOf(file))
                    )
                )
                .setPositiveButton(R.string.recycle_bin_restore) { _, _ -> restore(listOf(file)) }
                .setNegativeButton(R.string.close, null)
                .setNeutralButton(R.string.recycle_bin_delete) { _, _ ->
                    confirmDelete(listOf(file))
                }
        )
    }

    override fun restore(files: List<RecycledFile>) {
        if (files.isEmpty()) {
            return
        }
        selectedPaths.clear()
        RecycleBin.startRestore(files, requireContext())
    }

    override fun confirmDelete(files: List<RecycledFile>) {
        if (files.isEmpty()) {
            return
        }
        showDialog(
            MaterialAlertDialogBuilder(requireContext())
                .setMessage(
                    getQuantityString(
                        R.plurals.recycle_bin_delete_message_format, files.size, files.size,
                        getTotalSize(files)
                    )
                )
                .setPositiveButton(R.string.delete) { _, _ ->
                    selectedPaths.clear()
                    RecycleBin.startDelete(files, requireContext())
                }
                .setNegativeButton(android.R.string.cancel, null)
        )
    }

    private fun showDialog(builder: MaterialAlertDialogBuilder) {
        dialog?.dismiss()
        dialog = builder.show()
    }
}
