package com.example.mindgallery.ui.notes

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.TextWatcher
import android.text.style.StyleSpan
import android.text.style.StrikethroughSpan
import android.text.style.UnderlineSpan
import android.view.ViewGroup
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.children
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.example.mindgallery.R
import com.example.mindgallery.data.notes.AppDatabase
import com.example.mindgallery.data.notes.Note
import com.example.mindgallery.data.notes.NoteMedia
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class NoteEditorActivity : AppCompatActivity() {

    private lateinit var etTitle: EditText
    private lateinit var etTags: EditText
    private lateinit var chipGroupTags: com.google.android.material.chip.ChipGroup
    private lateinit var contentEditor: ContentEditorView
    private lateinit var btnSave: Button
    private lateinit var tvAutosave: TextView
    private lateinit var tvSaveStatus: TextView
    private lateinit var btnBold: ImageButton
    private lateinit var btnItalic: ImageButton
    private lateinit var btnUnderline: ImageButton
    private lateinit var btnStrikethrough: ImageButton
    private lateinit var btnBullet: ImageButton
    private lateinit var btnAddImage: ImageButton
    private lateinit var btnAddVideo: ImageButton

    private var editingId: Long? = null
    private var autosaveJob: Job? = null
    private val saveMutex = Mutex() // Đảm bảo chỉ có một lần save tại một thời điểm
    
    // Format toggle states
    private var isBoldSelected = false
    private var isItalicSelected = false
    private var isUnderlineSelected = false
    private var isStrikethroughSelected = false

    // Chọn nhiều ảnh cùng lúc
    // Lưu ý: GetMultipleContents() không tự động grant persistable permission
    // Tuy nhiên, URIs từ MediaStore (content://media/...) không cần persistable permission
    // Chọn nhiều ảnh cùng lúc
    // Sử dụng OpenMultipleDocuments để có persistable URI permissions ngay từ đầu
    // Điều này đảm bảo URIs từ MediaDocumentsProvider có persistable permissions
    private val pickImages = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { uri ->
                // OpenMultipleDocuments tự động grant persistable URI permissions
                // Nhưng ta vẫn cần take persistable permission để đảm bảo
                try {
                    val authority = uri.authority ?: ""
                    val isMediaDocumentsProvider = authority.contains("media.documents")
                    val isSafUri = authority.contains("documents") || uri.toString().contains("/documents/")
                    val needsPersistablePermission = isMediaDocumentsProvider || isSafUri
                    
                    if (needsPersistablePermission) {
                        // Kiểm tra xem permission đã có chưa
                        val persistedUris = contentResolver.persistedUriPermissions
                        val hasPermission = persistedUris.any { it.uri == uri && it.isReadPermission }
                        
                        if (!hasPermission) {
                            try {
                                contentResolver.takePersistableUriPermission(
                                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                                )
                                android.util.Log.d("NoteEditor", "Granted persistable permission for URI: $uri")
                            } catch (e: SecurityException) {
                                // Có thể URI không hỗ trợ persistable permission
                                android.util.Log.w("NoteEditor", "Cannot take persistable permission for URI: $uri", e)
                            } catch (e: Exception) {
                                android.util.Log.e("NoteEditor", "Error taking persistable permission for URI: $uri", e)
                            }
                        } else {
                            android.util.Log.d("NoteEditor", "Persistable permission already exists for URI: $uri")
                        }
                    }
                } catch (e: Exception) {
                    android.util.Log.e("NoteEditor", "Error handling URI permission: $uri", e)
                }
            }
            // Insert trực tiếp vào content editor (Notion style)
            contentEditor.insertMedias(uris)
            triggerAutosave()
        }
    }

    // Chọn nhiều video cùng lúc
    // Sử dụng OpenMultipleDocuments để có persistable URI permissions ngay từ đầu
    private val pickVideos = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { uri ->
                // OpenMultipleDocuments tự động grant persistable URI permissions
                // Nhưng ta vẫn cần take persistable permission để đảm bảo
                try {
                    val authority = uri.authority ?: ""
                    val isMediaDocumentsProvider = authority.contains("media.documents")
                    val isSafUri = authority.contains("documents") || uri.toString().contains("/documents/")
                    val needsPersistablePermission = isMediaDocumentsProvider || isSafUri
                    
                    if (needsPersistablePermission) {
                        // Kiểm tra xem permission đã có chưa
                        val persistedUris = contentResolver.persistedUriPermissions
                        val hasPermission = persistedUris.any { it.uri == uri && it.isReadPermission }
                        
                        if (!hasPermission) {
                            try {
                                contentResolver.takePersistableUriPermission(
                                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                                )
                                android.util.Log.d("NoteEditor", "Granted persistable permission for URI: $uri")
                            } catch (e: SecurityException) {
                                // Có thể URI không hỗ trợ persistable permission
                                android.util.Log.w("NoteEditor", "Cannot take persistable permission for URI: $uri", e)
                            } catch (e: Exception) {
                                android.util.Log.e("NoteEditor", "Error taking persistable permission for URI: $uri", e)
                            }
                        } else {
                            android.util.Log.d("NoteEditor", "Persistable permission already exists for URI: $uri")
                        }
                    }
                } catch (e: Exception) {
                    android.util.Log.e("NoteEditor", "Error handling URI permission: $uri", e)
                }
            }
            // Insert trực tiếp vào content editor (Notion style)
            contentEditor.insertMedias(uris)
            triggerAutosave()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_note_editor)

        // Setup toolbar
        val toolbar = findViewById<androidx.appcompat.widget.Toolbar>(R.id.topBar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setDisplayShowHomeEnabled(true)
        
        // Handle back button press - trigger autosave và finish ngay
        // Autosave sẽ được xử lý trong onStop() để tránh block main thread
        val backCallback = object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Cancel autosave job đang delay và trigger save ngay
                autosaveJob?.cancel()
                if (::contentEditor.isInitialized && ::etTitle.isInitialized) {
                    // Trigger save ngay (không delay) nhưng không đợi
                    lifecycleScope.launch {
                        try {
                            saveImmediately()
                        } catch (e: Exception) {
                            android.util.Log.e("NoteEditor", "Error saving on back press", e)
                        }
                    }
                }
                // Finish ngay (onStop() sẽ đảm bảo lưu được gọi)
                finish()
            }
        }
        onBackPressedDispatcher.addCallback(this, backCallback)
        
        toolbar.setNavigationOnClickListener { 
            onBackPressedDispatcher.onBackPressed()
        }
        
        etTitle = findViewById(R.id.etTitle)
        etTags = findViewById(R.id.etTags)
        chipGroupTags = findViewById(R.id.chipGroupTags)
        contentEditor = findViewById(R.id.contentEditor)
        btnSave = findViewById(R.id.btnSave)
        tvAutosave = findViewById(R.id.tvAutosave)
        tvSaveStatus = findViewById(R.id.tvSaveStatus)
        btnBold = findViewById(R.id.btnBold)
        btnItalic = findViewById(R.id.btnItalic)
        btnUnderline = findViewById(R.id.btnUnderline)
        btnStrikethrough = findViewById(R.id.btnStrikethrough)
        btnBullet = findViewById(R.id.btnBullet)
        btnAddImage = findViewById(R.id.btnAddImage)
        btnAddVideo = findViewById(R.id.btnAddVideo)

        // nhận media (multi-select) từ PhotosFragment nếu có - insert vào content editor
        intent.getStringArrayListExtra("uris")?.let { arr ->
            val uris = arr.map { Uri.parse(it) }
            uris.forEach { uri ->
                // URIs từ PhotosFragment thường là MediaStore URIs (content://media/...)
                // MediaStore URIs không cần persistable permission nếu app có READ_MEDIA_IMAGES/VIDEO permission
                // Chỉ URIs từ SAF (Storage Access Framework) mới cần persistable permission
                // Kiểm tra xem URI có phải từ SAF không (có chứa "documents" trong authority)
                val isSafUri = uri.authority?.contains("documents") == true
                if (isSafUri) {
                    try {
                        // Kiểm tra xem permission đã có chưa
                        val persistedUris = contentResolver.persistedUriPermissions
                        val hasPermission = persistedUris.any { it.uri == uri && it.isReadPermission }
                        
                        if (!hasPermission) {
                            try {
                                contentResolver.takePersistableUriPermission(
                                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                                )
                                android.util.Log.d("NoteEditor", "Granted persistable permission for SAF URI: $uri")
                            } catch (e: SecurityException) {
                                android.util.Log.w("NoteEditor", "Cannot take persistable permission for SAF URI: $uri", e)
                            }
                        }
                    } catch (e: Exception) {
                        android.util.Log.e("NoteEditor", "Error handling SAF URI permission: $uri", e)
                    }
                } else {
                    // MediaStore URI - không cần persistable permission
                    android.util.Log.d("NoteEditor", "MediaStore URI (no persistable permission needed): $uri")
                }
            }
            contentEditor.insertMedias(uris)
        }

        val dao = AppDatabase.get(this).noteDao()
        editingId = intent.getLongExtra("noteId", -1L).takeIf { it > 0 }
        
        // Thêm menu delete nếu đang edit note (không phải tạo mới)
        if (editingId != null) {
            toolbar.inflateMenu(R.menu.menu_note_editor)
            toolbar.setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    R.id.action_delete -> {
                        showDeleteConfirmDialog()
                        true
                    }
                    else -> false
                }
            }
        }
        if (editingId != null) {
            lifecycleScope.launch(Dispatchers.IO) {
                try {
                    val id = editingId!!
                    val note = dao.getById(id)
                    if (note != null) {
                        val medias = dao.mediaOf(id) // Returns List<String>
                        android.util.Log.d("NoteEditor", "Loading note $id - content length: ${note.content?.length ?: 0}, media URIs count: ${medias.size}")
                        android.util.Log.d("NoteEditor", "Content preview: ${note.content?.take(200)}")
                        android.util.Log.d("NoteEditor", "Media URIs from DB: $medias")
                        
                        withContext(Dispatchers.Main) {
                            // Request persistable URI permissions cho tất cả media URIs khi load lại
                            medias.forEach { uriString ->
                                try {
                                    val uri = Uri.parse(uriString)
                                    // Chỉ request persistable permission cho SAF URIs
                                    val isSafUri = uri.authority?.contains("documents") == true
                                    if (isSafUri) {
                                        val persistedUris = contentResolver.persistedUriPermissions
                                        val hasPermission = persistedUris.any { it.uri == uri && it.isReadPermission }
                                        if (!hasPermission) {
                                            try {
                                                contentResolver.takePersistableUriPermission(
                                                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                                                )
                                                android.util.Log.d("NoteEditor", "Granted persistable permission for SAF URI: $uriString")
                                            } catch (e: SecurityException) {
                                                android.util.Log.w("NoteEditor", "Cannot take persistable permission for SAF URI: $uriString", e)
                                            } catch (e: Exception) {
                                                android.util.Log.e("NoteEditor", "Error taking persistable permission for SAF URI: $uriString", e)
                                            }
                                        } else {
                                            android.util.Log.d("NoteEditor", "Persistable permission already exists for SAF URI: $uriString")
                                        }
                                    } else {
                                        android.util.Log.d("NoteEditor", "MediaStore URI (no persistable permission needed): $uriString")
                                    }
                                } catch (e: Exception) {
                                    android.util.Log.e("NoteEditor", "Error parsing URI: $uriString", e)
                                }
                            }
                            
                            etTitle.setText(note.title)
                            etTags.setText(note.tags ?: "")
                            // Load content với media vào content editor
                            try {
                                android.util.Log.d("NoteEditor", "Calling setContent() with content length: ${note.content?.length ?: 0}, media URIs: ${medias.size}")
                                contentEditor.setContent(note.content ?: "", medias)
                            } catch (e: Exception) {
                                android.util.Log.e("NoteEditor", "Error setting content", e)
                                // Fallback: chỉ set text nếu có lỗi
                                contentEditor.setContent(note.content ?: "", emptyList())
                            }
                        }
                    } else {
                        withContext(Dispatchers.Main) {
                            android.widget.Toast.makeText(
                                this@NoteEditorActivity,
                                "Note not found",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                            finish()
                        }
                    }
                } catch (e: Exception) {
                    android.util.Log.e("NoteEditor", "Error loading note", e)
                    withContext(Dispatchers.Main) {
                        android.widget.Toast.makeText(
                            this@NoteEditorActivity,
                            "Error loading note",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                        finish()
                    }
                }
            }
        }

        // rich-text actions với toggle
        btnBold.setOnClickListener { toggleBold() }
        btnItalic.setOnClickListener { toggleItalic() }
        btnUnderline.setOnClickListener { toggleUnderline() }
        btnStrikethrough.setOnClickListener { toggleStrikethrough() }
        btnBullet.setOnClickListener { applyBullet() }
        
        // Setup pre-formatting cho content editor
        setupPreFormatting()
        
        // Khởi tạo button states
        updateFormatButtonState(btnBold, isBoldSelected)
        updateFormatButtonState(btnItalic, isItalicSelected)
        updateFormatButtonState(btnUnderline, isUnderlineSelected)
        updateFormatButtonState(btnStrikethrough, isStrikethroughSelected)

        btnAddImage.setOnClickListener {
            pickImages.launch(arrayOf("image/*"))
        }
        btnAddVideo.setOnClickListener {
            pickVideos.launch(arrayOf("video/*"))
        }

        // autosave
        val watcher = object : TextWatcher {
            override fun afterTextChanged(s: Editable?) { triggerAutosave() }
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
        }
        etTitle.addTextChangedListener(watcher)
        
        // Content editor sẽ trigger autosave khi text thay đổi
        contentEditor.setOnContentChangeListener { 
            triggerAutosave()
            // Setup pre-formatting cho EditText mới
            setupPreFormattingForEditTexts()
        }
        
        // Setup text selection listener để hiển thị floating menu
        contentEditor.setOnTextSelectionListener { editText ->
            // KHÔNG tự động scroll khi text được chọn
            // Để người dùng tự scroll nếu cần, tránh scroll không mong muốn
            // Format toolbar đã fixed at bottom nên luôn hiển thị, không cần scroll đến nó
        }
        
        // Tags listener - update chips when tags change
        etTags.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                updateTagChips(s?.toString())
                triggerAutosave()
            }
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
        })
        
        // Handle Enter key in tags field - focus to content editor
        // Bắt cả KeyEvent (hardware keyboard) và EditorAction (IME soft keyboard)
        etTags.setOnKeyListener { _, keyCode, event ->
            if (keyCode == android.view.KeyEvent.KEYCODE_ENTER && event.action == android.view.KeyEvent.ACTION_DOWN) {
                // Focus vào EditText đầu tiên trong content editor
                focusToContentEditor()
                true // Consume the event
            } else {
                false
            }
        }
        
        // Bắt IME action (khi nhấn Enter trên soft keyboard)
        etTags.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_NEXT || 
                actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE ||
                actionId == android.view.inputmethod.EditorInfo.IME_ACTION_GO) {
                // Focus vào EditText đầu tiên trong content editor
                focusToContentEditor()
                true // Consume the event
            } else {
                false
            }
        }

        btnSave.setOnClickListener { lifecycleScope.launch { saveNow() } }
        tvSaveStatus.text = "Đã lưu"
    }
    
    private fun showDeleteConfirmDialog() {
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Xóa note")
            .setMessage("Bạn có chắc chắn muốn xóa note này? Hành động này không thể hoàn tác.")
            .setPositiveButton("Xóa") { _, _ ->
                lifecycleScope.launch {
                    deleteNote()
                }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }
    
    private suspend fun deleteNote() = withContext(Dispatchers.IO) {
        val id = editingId ?: return@withContext
        val dao = AppDatabase.get(this@NoteEditorActivity).noteDao()
        val collectionDao = AppDatabase.get(this@NoteEditorActivity).collectionDao()
        // Lấy note để xóa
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
        withContext(Dispatchers.Main) {
            android.widget.Toast.makeText(
                this@NoteEditorActivity,
                "Đã xóa note",
                android.widget.Toast.LENGTH_SHORT
            ).show()
            finish()
        }
    }

    private fun toggleBold() {
        val focusedView = contentEditor.findFocus()
        if (focusedView is EditText) {
            val start = focusedView.selectionStart.coerceAtLeast(0)
            val end = focusedView.selectionEnd.coerceAtLeast(0)
            if (end > start) {
                // Kiểm tra xem text đã có bold format chưa
                val hasBold = hasStyleInSelection(focusedView, StyleSpan::class.java, start, end) { span ->
                    (span as? StyleSpan)?.style == android.graphics.Typeface.BOLD || 
                    (span as? StyleSpan)?.style == (android.graphics.Typeface.BOLD or android.graphics.Typeface.ITALIC)
                }
                // Toggle state dựa trên format hiện tại của text
                isBoldSelected = !hasBold
                updateFormatButtonState(btnBold, isBoldSelected)
                // Apply hoặc remove style
                applyOrRemoveStyleToSelection(focusedView, StyleSpan(android.graphics.Typeface.BOLD), start, end, isBoldSelected)
            } else {
                // Không có selection, chỉ toggle state cho pre-formatting
                isBoldSelected = !isBoldSelected
                updateFormatButtonState(btnBold, isBoldSelected)
            }
        }
    }
    
    private fun toggleItalic() {
        val focusedView = contentEditor.findFocus()
        if (focusedView is EditText) {
            val start = focusedView.selectionStart.coerceAtLeast(0)
            val end = focusedView.selectionEnd.coerceAtLeast(0)
            if (end > start) {
                // Kiểm tra xem text đã có italic format chưa
                val hasItalic = hasStyleInSelection(focusedView, StyleSpan::class.java, start, end) { span ->
                    (span as? StyleSpan)?.style == android.graphics.Typeface.ITALIC
                }
                // Toggle state dựa trên format hiện tại của text
                isItalicSelected = !hasItalic
                updateFormatButtonState(btnItalic, isItalicSelected)
                // Apply hoặc remove style
                applyOrRemoveStyleToSelection(focusedView, StyleSpan(android.graphics.Typeface.ITALIC), start, end, isItalicSelected)
            } else {
                // Không có selection, chỉ toggle state cho pre-formatting
                isItalicSelected = !isItalicSelected
                updateFormatButtonState(btnItalic, isItalicSelected)
            }
        }
    }
    
    private fun toggleUnderline() {
        val focusedView = contentEditor.findFocus()
        if (focusedView is EditText) {
            val start = focusedView.selectionStart.coerceAtLeast(0)
            val end = focusedView.selectionEnd.coerceAtLeast(0)
            if (end > start) {
                // Kiểm tra xem text đã có underline format chưa
                val hasUnderline = hasStyleInSelection(focusedView, UnderlineSpan::class.java, start, end)
                // Toggle state dựa trên format hiện tại của text
                isUnderlineSelected = !hasUnderline
                updateFormatButtonState(btnUnderline, isUnderlineSelected)
                // Apply hoặc remove style
                applyOrRemoveStyleToSelection(focusedView, UnderlineSpan(), start, end, isUnderlineSelected)
            } else {
                // Không có selection, chỉ toggle state cho pre-formatting
                isUnderlineSelected = !isUnderlineSelected
                updateFormatButtonState(btnUnderline, isUnderlineSelected)
            }
        }
    }
    
    private fun toggleStrikethrough() {
        val focusedView = contentEditor.findFocus()
        if (focusedView is EditText) {
            val start = focusedView.selectionStart.coerceAtLeast(0)
            val end = focusedView.selectionEnd.coerceAtLeast(0)
            if (end > start) {
                // Kiểm tra xem text đã có strikethrough format chưa
                val hasStrikethrough = hasStyleInSelection(focusedView, StrikethroughSpan::class.java, start, end)
                // Toggle state dựa trên format hiện tại của text
                isStrikethroughSelected = !hasStrikethrough
                updateFormatButtonState(btnStrikethrough, isStrikethroughSelected)
                // Apply hoặc remove style
                applyOrRemoveStyleToSelection(focusedView, StrikethroughSpan(), start, end, isStrikethroughSelected)
            } else {
                // Không có selection, chỉ toggle state cho pre-formatting
                isStrikethroughSelected = !isStrikethroughSelected
                updateFormatButtonState(btnStrikethrough, isStrikethroughSelected)
            }
        }
    }
    
    private fun updateFormatButtonState(button: ImageButton, isSelected: Boolean) {
        if (isSelected) {
            button.setColorFilter(getColor(R.color.button_dark_brown))
            button.alpha = 1.0f
            button.setBackgroundResource(R.drawable.bg_format_button_selected)
        } else {
            val colorOnSurface = androidx.core.content.ContextCompat.getColor(this, android.R.color.black)
            button.setColorFilter(colorOnSurface)
            button.alpha = 0.6f
            button.background = null
        }
    }
    
    private fun applyStyleToSelection(editText: EditText, span: Any, start: Int, end: Int) {
        val ssb = SpannableStringBuilder(editText.text)
        ssb.setSpan(span, start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        editText.text = ssb
        // Restore selection
        editText.setSelection(start, end)
    }
    
    /**
     * Kiểm tra xem selection có chứa style cụ thể không
     */
    private fun hasStyleInSelection(
        editText: EditText, 
        spanClass: Class<*>, 
        start: Int, 
        end: Int,
        predicate: ((Any) -> Boolean)? = null
    ): Boolean {
        val text = editText.text
        if (text !is Spannable) return false
        
        val spans = text.getSpans(start, end, spanClass)
        if (spans.isEmpty()) return false
        
        // Nếu có predicate, kiểm tra thêm điều kiện
        if (predicate != null) {
            return spans.any { span ->
                val spanStart = text.getSpanStart(span)
                val spanEnd = text.getSpanEnd(span)
                // Kiểm tra span có overlap với selection không
                spanStart < end && spanEnd > start && predicate(span)
            }
        }
        
        // Kiểm tra xem có span nào overlap với selection không
        return spans.any { span ->
            val spanStart = text.getSpanStart(span)
            val spanEnd = text.getSpanEnd(span)
            spanStart < end && spanEnd > start
        }
    }
    
    /**
     * Apply hoặc remove style tùy theo shouldApply
     */
    private fun applyOrRemoveStyleToSelection(
        editText: EditText, 
        span: Any, 
        start: Int, 
        end: Int,
        shouldApply: Boolean
    ) {
        val ssb = SpannableStringBuilder(editText.text)
        
        if (shouldApply) {
            // Apply style
            ssb.setSpan(span, start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        } else {
            // Remove style - tìm và xóa tất cả spans cùng loại trong selection
            val spanClass = span.javaClass
            val existingSpans = ssb.getSpans(start, end, spanClass)
            existingSpans.forEach { existingSpan ->
                val spanStart = ssb.getSpanStart(existingSpan)
                val spanEnd = ssb.getSpanEnd(existingSpan)
                
                // Kiểm tra xem span có overlap với selection không
                if (spanStart < end && spanEnd > start) {
                    // Xóa span cũ
                    ssb.removeSpan(existingSpan)
                    
                    // Nếu span không hoàn toàn nằm trong selection, tạo lại phần còn lại
                    if (spanStart < start) {
                        // Có phần trước selection, tạo lại span cho phần đó
                        val newSpan = createSpanOfSameType(span)
                        ssb.setSpan(newSpan, spanStart, start, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                    if (spanEnd > end) {
                        // Có phần sau selection, tạo lại span cho phần đó
                        val newSpan = createSpanOfSameType(span)
                        ssb.setSpan(newSpan, end, spanEnd, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                }
            }
        }
        
        editText.text = ssb
        // Restore selection
        editText.setSelection(start, end)
    }
    
    /**
     * Tạo span mới cùng loại với span cho trước
     */
    private fun createSpanOfSameType(span: Any): Any {
        return when (span) {
            is StyleSpan -> StyleSpan(span.style)
            is UnderlineSpan -> UnderlineSpan()
            is StrikethroughSpan -> StrikethroughSpan()
            else -> span
        }
    }
    
    private fun setupPreFormatting() {
        setupPreFormattingForEditTexts()
    }
    
    private val preFormatWatchers = mutableMapOf<EditText, TextWatcher>()
    
    private fun setupPreFormattingForEditTexts() {
        contentEditor.children.forEach { view ->
            if (view is EditText && !preFormatWatchers.containsKey(view)) {
                val watcher = object : TextWatcher {
                    private var lastLength = view.text.length
                    
                    override fun afterTextChanged(s: Editable?) {
                        val currentLength = s?.length ?: 0
                        if (currentLength > lastLength && view.hasFocus()) {
                            // Text mới được thêm vào
                            val cursorPos = view.selectionStart
                            val newTextStart = lastLength
                            val newTextEnd = cursorPos
                            
                            if (newTextEnd > newTextStart) {
                                // Áp dụng format cho text mới
                                val spans = mutableListOf<Any>()
                                if (isBoldSelected) {
                                    spans.add(StyleSpan(android.graphics.Typeface.BOLD))
                                }
                                if (isItalicSelected) {
                                    spans.add(StyleSpan(android.graphics.Typeface.ITALIC))
                                }
                                if (isUnderlineSelected) {
                                    spans.add(UnderlineSpan())
                                }
                                if (isStrikethroughSelected) {
                                    spans.add(StrikethroughSpan())
                                }
                                
                                spans.forEach { span ->
                                    s?.setSpan(span, newTextStart, newTextEnd, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                                }
                            }
                        }
                        lastLength = currentLength
                    }
                    
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                }
                view.addTextChangedListener(watcher)
                preFormatWatchers[view] = watcher
            }
        }
    }

    private fun applyBullet() {
        val focusedView = contentEditor.findFocus()
        if (focusedView is EditText) {
            val selStart = focusedView.selectionStart
            val lineStart = focusedView.text?.lastIndexOf('\n', selStart - 1)?.plus(1) ?: 0
            focusedView.text?.insert(lineStart, "\u2022 ")
        }
    }

    private fun updateTagChips(tagsText: String?) {
        chipGroupTags.removeAllViews()
        if (tagsText.isNullOrBlank()) return
        
        val tags = tagsText.replace("#", "")
            .split(',', ' ')
            .map { it.trim() }
            .filter { it.isNotBlank() }
        
        tags.forEach { tag ->
            val chip = com.google.android.material.chip.Chip(this).apply {
                text = "#$tag"
                isClickable = false
                isCheckable = false
                // Khớp với chip ở note screen: light beige background, dark brown text
                setChipBackgroundColorResource(R.color.hashtag_bg)
                setTextColor(getColor(R.color.text_dark_brown))
                chipCornerRadius = 12f.toDp()
                chipStartPadding = 6f.toDp()
                chipEndPadding = 6f.toDp()
                chipMinHeight = 20f.toDp()
                textSize = 11f
                // Set padding để giảm khoảng cách dọc
                val paddingH = 6f.toDp().toInt()
                val paddingV = 1f.toDp().toInt()
                setPadding(paddingH, paddingV, paddingH, paddingV)
            }
            chipGroupTags.addView(chip)
        }
    }
    
    private fun Float.toDp(): Float {
        return this * resources.displayMetrics.density
    }
    
    /**
     * Focus vào EditText đầu tiên trong content editor (hoặc tạo mới nếu chưa có)
     */
    private fun focusToContentEditor() {
        // Gọi method public của ContentEditorView để focus vào EditText đầu tiên
        contentEditor.focusToFirstEditText()
        
        // Scroll đến content editor để đảm bảo nó visible
        contentEditor.post {
            // Tìm EditText đầu tiên sau khi đã được tạo/focus
            val firstEditText = contentEditor.children.firstOrNull { it is EditText } as? EditText
            firstEditText?.let {
                // Tìm NestedScrollView để scroll đến vị trí của EditText
                var scrollView: androidx.core.widget.NestedScrollView? = null
                val root = window.decorView.rootView
                fun findNestedScrollView(view: android.view.View): androidx.core.widget.NestedScrollView? {
                    if (view is androidx.core.widget.NestedScrollView) return view
                    if (view is ViewGroup) {
                        for (i in 0 until view.childCount) {
                            findNestedScrollView(view.getChildAt(i))?.let { return it }
                        }
                    }
                    return null
                }
                scrollView = findNestedScrollView(root)
                scrollView?.post {
                    val location = IntArray(2)
                    it.getLocationOnScreen(location)
                    val scrollY = location[1] - 200 // Offset để không bị che bởi toolbar
                    scrollView?.smoothScrollTo(0, scrollY.coerceAtLeast(0))
                }
            }
        }
    }
    
    private fun triggerAutosave() {
        tvSaveStatus.text = "Đang lưu..."
        // Cancel job cũ (nếu đang delay, sẽ cancel. Nếu đang save, sẽ tiếp tục save)
        autosaveJob?.cancel()
        autosaveJob = lifecycleScope.launch {
            delay(800) // debounce
            saveNow()
        }
    }
    
    /**
     * Lưu ngay lập tức (không delay) - được gọi khi activity stop
     */
    private suspend fun saveImmediately() {
        // Cancel autosave job hiện tại (nếu đang delay)
        autosaveJob?.cancel()
        
        // Đợi một chút để job cũ có thể hoàn thành (nếu đang save)
        // Nhưng không đợi quá lâu để tránh block quá lâu
        autosaveJob?.let { job ->
            if (job.isActive) {
                try {
                    withTimeout(1000) {
                        job.join()
                    }
                    // Job đã hoàn thành, không cần lưu lại
                    android.util.Log.d("NoteEditor", "saveImmediately() - autosave job completed, skipping save")
                    return
                } catch (e: TimeoutCancellationException) {
                    // Timeout, cancel job và lưu ngay
                    job.cancel()
                    android.util.Log.d("NoteEditor", "saveImmediately() - autosave job timeout, saving now")
                } catch (e: CancellationException) {
                    // Job bị cancel, lưu ngay
                    android.util.Log.d("NoteEditor", "saveImmediately() - autosave job cancelled, saving now")
                } catch (e: Exception) {
                    // Lỗi khác, lưu ngay
                    android.util.Log.w("NoteEditor", "saveImmediately() - error waiting for job, saving now", e)
                }
            }
        }
        
        // Lưu ngay lập tức (với mutex để tránh race condition)
        saveNow()
    }
    
    private var isSaving = false
    
    override fun onStop() {
        super.onStop()
        // Lưu khi activity bị stop (không block main thread)
        // onStop() được gọi sau onPause() và trước onDestroy()
        // Chỉ lưu nếu activity không đang finish (tránh lưu không cần thiết)
        if (!isFinishing && ::contentEditor.isInitialized && ::etTitle.isInitialized && !isSaving) {
            android.util.Log.d("NoteEditor", "onStop() - saving immediately")
            // Sử dụng lifecycleScope để lưu (sẽ tự động cancel nếu activity destroy)
            lifecycleScope.launch {
                try {
                    isSaving = true
                    saveImmediately()
                    android.util.Log.d("NoteEditor", "onStop() - save completed")
                } catch (e: Exception) {
                    android.util.Log.e("NoteEditor", "Error saving on stop", e)
                } finally {
                    isSaving = false
                }
            }
        }
    }

    private suspend fun saveNow() = saveMutex.withLock {
        withContext(Dispatchers.IO) {
            try {
                android.util.Log.d("NoteEditor", "saveNow() started")
                val dao = AppDatabase.get(this@NoteEditorActivity).noteDao()
                
                // Lấy data từ main thread
                val data = withContext(Dispatchers.Main) {
                    val titleValue = etTitle.text.toString()
                    val tagsValue = etTags.text.toString().ifBlank { null }
                    val contentValue = contentEditor.getContent()
                    val mediaUrisValue = contentEditor.getMediaUris()
                    val coverValue = contentEditor.getFirstMediaUri()?.toString()
                    
                    android.util.Log.d("NoteEditor", "Data collected - title: '$titleValue', content length: ${contentValue.length}, media count: ${mediaUrisValue.size}")
                    android.util.Log.d("NoteEditor", "Content preview: ${contentValue.take(200)}")
                    android.util.Log.d("NoteEditor", "Media URIs: ${mediaUrisValue.map { it.toString() }}")
                    
                    DataHolder(titleValue, tagsValue, contentValue, mediaUrisValue, coverValue)
                }
                val title = data.title
                val tags = data.tags
                val content = data.content
                val mediaUris = data.mediaUris
                val cover = data.cover
                
                val now = System.currentTimeMillis()

                if (editingId == null) {
                    // Tạo mới note - chỉ tạo nếu có nội dung (title, content, hoặc media)
                    if (title.isNotBlank() || content.isNotBlank() || mediaUris.isNotEmpty()) {
                        val id = dao.insert(
                            Note(title = title, content = content, tags = tags,
                                coverUri = cover, createdAt = now, updatedAt = now)
                        )
                        editingId = id
                        if (mediaUris.isNotEmpty()) {
                            val mediaList = mediaUris.map { uri -> NoteMedia(id, uri.toString()) }
                            dao.insertMedias(mediaList)
                            android.util.Log.d("NoteEditor", "Saved ${mediaList.size} media URIs to DB for new note $id")
                            mediaList.forEachIndexed { idx, media ->
                                android.util.Log.d("NoteEditor", "  Media $idx: ${media.uriString}")
                            }
                        }
                        val markersCount = content.split("[MEDIA:").size - 1
                        android.util.Log.d("NoteEditor", "Note created with id: $id, title: '$title', content length: ${content.length}, markers count: $markersCount")
                    } else {
                        android.util.Log.d("NoteEditor", "Skip saving empty note")
                        return@withContext
                    }
                } else {
                    // Update note - giữ nguyên createdAt
                    val id = editingId!!
                    val existingNote = dao.getById(id)
                    if (existingNote != null) {
                        // Log để so sánh content cũ và mới
                        android.util.Log.d("NoteEditor", "Updating note $id - old content length: ${existingNote.content?.length ?: 0}, new content length: ${content.length}")
                        
                        val oldCoverUri = existingNote.coverUri
                        val newCoverUri = cover
                        
                        dao.update(
                            Note(id = id, title = title, content = content, tags = tags,
                                coverUri = cover, createdAt = existingNote.createdAt, updatedAt = now)
                        )
                        dao.clearMedias(id)
                        if (mediaUris.isNotEmpty()) {
                            val mediaList = mediaUris.map { uri -> 
                                NoteMedia(id, uri.toString())
                            }
                            dao.insertMedias(mediaList)
                            android.util.Log.d("NoteEditor", "Saved ${mediaList.size} media URIs to DB for note $id")
                            mediaList.forEachIndexed { idx, media ->
                                android.util.Log.d("NoteEditor", "  Media $idx: ${media.uriString}")
                            }
                        } else {
                            android.util.Log.d("NoteEditor", "No media URIs to save for note $id")
                        }
                        
                        // Nếu coverUri thay đổi, cập nhật collection_media để note không bị mất khỏi collection
                        val collectionDao = AppDatabase.get(this@NoteEditorActivity).collectionDao()
                        
                        // Tìm tất cả collections chứa note này (sử dụng noteId để chính xác)
                        val collections = collectionDao.getCollectionsByNoteId(id)
                        
                        if (collections.isNotEmpty() && oldCoverUri != newCoverUri) {
                            android.util.Log.d("NoteEditor", "Note $id coverUri changed from '$oldCoverUri' to '$newCoverUri', updating ${collections.size} collections")
                            
                            // Cập nhật mediaUri trong collection_media từ coverUri cũ sang coverUri mới
                            for (collection in collections) {
                                // Cập nhật mediaUri cho record có noteId = id
                                // Tìm record trong collection_media có noteId = id
                                val existingMedia = collectionDao.getMediaByCollection(collection.id)
                                val noteMedia = existingMedia.find { it.noteId == id }
                                
                                if (noteMedia != null) {
                                    // Cập nhật mediaUri (giữ nguyên noteId)
                                    // Xóa record cũ và tạo record mới với mediaUri mới
                                    collectionDao.removeNoteFromCollection(collection.id, id, oldCoverUri ?: "")
                                    
                                    // Thêm lại với mediaUri mới (nếu có)
                                    if (!newCoverUri.isNullOrBlank()) {
                                        val updatedMedia = com.example.mindgallery.data.collections.CollectionMedia(
                                            collectionId = collection.id,
                                            mediaUri = newCoverUri,
                                            noteId = id
                                        )
                                        collectionDao.insertMedia(updatedMedia)
                                        android.util.Log.d("NoteEditor", "Updated collection_media for collection ${collection.id}: $oldCoverUri -> $newCoverUri")
                                    } else {
                                        // Note không còn coverUri, nhưng vẫn giữ trong collection (với noteId)
                                        // Thêm lại với mediaUri rỗng
                                        val updatedMedia = com.example.mindgallery.data.collections.CollectionMedia(
                                            collectionId = collection.id,
                                            mediaUri = "",
                                            noteId = id
                                        )
                                        collectionDao.insertMedia(updatedMedia)
                                        android.util.Log.d("NoteEditor", "Note $id no longer has coverUri, updated collection_media with empty mediaUri")
                                    }
                                }
                                
                                // Cập nhật collection cover nếu coverUri cũ là cover của collection
                                if (collection.coverUri == oldCoverUri) {
                                    // Nếu có coverUri mới, dùng nó; nếu không, tìm coverUri của note mới nhất trong collection
                                    val newCollectionCover = if (!newCoverUri.isNullOrBlank()) {
                                        newCoverUri
                                    } else {
                                        // Note không còn coverUri, tìm coverUri của note khác trong collection
                                        collectionDao.getLatestNoteCoverUri(collection.id, excludeNoteId = id)
                                    }
                                    if (newCollectionCover != collection.coverUri) {
                                        collectionDao.update(collection.copy(coverUri = newCollectionCover))
                                        android.util.Log.d("NoteEditor", "Updated collection cover for collection ${collection.id}: $oldCoverUri -> ${newCollectionCover ?: "null"}")
                                    }
                                }
                            }
                        }
                        
                        // Verify sau khi update
                        val updatedNote = dao.getById(id)
                        android.util.Log.d("NoteEditor", "Note updated: $id, verified content length: ${updatedNote?.content?.length ?: 0}")
                    } else {
                        android.util.Log.w("NoteEditor", "Note not found: $id")
                    }
                }
                withContext(Dispatchers.Main) {
                    tvSaveStatus.text = "Đã lưu"
                }
                android.util.Log.d("NoteEditor", "saveNow() completed successfully")
            } catch (e: Exception) {
                android.util.Log.e("NoteEditor", "Error in saveNow", e)
                withContext(Dispatchers.Main) {
                    tvSaveStatus.text = "Lỗi lưu"
                }
                throw e // Re-throw để onPause có thể catch
            }
        }
    }
    
    // Helper class để return multiple values
    private data class DataHolder(
        val title: String,
        val tags: String?,
        val content: String,
        val mediaUris: List<Uri>,
        val cover: String?
    )

    // Không cần onDestroy() để cancel scope vì lifecycleScope tự động cancel khi activity destroy
}
