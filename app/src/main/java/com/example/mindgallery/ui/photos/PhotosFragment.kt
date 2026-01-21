package com.example.mindgallery.ui.photos

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.ProgressBar
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.StaggeredGridLayoutManager
import com.example.mindgallery.R
import com.example.mindgallery.data.favorites.FavoritesRepository
import com.example.mindgallery.domain.model.MediaItem
import kotlinx.coroutines.launch

class PhotosFragment : Fragment(R.layout.fragment_photos) {

    private val vm by viewModels<PhotosViewModel>()

    private lateinit var rv: RecyclerView
    private lateinit var progress: ProgressBar
    private lateinit var adapter: MediaAdapter
    private lateinit var favRepo: FavoritesRepository

    private var actionMode: androidx.appcompat.view.ActionMode? = null

    private val actionCallback = object : androidx.appcompat.view.ActionMode.Callback {
        override fun onCreateActionMode(mode: androidx.appcompat.view.ActionMode, menu: Menu): Boolean {
            mode.setTitle("Select media")
            mode.menuInflater.inflate(R.menu.menu_select_photos, menu)
            return true
        }

        override fun onPrepareActionMode(mode: androidx.appcompat.view.ActionMode, menu: Menu): Boolean = false

        override fun onActionItemClicked(mode: androidx.appcompat.view.ActionMode, item: MenuItem): Boolean {
            return when (item.itemId) {
                R.id.action_create_note -> {
                    val selectedUris = adapter.getSelectedUris()
                    if (selectedUris.isNotEmpty()) {
                        // Navigate to Note Editor with selected media
                        val intent = Intent(requireContext(), com.example.mindgallery.ui.notes.NoteEditorActivity::class.java)
                        intent.putStringArrayListExtra("uris", ArrayList(selectedUris.map { it.toString() }))
                        startActivity(intent)
                    }
                    mode.finish()
                    true
                }
                else -> false
            }
        }

        override fun onDestroyActionMode(mode: androidx.appcompat.view.ActionMode) {
            adapter.exitSelectionMode()
            actionMode = null
        }
    }

    private val reqPerms = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { vm.load() }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        favRepo = FavoritesRepository(requireContext().applicationContext)
        rv = view.findViewById(R.id.rvPhotos)
        progress = view.findViewById(R.id.progress)

        // Lưới 2 cột (masonry) - set trước adapter để masonry hiển thị ngay
        val layoutManager = StaggeredGridLayoutManager(
            2, StaggeredGridLayoutManager.VERTICAL
        ).apply {
            gapStrategy = StaggeredGridLayoutManager.GAP_HANDLING_MOVE_ITEMS_BETWEEN_SPANS
            // Tối ưu để masonry hiển thị ngay
            isItemPrefetchEnabled = true
        }
        rv.layoutManager = layoutManager
        // Đảm bảo RecyclerView không có fixed size để masonry hoạt động đúng
        rv.setHasFixedSize(false)
        // Tắt item animator để tránh layout bị hỏng khi scroll
        rv.itemAnimator = null

        adapter = MediaAdapter(
            onClick = { item ->
                if (adapter.selectionMode) {
                    adapter.toggleSelection(item)
                    actionMode?.title = "${adapter.getSelectedCount()} selected"
                    if (adapter.getSelectedCount() == 0) actionMode?.finish()
                } else {
                    openViewer(item)
                }
            },
            onToggleFav = { item ->
                // Bỏ favorite trong Library - không làm gì
            },
            onLongClick = { item ->
                if (!adapter.selectionMode) {
                    adapter.enterSelectionMode()
                    actionMode = (requireActivity() as AppCompatActivity).startSupportActionMode(actionCallback)
                }
                adapter.toggleSelection(item)
                actionMode?.title = "${adapter.getSelectedCount()} selected"
            },
            toggleSelect = { item ->
                adapter.toggleSelection(item)
                actionMode?.title = "${adapter.getSelectedCount()} selected"
                if (adapter.getSelectedCount() == 0) actionMode?.finish()
            },
            showFavoriteButton = false // Ẩn nút favorite trong Library
        )

        rv.adapter = adapter
        if (rv.itemDecorationCount == 0) {
            rv.addItemDecoration(SpacingDecoration(space = dp(5)))
        }

        vm.items.observe(viewLifecycleOwner) { items ->
            adapter.submitList(items) {
                // Đảm bảo layout được update sau khi submit list
                rv.post {
                    if (rv.width > 0) {
                        layoutManager.invalidateSpanAssignments()
                    }
                }
            }
        }
        vm.loading.observe(viewLifecycleOwner) { progress.isVisible = it }

        // Sync favorites từ repo
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                favRepo.favoritesFlow.collect { favSet ->
                    vm.applyFavorites(favSet)
                }
            }
        }
        
        // Nếu đã có data từ preload, không cần request permissions lại
        // Chỉ load lại nếu chưa có data
        if (vm.items.value.isNullOrEmpty()) {
            requestMediaPermissions()
        }
    }

    override fun onResume() {
        super.onResume()
        // Chỉ request permissions nếu chưa có data và chưa có permissions
        if (vm.items.value.isNullOrEmpty()) {
            requestMediaPermissions()
        }
    }

    private fun openViewer(item: MediaItem) {
        // Mở ViewerActivity trong app thay vì app mặc định
        val intent = Intent(requireContext(), com.example.mindgallery.viewer.ViewerActivity::class.java).apply {
            putExtra("uri", item.uri.toString())
            putExtra("type", item.type.name.lowercase())
        }
        startActivity(intent)
    }

    private fun requestMediaPermissions() {
        val perms = if (Build.VERSION.SDK_INT >= 33) {
            arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        reqPerms.launch(perms)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
