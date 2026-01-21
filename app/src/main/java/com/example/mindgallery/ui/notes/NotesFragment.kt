package com.example.mindgallery.ui.notes

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.mindgallery.R
import com.example.mindgallery.data.notes.AppDatabase
import com.example.mindgallery.data.notes.Note
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class NotesFragment : Fragment(R.layout.fragment_notes) {

    private lateinit var adapter: NoteAdapter
    private lateinit var etSearch: TextInputEditText
    private var allNotes: List<Note> = emptyList()
    private var favoriteNoteIds: Set<Long> = emptySet()
    private var currentFilter: FilterType = FilterType.ALL
    private var searchJob: Job? = null
    private var currentSearchQuery: String = ""
    private var actionMode: androidx.appcompat.view.ActionMode? = null
    
    private val actionCallback = object : androidx.appcompat.view.ActionMode.Callback {
        override fun onCreateActionMode(mode: androidx.appcompat.view.ActionMode, menu: Menu): Boolean {
            mode.menuInflater.inflate(R.menu.menu_select_notes, menu)
            // Set màu icon delete và add theo theme
            val deleteItem = menu.findItem(R.id.action_delete)
            deleteItem?.icon?.setTint(requireContext().getColor(R.color.text_dark_brown))
            val addItem = menu.findItem(R.id.action_add_to_collection)
            addItem?.icon?.setTint(requireContext().getColor(R.color.text_dark_brown))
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
                R.id.action_add_to_collection -> {
                    val selectedIds = adapter.getSelectedIds()
                    if (selectedIds.isNotEmpty()) {
                        showAddToCollectionDialogForSelected(selectedIds)
                    }
                    mode.finish()
                    true
                }
                R.id.action_delete -> {
                    val selectedIds = adapter.getSelectedIds()
                    if (selectedIds.isNotEmpty()) {
                        showDeleteNotesDialog(selectedIds)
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

    enum class FilterType { ALL, FAVORITES }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val topBar = view.findViewById<MaterialToolbar>(R.id.topBar)
        etSearch = view.findViewById<TextInputEditText>(R.id.etSearch)
        val rv = view.findViewById<RecyclerView>(R.id.rvNotes)
        val chipAll = view.findViewById<com.google.android.material.chip.Chip>(R.id.chipAll)
        val chipFavorites = view.findViewById<com.google.android.material.chip.Chip>(R.id.chipFavorites)

        // Nút + trên toolbar
        topBar.setOnMenuItemClickListener(::onMenuClick)

        // Filter tabs
        chipAll.setOnClickListener {
            currentFilter = FilterType.ALL
            chipAll.isChecked = true
            chipFavorites.isChecked = false
            updateChipColors(chipAll, chipFavorites)
            applySearch(currentSearchQuery)
        }
        chipFavorites.setOnClickListener {
            currentFilter = FilterType.FAVORITES
            chipAll.isChecked = false
            chipFavorites.isChecked = true
            updateChipColors(chipAll, chipFavorites)
            applySearch(currentSearchQuery)
        }
        
        // Cập nhật màu sắc ban đầu
        updateChipColors(chipAll, chipFavorites)

        adapter = NoteAdapter(
            onClick = { note ->
                // onClick chỉ được gọi khi KHÔNG trong selection mode
                // Trong selection mode, adapter sẽ gọi toggleSelect callback thay vì onClick
                startActivity(
                    Intent(requireContext(), NoteEditorActivity::class.java)
                        .putExtra("noteId", note.id)
                )
            },
            onLongClick = { note ->
                // onLongClick chỉ được gọi khi chưa vào selection mode
                // Adapter sẽ tự động toggle selection và gọi toggleSelect callback
                adapter.enterSelectionMode()
                actionMode = (requireActivity() as AppCompatActivity).startSupportActionMode(actionCallback)
            },
            onToggleFav = { note ->
                if (!adapter.selectionMode) {
                    toggleNoteFavorite(note.id)
                }
            },
            favoriteIds = { favoriteNoteIds },
            toggleSelect = { note ->
                // Callback này được gọi từ adapter sau khi đã toggle selection
                // Chỉ cần update action mode title
                actionMode?.title = "${adapter.getSelectedCount()} selected"
                if (adapter.getSelectedCount() == 0) actionMode?.finish()
            }
        )
        
        // Grid 2 cột đều nhau vuông như ảnh mẫu
        rv.layoutManager = GridLayoutManager(requireContext(), 2).apply {
            isItemPrefetchEnabled = true
        }
        rv.adapter = adapter
        rv.setHasFixedSize(true) // Để các item đều nhau vuông
        rv.itemAnimator = null
        rv.isNestedScrollingEnabled = true
        
        // Add spacing decoration
        if (rv.itemDecorationCount == 0) {
            val spacing = (4 * resources.displayMetrics.density).toInt()
            rv.addItemDecoration(com.example.mindgallery.ui.photos.SpacingDecoration(spacing))
        }

        // Load favorites from preferences
        val prefs = requireContext().getSharedPreferences("note_favorites", android.content.Context.MODE_PRIVATE)
        favoriteNoteIds = prefs.getStringSet("ids", emptySet())?.mapNotNull { it.toLongOrNull() }?.toSet() ?: emptySet()

        val dao = AppDatabase.get(requireContext()).noteDao()
        viewLifecycleOwner.lifecycleScope.launch {
            dao.getAllFlow().collectLatest { list ->
                allNotes = list
                applySearch(currentSearchQuery)
            }
        }

        // Real-time search với TextWatcher
        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                // Hủy search job cũ nếu có
                searchJob?.cancel()
                // Tạo job mới với delay để tránh search quá nhiều
                searchJob = viewLifecycleOwner.lifecycleScope.launch {
                    delay(300) // Delay 300ms sau khi người dùng ngừng gõ
                    currentSearchQuery = s?.toString().orEmpty()
                    applySearch(currentSearchQuery)
                }
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun onMenuClick(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_add) {
            startActivity(Intent(requireContext(), NoteEditorActivity::class.java))
            return true
        }
        return false
    }

    private fun applySearch(query: String?) {
        val q = query?.trim().orEmpty().lowercase()
        var filtered = when (currentFilter) {
            FilterType.ALL -> allNotes
            FilterType.FAVORITES -> allNotes.filter { it.id in favoriteNoteIds }
        }
        
        if (q.isNotBlank()) {
            filtered = filtered.filter { n ->
                n.title.orEmpty().lowercase().contains(q) ||
                        n.tags.orEmpty().lowercase().contains(q)
            }
        }
        adapter.submitList(filtered)
    }

    private fun toggleNoteFavorite(noteId: Long) {
        favoriteNoteIds = if (noteId in favoriteNoteIds) {
            favoriteNoteIds - noteId
        } else {
            favoriteNoteIds + noteId
        }
        // Save to preferences
        val prefs = requireContext().getSharedPreferences("note_favorites", android.content.Context.MODE_PRIVATE)
        prefs.edit().putStringSet("ids", favoriteNoteIds.map { it.toString() }.toSet()).apply()
        
        // Notify adapter to update icon without full list refresh
        adapter.notifyDataSetChanged()
    }

    private fun showAddToCollectionDialog(note: Note) {
        viewLifecycleOwner.lifecycleScope.launch {
            val dao = AppDatabase.get(requireContext()).collectionDao()
            val collections = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                dao.getAll()
            }
            
            if (collections.isEmpty()) {
                android.widget.Toast.makeText(
                    requireContext(),
                    "Please create a collection first",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
                return@launch
            }
            
            val names = collections.map { it.name }.toTypedArray()
            androidx.appcompat.app.AlertDialog.Builder(requireContext())
                .setTitle("Add to collection")
                .setItems(names) { _, which ->
                    val selectedCollection = collections[which]
                    addNoteToCollection(note, selectedCollection.id)
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }
    
    private fun showAddToCollectionDialogForSelected(noteIds: List<Long>) {
        viewLifecycleOwner.lifecycleScope.launch {
            val dao = AppDatabase.get(requireContext()).collectionDao()
            val collections = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                dao.getAll()
            }
            
            if (collections.isEmpty()) {
                android.widget.Toast.makeText(
                    requireContext(),
                    "Please create a collection first",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
                return@launch
            }
            
            val names = collections.map { it.name }.toTypedArray()
            androidx.appcompat.app.AlertDialog.Builder(requireContext())
                .setTitle("Add ${noteIds.size} note${if (noteIds.size > 1) "s" else ""} to collection")
                .setItems(names) { _, which ->
                    val selectedCollection = collections[which]
                    addNotesToCollection(noteIds, selectedCollection.id)
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }
    
    private fun addNotesToCollection(noteIds: List<Long>, collectionId: Long) {
        viewLifecycleOwner.lifecycleScope.launch {
            val dao = AppDatabase.get(requireContext()).collectionDao()
            val noteDao = AppDatabase.get(requireContext()).noteDao()
            
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val notes = noteIds.mapNotNull { id -> noteDao.getById(id) }
                var isFirstNote = true
                
                notes.forEach { note ->
                    // Kiểm tra xem note này đã có trong collection chưa (sử dụng noteId)
                    val noteAlreadyInCollection = dao.isNoteInCollection(collectionId, note.id, note.coverUri)
                    
                    if (noteAlreadyInCollection) {
                        android.util.Log.d("NotesFragment", "Note ${note.id} already in collection $collectionId, skipping")
                        return@forEach
                    }
                    
                    // Add note vào collection (lưu cả noteId và mediaUri)
                    val media = com.example.mindgallery.data.collections.CollectionMedia(
                        collectionId = collectionId,
                        mediaUri = note.coverUri ?: "", // Giữ lại để backward compatible
                        noteId = note.id // Lưu noteId để xác định chính xác note nào
                    )
                    dao.insertMedia(media)
                    android.util.Log.d("NotesFragment", "Added note ${note.id} to collection $collectionId")
                    
                    // Update collection cover nếu đây là note đầu tiên
                    if (isFirstNote) {
                        val collection = dao.getById(collectionId)
                        if (collection != null) {
                            dao.update(collection.copy(coverUri = note.coverUri))
                        }
                        isFirstNote = false
                    }
                }
            }
            
            android.widget.Toast.makeText(
                requireContext(),
                "Added ${noteIds.size} note${if (noteIds.size > 1) "s" else ""} to collection",
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun updateChipColors(chipAll: com.google.android.material.chip.Chip, chipFavorites: com.google.android.material.chip.Chip) {
        // Màu beige cho checkmark icon
        val checkmarkColor = requireContext().getColor(R.color.background_beige)
        
        // Chip All: selected = dark brown bg + white text, unselected = light bg + dark text + border
        if (chipAll.isChecked) {
            chipAll.setChipBackgroundColorResource(R.color.button_dark_brown)
            chipAll.setTextColor(requireContext().getColor(android.R.color.white))
            chipAll.chipStrokeWidth = 0f
            // Set màu checkmark icon thành beige và hiển thị checkmark
            chipAll.checkedIconTint = android.content.res.ColorStateList.valueOf(checkmarkColor)
            chipAll.isCheckedIconVisible = true
        } else {
            chipAll.setChipBackgroundColorResource(R.color.background_cream)
            chipAll.setTextColor(requireContext().getColor(R.color.text_dark_brown))
            chipAll.setChipStrokeColorResource(R.color.button_dark_brown)
            chipAll.chipStrokeWidth = 1f
            chipAll.isCheckedIconVisible = false
        }
        
        // Chip Favorites: selected = dark brown bg + white text, unselected = light bg + dark text + border
        if (chipFavorites.isChecked) {
            chipFavorites.setChipBackgroundColorResource(R.color.button_dark_brown)
            chipFavorites.setTextColor(requireContext().getColor(android.R.color.white))
            chipFavorites.chipStrokeWidth = 0f
            // Set màu checkmark icon thành beige và hiển thị checkmark
            chipFavorites.checkedIconTint = android.content.res.ColorStateList.valueOf(checkmarkColor)
            chipFavorites.isCheckedIconVisible = true
        } else {
            chipFavorites.setChipBackgroundColorResource(R.color.background_cream)
            chipFavorites.setTextColor(requireContext().getColor(R.color.text_dark_brown))
            chipFavorites.setChipStrokeColorResource(R.color.button_dark_brown)
            chipFavorites.chipStrokeWidth = 1f
            chipFavorites.isCheckedIconVisible = false
        }
    }


    private fun addNoteToCollection(note: Note, collectionId: Long) {
        viewLifecycleOwner.lifecycleScope.launch {
            val dao = AppDatabase.get(requireContext()).collectionDao()
            
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                // Kiểm tra xem note này đã có trong collection chưa (tránh duplicate)
                // Sử dụng noteId để kiểm tra chính xác
                val noteAlreadyInCollection = dao.isNoteInCollection(collectionId, note.id, note.coverUri)
                
                if (noteAlreadyInCollection) {
                    // Note đã có trong collection, không add lại
                    android.util.Log.d("NotesFragment", "Note ${note.id} already in collection $collectionId")
                    return@withContext
                }
                
                // Kiểm tra xem đây có phải là note đầu tiên được thêm vào collection không
                val existingMedia = dao.getMediaByCollection(collectionId)
                val isFirstNote = existingMedia.isEmpty()
                
                // Add note vào collection (lưu cả noteId và mediaUri để backward compatible)
                val media = com.example.mindgallery.data.collections.CollectionMedia(
                    collectionId = collectionId,
                    mediaUri = note.coverUri ?: "", // Giữ lại để backward compatible
                    noteId = note.id // Lưu noteId để xác định chính xác note nào
                )
                dao.insertMedia(media)
                android.util.Log.d("NotesFragment", "Added note ${note.id} to collection $collectionId")
                
                // Update collection cover nếu đây là note đầu tiên
                // (kể cả khi note không có coverUri, sẽ set null để hiển thị placeholder)
                if (isFirstNote) {
                    val collection = dao.getById(collectionId)
                    if (collection != null) {
                        // Lấy coverUri từ note (có thể null nếu note không có cover)
                        // Nếu null, sẽ hiển thị placeholder trong adapter
                        dao.update(collection.copy(coverUri = note.coverUri))
                    }
                }
            }
            
            android.widget.Toast.makeText(
                requireContext(),
                "Added to collection",
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    }
    
    private fun showDeleteNotesDialog(noteIds: List<Long>) {
        val count = noteIds.size
        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("Xóa note")
            .setMessage("Bạn có chắc chắn muốn xóa $count note${if (count > 1) "s" else ""}? Hành động này không thể hoàn tác.")
            .setPositiveButton("Xóa") { _, _ ->
                deleteNotes(noteIds)
            }
            .setNegativeButton("Hủy", null)
            .show()
    }
    
    private fun deleteNotes(noteIds: List<Long>) {
        viewLifecycleOwner.lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                val dao = AppDatabase.get(requireContext()).noteDao()
                val collectionDao = AppDatabase.get(requireContext()).collectionDao()
                // Xóa tất cả notes đã chọn
                noteIds.forEach { id ->
                    val note = dao.getById(id)
                    if (note != null) {
                        // Xóa mediaUri khỏi collections nếu note bị xóa
                        if (!note.coverUri.isNullOrBlank()) {
                            // Lấy tất cả collections chứa mediaUri này
                            val collections = collectionDao.getCollectionsByMediaUri(note.coverUri)
                            
                            // Với mỗi collection, kiểm tra và cập nhật cover nếu cần
                            collections.forEach { collection ->
                                if (collection.coverUri == note.coverUri) {
                                    // Cover của collection là coverUri của note bị xóa
                                    // Cập nhật cover thành coverUri của note mới nhất còn lại
                                    // (loại trừ note đang bị xóa)
                                    val latestCoverUri = collectionDao.getLatestNoteCoverUri(collection.id, note.id)
                                    collectionDao.update(collection.copy(coverUri = latestCoverUri))
                                }
                            }
                            
                            // Xóa mediaUri khỏi collections nếu không còn note nào dùng
                            collectionDao.removeMediaByUriIfNotUsed(note.coverUri)
                        }
                        dao.delete(note)
                        dao.clearMedias(id)
                    }
                }
            }
            android.widget.Toast.makeText(
                requireContext(),
                "Đã xóa ${noteIds.size} note${if (noteIds.size > 1) "s" else ""}",
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    }
}
