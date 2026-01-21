package com.example.mindgallery.ui.albums

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.mindgallery.R
import com.example.mindgallery.data.collections.Collection
import com.example.mindgallery.data.notes.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AlbumsFragment : Fragment(R.layout.fragment_albums) {

    private lateinit var rv: RecyclerView
    private lateinit var btnAdd: ImageButton
    private var actionMode: androidx.appcompat.view.ActionMode? = null
    
    private val actionCallback = object : androidx.appcompat.view.ActionMode.Callback {
        override fun onCreateActionMode(mode: androidx.appcompat.view.ActionMode, menu: Menu): Boolean {
            mode.menuInflater.inflate(R.menu.menu_select_collections, menu)
            // Set màu icon delete theo theme
            val deleteItem = menu.findItem(R.id.action_delete)
            deleteItem?.icon?.setTint(requireContext().getColor(R.color.text_dark_brown))
            return true
        }

        override fun onPrepareActionMode(mode: androidx.appcompat.view.ActionMode, menu: Menu): Boolean {
            // Cập nhật số lượng items đã chọn
            val count = adapter.getSelectedCount()
            mode.title = if (count > 0) "$count selected" else "Select items"
            return true
        }

        override fun onActionItemClicked(mode: androidx.appcompat.view.ActionMode, item: MenuItem): Boolean {
            return when (item.itemId) {
                R.id.action_delete -> {
                    val selectedIds = adapter.getSelectedIds()
                    if (selectedIds.isNotEmpty()) {
                        showDeleteCollectionsDialog(selectedIds)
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
    
    private lateinit var adapter: CollectionAdapter

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        rv = view.findViewById(R.id.rvCollections)
        btnAdd = view.findViewById(R.id.btnAdd)
        
        // Initialize adapter after view is created
        adapter = CollectionAdapter(
            onClick = { collection ->
                // onClick chỉ được gọi khi KHÔNG trong selection mode
                // Trong selection mode, adapter sẽ gọi toggleSelect callback thay vì onClick
                showCollectionDetail(collection.id, collection.name)
            },
            onLongClick = { collection ->
                // onLongClick chỉ được gọi khi chưa vào selection mode
                // Adapter sẽ tự động toggle selection và gọi toggleSelect callback
                adapter.enterSelectionMode()
                actionMode = (requireActivity() as AppCompatActivity).startSupportActionMode(actionCallback)
            },
            toggleSelect = { collection ->
                // Callback này được gọi từ adapter sau khi đã toggle selection
                // Chỉ cần update action mode title
                actionMode?.title = "${adapter.getSelectedCount()} selected"
                if (adapter.getSelectedCount() == 0) actionMode?.finish()
            }
        )
        
        rv.layoutManager = GridLayoutManager(requireContext(), 2).apply {
            isItemPrefetchEnabled = true
        }
        rv.adapter = adapter
        rv.setHasFixedSize(false) // Để adapter có thể tính toán kích thước động
        rv.itemAnimator = null
        // Không cần SpacingDecoration vì items đã có margin trong XML

        // Load collections from database
        loadCollections()
        
        // Create new collection
        btnAdd.setOnClickListener { showCreateCollectionDialog() }
    }

    private fun loadCollections() {
        viewLifecycleOwner.lifecycleScope.launch {
            val dao = AppDatabase.get(requireContext()).collectionDao()
            dao.getCollectionsWithCount().collectLatest { collections ->
                adapter.submitList(collections)
            }
        }
    }

    private fun showCreateCollectionDialog() {
        val input = EditText(requireContext()).apply {
            hint = "Collection name"
            setPadding(40, 20, 40, 20)
        }
        
        AlertDialog.Builder(requireContext())
            .setTitle("Create collection")
            .setView(input)
            .setPositiveButton("Create") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) {
                    createCollection(name)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun createCollection(name: String) {
        viewLifecycleOwner.lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                val dao = AppDatabase.get(requireContext()).collectionDao()
                dao.insert(Collection(name = name))
            }
            // Collections will auto-refresh via Flow
        }
    }

    private fun showCollectionDetail(collectionId: Long, collectionName: String) {
        startActivity(
            CollectionDetailActivity.intent(requireContext(), collectionId, collectionName)
        )
    }
    
    private fun showDeleteCollectionsDialog(collectionIds: List<Long>) {
        val count = collectionIds.size
        AlertDialog.Builder(requireContext())
            .setTitle("Xóa collection")
            .setMessage("Bạn có chắc chắn muốn xóa $count collection${if (count > 1) "s" else ""}? Hành động này không thể hoàn tác.")
            .setPositiveButton("Xóa") { _, _ ->
                deleteCollections(collectionIds)
            }
            .setNegativeButton("Hủy", null)
            .show()
    }
    
    private fun deleteCollections(collectionIds: List<Long>) {
        viewLifecycleOwner.lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                val dao = AppDatabase.get(requireContext()).collectionDao()
                // Xóa tất cả collections đã chọn
                collectionIds.forEach { id ->
                    dao.delete(id)
                }
            }
            android.widget.Toast.makeText(
                requireContext(),
                "Đã xóa ${collectionIds.size} collection${if (collectionIds.size > 1) "s" else ""}",
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        rv.adapter = null
    }
}
