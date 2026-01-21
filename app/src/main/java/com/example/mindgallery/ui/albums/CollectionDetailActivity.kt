package com.example.mindgallery.ui.albums

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.StaggeredGridLayoutManager
import com.example.mindgallery.R
import com.example.mindgallery.data.notes.AppDatabase
import com.example.mindgallery.data.notes.Note
import com.example.mindgallery.ui.notes.NoteAdapter
import com.example.mindgallery.ui.notes.NoteEditorActivity
import com.example.mindgallery.ui.photos.SpacingDecoration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CollectionDetailActivity : AppCompatActivity() {

    companion object {
        fun intent(context: Context, collectionId: Long, collectionName: String): Intent {
            return Intent(context, CollectionDetailActivity::class.java).apply {
                putExtra("collectionId", collectionId)
                putExtra("collectionName", collectionName)
            }
        }
    }

    private lateinit var rv: RecyclerView
    private lateinit var tvTitle: TextView
    private var collectionId: Long = -1L
    
    private val adapter = NoteAdapter(
        onClick = { note ->
            startActivity(
                Intent(this, NoteEditorActivity::class.java)
                    .putExtra("noteId", note.id)
            )
        },
        onLongClick = { note ->
            showRemoveNoteDialog(note)
        },
        showFavoriteButton = false // Ẩn nút favorite khi note đã trong collection
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_collection_detail)

        collectionId = intent.getLongExtra("collectionId", -1L)
        val collectionName = intent.getStringExtra("collectionName") ?: "Collection"

        // Setup toolbar
        val toolbar = findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setDisplayShowHomeEnabled(true)
        toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }

        tvTitle = findViewById(R.id.tvTitle)
        rv = findViewById(R.id.rvNotes)

        tvTitle.text = collectionName

        // Staggered Grid giống Notes tab
        rv.layoutManager = StaggeredGridLayoutManager(
            2, StaggeredGridLayoutManager.VERTICAL
        ).apply {
            gapStrategy = StaggeredGridLayoutManager.GAP_HANDLING_MOVE_ITEMS_BETWEEN_SPANS
        }
        rv.adapter = adapter
        rv.setHasFixedSize(false)
        rv.itemAnimator = null

        if (rv.itemDecorationCount == 0) {
            val spacing = (4 * resources.displayMetrics.density).toInt()
            rv.addItemDecoration(SpacingDecoration(spacing))
        }

        loadCollectionNotes(collectionId)
    }

    private fun loadCollectionNotes(collectionId: Long) {
        lifecycleScope.launch {
            val noteDao = AppDatabase.get(this@CollectionDetailActivity).noteDao()
            
            // Sử dụng query trực tiếp thay vì load toàn bộ notes rồi filter
            noteDao.getNotesByCollectionFlow(collectionId).collectLatest { notes ->
                adapter.submitList(notes)
            }
        }
    }
    
    private fun showRemoveNoteDialog(note: Note) {
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Xóa note khỏi collection")
            .setMessage("Bạn có chắc chắn muốn xóa note \"${note.title.ifBlank { "Untitled" }}\" khỏi collection này?")
            .setPositiveButton("Xóa") { _, _ ->
                removeNoteFromCollection(note)
            }
            .setNegativeButton("Hủy", null)
            .show()
    }
    
    private fun removeNoteFromCollection(note: Note) {
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                val dao = AppDatabase.get(this@CollectionDetailActivity).collectionDao()
                val collection = dao.getById(collectionId)
                
                // Xóa note cụ thể khỏi collection (sử dụng noteId nếu có, fallback về mediaUri)
                // Điều này đảm bảo chỉ xóa đúng note được chọn, không xóa các notes khác có cùng coverUri
                dao.removeNoteFromCollection(collectionId, note.id, note.coverUri ?: "")
                android.util.Log.d("CollectionDetail", "Removed note ${note.id} from collection $collectionId")
                
                // Kiểm tra xem note bị xóa có phải là cover của collection không
                if (collection != null && collection.coverUri == note.coverUri) {
                    // Lấy coverUri của note được add gần nhất còn lại trong collection
                    // (loại trừ note đang bị xóa)
                    val latestCoverUri = dao.getLatestNoteCoverUri(collectionId, note.id)
                    dao.update(collection.copy(coverUri = latestCoverUri))
                    android.util.Log.d("CollectionDetail", "Updated collection cover from ${note.coverUri} to ${latestCoverUri ?: "null"}")
                }
            }
            android.widget.Toast.makeText(
                this@CollectionDetailActivity,
                "Đã xóa note khỏi collection",
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    }
}

