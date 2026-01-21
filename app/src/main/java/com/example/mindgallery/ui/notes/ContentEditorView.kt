package com.example.mindgallery.ui.notes

import android.content.Context
import android.net.Uri
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.core.view.children
import coil.decode.VideoFrameDecoder
import coil.load
import coil.request.videoFrameMillis
import com.example.mindgallery.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Custom editor giống Notion: có thể chèn ảnh/video inline vào content
 */
class ContentEditorView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    // Map để lưu URI của media theo vị trí trong content
    private val mediaUris = mutableMapOf<Int, Uri>()
    private val mediaTypes = mutableMapOf<Int, Boolean>() // true = video, false = image
    private var nextMediaId = 0
    // Track thứ tự thêm vào để lấy media đầu tiên làm cover
    private val mediaInsertOrder = mutableListOf<Int>() // Danh sách mediaId theo thứ tự thêm vào

    init {
        orientation = VERTICAL
        setPadding(0, 8.dp, 0, 16.dp)
    }

    private var onContentChangeListener: (() -> Unit)? = null
    private var onTextSelectionListener: ((EditText) -> Unit)? = null
    
    /**
     * Insert media (image/video) vào vị trí hiện tại (ngay tại con trỏ như Notion)
     */
    fun insertMedia(uri: Uri, isVideo: Boolean = false) {
        // Request persistable URI permission ngay khi insert media
        try {
            context.contentResolver.takePersistableUriPermission(
                uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (e: SecurityException) {
            android.util.Log.w("ContentEditor", "Cannot take persistable permission for $uri", e)
        } catch (e: Exception) {
            android.util.Log.e("ContentEditor", "Error taking persistable permission for $uri", e)
        }
        
        val mediaId = nextMediaId++
        val mediaView = createMediaView(uri, isVideo, mediaId)
        
        // Xóa hint "Type something..." từ EditText đầu tiên nếu đây là media đầu tiên
        if (childCount == 0 || (childCount == 1 && getChildAt(0) is EditText)) {
            val firstEditText = children.firstOrNull { it is EditText } as? EditText
            firstEditText?.hint = null
        }
        
        // Tìm EditText đang focus
        val focusedView = findFocus()
        var textAfterCursor: android.text.SpannableStringBuilder? = null
        val insertIndex = if (focusedView is EditText) {
            val index = indexOfChild(focusedView)
            if (index >= 0) {
                val editText = focusedView as EditText
                val cursorPos = editText.selectionStart.coerceAtLeast(0)
                
                // Lấy SpannableString để preserve formatting (không dùng toString())
                val editable = editText.text as? android.text.Editable
                val textLength = editable?.length ?: 0
                
                if (cursorPos < textLength && editable != null) {
                    // Chia SpannableString thành 2 phần: trước và sau con trỏ (giữ nguyên spans)
                    // Sử dụng SpannableStringBuilder với copy constructor để preserve spans
                    val textBefore = android.text.SpannableStringBuilder(editable.subSequence(0, cursorPos))
                    textAfterCursor = android.text.SpannableStringBuilder(editable.subSequence(cursorPos, textLength))
                    
                    // Cập nhật EditText hiện tại với text trước con trỏ (preserve formatting)
                    editText.setText(textBefore, android.widget.TextView.BufferType.SPANNABLE)
                    editText.setSelection(textBefore.length)
                } else {
                    // Cursor ở cuối, không có text sau cursor
                    // Không cần làm gì, giữ nguyên EditText
                }
                
                // Insert media ngay sau EditText hiện tại
                index + 1
            } else {
                childCount
            }
        } else {
            // Không có focus, tìm EditText cuối cùng hoặc tạo mới
            if (childCount > 0) {
                val lastChild = getChildAt(childCount - 1)
                if (lastChild is EditText) {
                    childCount // Insert sau EditText cuối
                } else {
                    // Child cuối là media, tạo EditText trước rồi insert media sau
                    val editTextBefore = createEditText()
                    addEditTextListener(editTextBefore)
                    addView(editTextBefore, childCount)
                    childCount // Insert media sau EditText vừa tạo
                }
            } else {
                // Không có child nào, tạo EditText trước
                val editTextBefore = createEditText()
                addEditTextListener(editTextBefore)
                addView(editTextBefore, 0)
                1 // Insert media sau EditText
            }
        }
        
        addView(mediaView, insertIndex)
        mediaUris[mediaId] = uri
        mediaTypes[mediaId] = isVideo
        // Track thứ tự thêm vào
        mediaInsertOrder.add(mediaId)
        
        // Tạo EditText mới sau media với text sau con trỏ (nếu có) - preserve formatting
        val newEditText = createEditText()
        if (textAfterCursor != null && textAfterCursor.isNotBlank()) {
            // Set SpannableString để preserve formatting
            newEditText.setText(textAfterCursor, android.widget.TextView.BufferType.SPANNABLE)
        }
        addEditTextListener(newEditText)
        addView(newEditText, insertIndex + 1)
        newEditText.requestFocus()
        // Di chuyển con trỏ đến đầu EditText mới
        newEditText.setSelection(0)
        
        onContentChangeListener?.invoke()
    }

    /**
     * Insert media từ URIs list (từ multi-select)
     */
    fun insertMedias(uris: List<Uri>) {
        uris.forEach { uri ->
            // Kiểm tra loại URI và request persistable permission nếu cần
            val authority = uri.authority ?: ""
            val isMediaDocumentsProvider = authority.contains("media.documents")
            val isSafUri = authority.contains("documents") || uri.toString().contains("/documents/")
            val needsPersistablePermission = isMediaDocumentsProvider || isSafUri
            
            if (needsPersistablePermission) {
                try {
                    // Kiểm tra xem permission đã có chưa
                    val persistedUris = context.contentResolver.persistedUriPermissions
                    val hasPermission = persistedUris.any { it.uri == uri && it.isReadPermission }
                    
                    if (!hasPermission) {
                        try {
                            context.contentResolver.takePersistableUriPermission(
                                uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                            )
                            android.util.Log.d("ContentEditor", "Granted persistable permission for URI: $uri")
                        } catch (e: SecurityException) {
                            android.util.Log.w("ContentEditor", "Cannot take persistable permission for URI: $uri", e)
                        } catch (e: Exception) {
                            android.util.Log.e("ContentEditor", "Error taking persistable permission for URI: $uri", e)
                        }
                    } else {
                        android.util.Log.d("ContentEditor", "Persistable permission already exists for URI: $uri")
                    }
                } catch (e: Exception) {
                    android.util.Log.e("ContentEditor", "Error handling URI permission: $uri", e)
                }
            } else {
                // MediaStore URI - không cần persistable permission nếu có READ_MEDIA permission
                android.util.Log.d("ContentEditor", "MediaStore URI (no persistable permission needed): $uri")
            }
            
            val isVideo = context.contentResolver.getType(uri)?.startsWith("video") == true
            insertMedia(uri, isVideo)
        }
    }

    /**
     * Tạo view cho media (image hoặc video)
     */
    private fun createMediaView(uri: Uri, isVideo: Boolean, mediaId: Int): View {
        val container = FrameLayout(context).apply {
            layoutParams = LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 8.dp, 0, 8.dp)
            }
            tag = mediaId // Lưu mediaId vào tag để dễ tìm lại
        }

        if (isVideo) {
            // Video thumbnail với play button overlay
            val thumbnailView = ImageView(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    (200 * resources.displayMetrics.density).toInt()
                )
                scaleType = ImageView.ScaleType.CENTER_CROP
                // Load video thumbnail bằng Coil
                load(uri) {
                    decoderFactory { result, options, _ ->
                        coil.decode.VideoFrameDecoder(result.source, options)
                    }
                    videoFrameMillis(1000)
                    crossfade(true)
                    placeholder(R.drawable.ic_image_placeholder)
                    error(R.drawable.ic_image_placeholder)
                }
            }
            container.addView(thumbnailView)
            
            // Play button overlay
            val playButton = ImageButton(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    (64 * resources.displayMetrics.density).toInt(),
                    (64 * resources.displayMetrics.density).toInt()
                ).apply {
                    gravity = android.view.Gravity.CENTER
                }
                setImageResource(android.R.drawable.ic_media_play)
                background = null
                setColorFilter(context.getColor(R.color.background_beige))
                setPadding(12.dp, 12.dp, 12.dp, 12.dp)
                setOnClickListener {
                    // Mở video player trong ViewerActivity
                    val intent = android.content.Intent(context, com.example.mindgallery.viewer.ViewerActivity::class.java).apply {
                        putExtra("uri", uri.toString())
                        putExtra("type", "video")
                    }
                    context.startActivity(intent)
                }
            }
            container.addView(playButton)
        } else {
            // Image view
            val imageView = ImageView(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                adjustViewBounds = true
                scaleType = ImageView.ScaleType.CENTER_CROP
                load(uri) {
                    crossfade(true)
                    placeholder(R.drawable.ic_image_placeholder)
                    error(R.drawable.ic_image_placeholder)
                }
            }
            container.addView(imageView)
        }

        // Nút X để xóa - đảm bảo hiển thị trên cùng và clickable
        val btnRemove = ImageButton(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                (40 * resources.displayMetrics.density).toInt(),
                (40 * resources.displayMetrics.density).toInt()
            ).apply {
                gravity = android.view.Gravity.TOP or android.view.Gravity.END
                setMargins(8.dp, 8.dp, 8.dp, 0)
            }
            setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
            // Thêm background tròn để dễ nhìn và click
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(android.graphics.Color.parseColor("#80000000")) // Nửa trong suốt đen
            }
            setColorFilter(android.graphics.Color.WHITE)
            setPadding(8.dp, 8.dp, 8.dp, 8.dp)
            elevation = 8f * resources.displayMetrics.density // Đảm bảo nút X ở trên cùng
            isClickable = true
            isFocusable = true
            setOnClickListener {
                removeMediaView(container, mediaId)
            }
        }
        // Thêm nút X vào cuối cùng để đảm bảo nó ở trên cùng (z-order)
        container.addView(btnRemove)

        return container
    }

    private fun removeMediaView(view: View, mediaId: Int) {
        // Đảm bảo view vẫn còn trong parent trước khi xóa
        if (view.parent == null) return
        val mediaIndex = indexOfChild(view)
        // Nếu không tìm thấy view trong children, return
        if (mediaIndex < 0) return
        val isFirstItem = mediaIndex == 0
        
        // Lưu thông tin về views xung quanh trước khi xóa
        val prevView = if (mediaIndex > 0) getChildAt(mediaIndex - 1) else null
        val nextView = if (mediaIndex < childCount - 1) getChildAt(mediaIndex + 1) else null
        
        // Xóa media
        mediaUris.remove(mediaId)
        mediaTypes.remove(mediaId)
        mediaInsertOrder.remove(mediaId) // Xóa khỏi danh sách thứ tự
        removeView(view)
        
        // Xử lý trường hợp đặc biệt khi media ở đầu
        if (isFirstItem) {
            // Nếu media ở đầu và không có EditText nào sau đó, tạo EditText mới ở đầu
            if (nextView !is EditText) {
                val newEditText = createEditText()
                // Nếu không có content nào, thêm hint
                if (childCount == 0) {
                    newEditText.hint = "Type something..."
                }
                addEditTextListener(newEditText)
                addView(newEditText, 0)
                // Focus vào EditText mới
                post {
                    newEditText.requestFocus()
                }
            } else {
                // Có EditText sau media, focus vào đó
                val nextEditText = nextView as EditText
                post {
                    nextEditText.requestFocus()
                    nextEditText.setSelection(0)
                }
            }
        } else {
            // Media không ở đầu, kiểm tra xem có EditText trước và sau không
            // Nếu không có EditText nào, tạo mới
            if (prevView !is EditText && nextView !is EditText) {
                val newEditText = createEditText()
                addEditTextListener(newEditText)
                // Insert sau view trước đó (media đã bị xóa nên index giảm đi 1)
                addView(newEditText, mediaIndex)
                post {
                    newEditText.requestFocus()
                }
            } else {
                // Focus vào EditText gần nhất
                val targetEditText = (nextView as? EditText) ?: (prevView as? EditText)
                targetEditText?.let {
                    post {
                        it.requestFocus()
                        if (it == nextView) {
                            it.setSelection(0)
                        } else {
                            it.setSelection(it.text.length)
                        }
                    }
                }
            }
        }
        
        onContentChangeListener?.invoke()
    }

    /**
     * Focus vào EditText đầu tiên trong content editor (hoặc tạo mới nếu chưa có)
     * Method này được gọi từ bên ngoài (ví dụ: từ NoteEditorActivity khi nhấn Enter trong tags field)
     */
    fun focusToFirstEditText() {
        // Tìm EditText đầu tiên
        val firstEditText = children.firstOrNull { it is EditText } as? EditText
        
        if (firstEditText != null) {
            // Đã có EditText, focus vào đó
            post {
                firstEditText.requestFocus()
                // Di chuyển con trỏ đến cuối text nếu có, hoặc đến đầu nếu rỗng
                if (firstEditText.text.isBlank()) {
                    firstEditText.setSelection(0)
                } else {
                    firstEditText.setSelection(firstEditText.text.length)
                }
            }
        } else {
            // Chưa có EditText, tạo mới
            val newEditText = createEditText()
            newEditText.hint = "Type something..."
            addEditTextListener(newEditText)
            addView(newEditText, 0)
            post {
                newEditText.requestFocus()
                newEditText.setSelection(0)
            }
        }
    }
    
    /**
     * Tạo EditText mới
     */
    private fun createEditText(): EditText {
        return SelectableEditText(context).apply {
            layoutParams = LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 4.dp, 0, 4.dp)
            }
            // Không set hint mặc định - sẽ set sau nếu là EditText đầu tiên
            textSize = 15f
            setPadding(0, 8.dp, 0, 8.dp)
            background = null
            minHeight = (40 * resources.displayMetrics.density).toInt()
            gravity = android.view.Gravity.TOP or android.view.Gravity.START
            setTextColor(context.getColor(android.R.color.black))
            inputType = android.text.InputType.TYPE_CLASS_TEXT or 
                       android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                       android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            
            // Đảm bảo EditText có thể focus và hiển thị con trỏ
            isFocusable = true
            isFocusableInTouchMode = true
            isClickable = true
            isLongClickable = true
            
            // Tag để identify EditText trong contentEditor
            tag = "text_block"
            
            // Lắng nghe sự kiện selection change để hiển thị floating menu
            if (this is SelectableEditText) {
                onSelectionChangedListener = { selStart, selEnd ->
                    if (selEnd > selStart) {
                        // Có text được chọn
                        onTextSelectionListener?.invoke(this)
                    }
                }
            }
            
            // Thêm click listener để focus khi click vào EditText
            setOnClickListener {
                requestFocus()
            }
        }
    }
    
    /**
     * Set listener để trigger autosave khi text thay đổi
     */
    fun setOnContentChangeListener(listener: () -> Unit) {
        onContentChangeListener = listener
        // Add listener cho tất cả EditText hiện có
        children.forEach { view ->
            if (view is EditText) {
                view.addTextChangedListener(object : android.text.TextWatcher {
                    override fun afterTextChanged(s: android.text.Editable?) { listener() }
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                })
            }
        }
    }
    
    /**
     * Set listener để hiển thị floating menu khi text được chọn
     */
    fun setOnTextSelectionListener(listener: (EditText) -> Unit) {
        onTextSelectionListener = listener
        // Add listener cho tất cả EditText hiện có
        children.forEach { view ->
            if (view is SelectableEditText) {
                view.onSelectionChangedListener = { selStart, selEnd ->
                    if (selEnd > selStart) {
                        listener(view)
                    }
                }
            }
        }
    }

    /**
     * Lấy tất cả URIs của media trong content theo thứ tự xuất hiện trong editor
     */
    fun getMediaUris(): List<Uri> {
        // Lấy media theo thứ tự xuất hiện trong content editor (theo thứ tự children)
        val orderedUris = mutableListOf<Uri>()
        children.forEach { view ->
            if (view.tag is Int) {
                val mediaId = view.tag as Int
                mediaUris[mediaId]?.let { uri ->
                    orderedUris.add(uri)
                }
            }
        }
        return orderedUris
    }
    
    /**
     * Lấy URI của media đầu tiên được thêm vào (theo thời gian) để làm cover
     */
    fun getFirstMediaUri(): Uri? {
        // Lấy media đầu tiên theo thứ tự thêm vào (không phải vị trí trong editor)
        val firstMediaId = mediaInsertOrder.firstOrNull()
        return firstMediaId?.let { mediaUris[it] }
    }

    /**
     * Set content từ database (parse và render)
     */
    fun setContent(content: String, mediaUrisFromDb: List<String>) {
        removeAllViews()
        mediaUris.clear()
        mediaTypes.clear()
        mediaInsertOrder.clear()
        nextMediaId = 0

        // Nếu content rỗng và không có media, tạo EditText trống
        if (content.isBlank() && mediaUrisFromDb.isEmpty()) {
            val editText = createEditText()
            editText.hint = "Type something..." // Chỉ EditText đầu tiên mới có hint
            addEditTextListener(editText)
            addView(editText)
            // Focus vào EditText đầu tiên để hiển thị con trỏ
            post {
                editText.requestFocus()
            }
            return
        }

        // Parse cả 2 format markers: format mới [MEDIA:IMAGE:uri] và format cũ [IMAGE:filename] (backward compatible)
        // Format mới: [MEDIA:IMAGE:uri_string] hoặc [MEDIA:VIDEO:uri_string]
        // Format cũ: [IMAGE:filename] hoặc [VIDEO:filename]
        // Lưu ý: Markers có thể bị HTML encode, nên cần decode trước khi parse
        val decodedContent = content
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
        
        val regexNew = Regex("\\[MEDIA:(IMAGE|VIDEO):([^\\]]+)\\]")
        val regexOld = Regex("\\[(IMAGE|VIDEO):\\s*([^\\]]+)\\]")
        
        // Thử parse format mới trước (ưu tiên) - parse trên decoded content
        val matchesNew = regexNew.findAll(decodedContent)
        val matchesOld = if (matchesNew.none()) regexOld.findAll(decodedContent) else emptySequence()
        val matches = if (matchesNew.any()) matchesNew else matchesOld
        val useNewFormat = matchesNew.any()
        
        android.util.Log.d("ContentEditor", "Parsing content - original length: ${content.length}, decoded length: ${decodedContent.length}")
        android.util.Log.d("ContentEditor", "Parsing content - markers found: ${matches.count()}, useNewFormat: $useNewFormat, mediaUrisFromDb count: ${mediaUrisFromDb.size}")
        if (matches.count() > 0) {
            android.util.Log.d("ContentEditor", "First marker: ${matches.first().value}")
        } else {
            android.util.Log.w("ContentEditor", "No markers found in content. Content sample: ${decodedContent.take(300)}")
        }
        
        if (matches.none()) {
            // Không có media markers trong content
            // Nếu có media URIs từ DB, tạo markers và insert media vào cuối content
            if (mediaUrisFromDb.isNotEmpty()) {
                android.util.Log.d("ContentEditor", "No markers in content but ${mediaUrisFromDb.size} media URIs from DB, inserting media at end")
                
                // Load text content trước
                val editText = createEditText()
                if (content.isBlank()) {
                    editText.hint = "Type something..."
                } else {
                    // Parse HTML để load formatting
                    setTextFromHtml(editText, content)
                }
                addEditTextListener(editText)
                addView(editText)
                
                // Insert media từ DB vào cuối
                mediaUrisFromDb.forEachIndexed { index, uriString ->
                    try {
                        val uri = Uri.parse(uriString)
                        // Xác định loại media (image hoặc video)
                        val isVideo = context.contentResolver.getType(uri)?.startsWith("video") == true
                        
                        // Request persistable permission nếu cần
                        val authority = uri.authority ?: ""
                        val isMediaDocumentsProvider = authority.contains("media.documents")
                        val isSafUri = authority.contains("documents") || uriString.contains("/documents/")
                        val needsPersistablePermission = isMediaDocumentsProvider || isSafUri
                        
                        if (needsPersistablePermission) {
                            val persistedUris = context.contentResolver.persistedUriPermissions
                            val hasPermission = persistedUris.any { it.uri == uri && it.isReadPermission }
                            if (!hasPermission) {
                                try {
                                    context.contentResolver.takePersistableUriPermission(
                                        uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                                    )
                                    android.util.Log.d("ContentEditor", "Granted persistable permission for URI: $uriString")
                                } catch (e: SecurityException) {
                                    android.util.Log.w("ContentEditor", "Cannot take persistable permission for URI: $uriString", e)
                                } catch (e: Exception) {
                                    android.util.Log.e("ContentEditor", "Error taking persistable permission for URI: $uriString", e)
                                }
                            } else {
                                android.util.Log.d("ContentEditor", "Persistable permission already exists for URI: $uriString")
                            }
                        }
                        
                        val mediaId = nextMediaId++
                        val mediaView = createMediaView(uri, isVideo, mediaId)
                        mediaUris[mediaId] = uri
                        mediaTypes[mediaId] = isVideo
                        mediaInsertOrder.add(mediaId)
                        addView(mediaView)
                        
                        // Tạo EditText sau media
                        val editTextAfter = createEditText()
                        addEditTextListener(editTextAfter)
                        addView(editTextAfter)
                        
                        android.util.Log.d("ContentEditor", "Inserted media from DB: uri=$uriString, isVideo=$isVideo")
                    } catch (e: Exception) {
                        android.util.Log.e("ContentEditor", "Error loading media from DB: $uriString", e)
                    }
                }
                
                // Focus vào EditText đầu tiên
                post {
                    editText.requestFocus()
                    if (content.isNotBlank()) {
                        editText.setSelection(editText.text.length)
                    }
                }
                return
            } else {
                // Không có media markers và không có media URIs từ DB, chỉ có text
                android.util.Log.d("ContentEditor", "No media markers and no media URIs from DB, loading as text only")
                val editText = createEditText()
                if (content.isBlank()) {
                    editText.hint = "Type something..."
                } else {
                    // Parse HTML để load formatting
                    setTextFromHtml(editText, content)
                }
                addEditTextListener(editText)
                addView(editText)
                post {
                    editText.requestFocus()
                    if (content.isNotBlank()) {
                        editText.setSelection(editText.text.length)
                    }
                }
                return
            }
        }
        
        var lastIndex = 0
        var mediaIndex = 0

        matches.forEach { match ->
            // Text trước marker - luôn tạo EditText (kể cả rỗng) để có thể gõ text trước media
            // Sử dụng decodedContent để lấy text, nhưng parse HTML từ content gốc
            if (match.range.first > lastIndex) {
                // Lấy text từ content gốc (có thể có HTML) để preserve formatting
                var textBefore = content.substring(lastIndex, match.range.first)
                // Loại bỏ các newline ở đầu và cuối, nhưng giữ newline ở giữa để preserve paragraph breaks
                textBefore = textBefore.trim('\n', '\r')
                
                val editText = createEditText()
                if (textBefore.isNotBlank()) {
                    // Parse HTML để load formatting
                    setTextFromHtml(editText, textBefore)
                }
                addEditTextListener(editText)
                addView(editText)
            } else if (childCount == 0 || getChildAt(childCount - 1) !is EditText) {
                // Không có text trước nhưng cần EditText trước media
                val editText = createEditText()
                addEditTextListener(editText)
                addView(editText)
            }
            
            // Media marker
            val type = match.groupValues[1] // IMAGE hoặc VIDEO
            val isVideo = type == "VIDEO"
            
            // Lấy URI string từ marker (format mới) hoặc từ mediaUrisFromDb (format cũ)
            val uriString = if (useNewFormat) {
                // Format mới: URI string nằm trực tiếp trong marker
                // Decode URI string (unescape %5D thành ], %5B thành [)
                match.groupValues[2].trim()
                    .replace("%5D", "]")
                    .replace("%5B", "[")
                    .replace("\\]", "]") // Backward compatible với format escape cũ
            } else {
                // Format cũ: Lấy URI từ mediaUrisFromDb dựa trên index
                if (mediaIndex < mediaUrisFromDb.size) {
                    mediaUrisFromDb[mediaIndex++]
                } else {
                    null
                }
            }
            
            if (!uriString.isNullOrBlank()) {
                try {
                    val uri = Uri.parse(uriString)
                    android.util.Log.d("ContentEditor", "Loading media: uri=$uriString, isVideo=$isVideo")
                    
                    // Kiểm tra loại URI và request persistable permission nếu cần
                    val authority = uri.authority ?: ""
                    val isMediaDocumentsProvider = authority.contains("media.documents")
                    val isSafUri = authority.contains("documents") || uriString.contains("/documents/")
                    val needsPersistablePermission = isMediaDocumentsProvider || isSafUri
                    
                    if (needsPersistablePermission) {
                        // Kiểm tra xem permission đã có chưa
                        val persistedUris = context.contentResolver.persistedUriPermissions
                        val hasPermission = persistedUris.any { it.uri == uri && it.isReadPermission }
                        
                        if (!hasPermission) {
                            try {
                                context.contentResolver.takePersistableUriPermission(
                                    uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                                )
                                android.util.Log.d("ContentEditor", "Granted persistable permission for URI: $uriString")
                            } catch (e: SecurityException) {
                                android.util.Log.w("ContentEditor", "Cannot take persistable permission for URI: $uriString", e)
                                // Vẫn tiếp tục, có thể URI vẫn accessible với READ_MEDIA permission
                            } catch (e: Exception) {
                                android.util.Log.e("ContentEditor", "Error taking persistable permission for URI: $uriString", e)
                            }
                        } else {
                            android.util.Log.d("ContentEditor", "Persistable permission already exists for URI: $uriString")
                        }
                    } else {
                        // MediaStore URI - không cần persistable permission nếu có READ_MEDIA permission
                        android.util.Log.d("ContentEditor", "MediaStore URI (no persistable permission needed): $uriString")
                    }
                    
                    val mediaId = nextMediaId++
                    val mediaView = createMediaView(uri, isVideo, mediaId)
                    mediaUris[mediaId] = uri
                    mediaTypes[mediaId] = isVideo
                    mediaInsertOrder.add(mediaId) // Track thứ tự thêm vào
                    addView(mediaView)
                    android.util.Log.d("ContentEditor", "Successfully loaded media with id=$mediaId, uri=$uriString")
                    
                    // Luôn tạo EditText sau media để có thể gõ text sau media
                    val editTextAfter = createEditText()
                    addEditTextListener(editTextAfter)
                    addView(editTextAfter)
                } catch (e: Exception) {
                    android.util.Log.e("ContentEditor", "Error parsing/loading URI: $uriString", e)
                    // Tạo placeholder nếu không load được media
                    val placeholderEditText = createEditText()
                    placeholderEditText.setText("[Media load failed: $uriString]", android.widget.TextView.BufferType.NORMAL)
                    placeholderEditText.setTextColor(context.getColor(android.R.color.darker_gray))
                    addEditTextListener(placeholderEditText)
                    addView(placeholderEditText)
                }
            } else {
                android.util.Log.w("ContentEditor", "No URI found for media marker at index $mediaIndex")
            }
            
            lastIndex = match.range.last + 1
        }
        
        // Text sau marker cuối cùng - nếu đã có EditText sau media cuối thì set text vào đó
        if (lastIndex < content.length) {
            val textAfter = content.substring(lastIndex).trim()
            if (textAfter.isNotBlank()) {
                // Tìm EditText cuối cùng (sau media cuối)
                val lastChild = if (childCount > 0) getChildAt(childCount - 1) else null
                if (lastChild is EditText) {
                    // Parse HTML để load formatting
                    setTextFromHtml(lastChild, textAfter)
                } else {
                    // Không có EditText sau, tạo mới
                    val editText = createEditText()
                    // Parse HTML để load formatting
                    setTextFromHtml(editText, textAfter)
                    addEditTextListener(editText)
                    addView(editText)
                }
            }
        }

        // Nếu không có view nào, tạo EditText mặc định
        if (childCount == 0) {
            val editText = createEditText()
            addEditTextListener(editText)
            addView(editText)
            // Focus vào EditText đầu tiên để hiển thị con trỏ
            post {
                editText.requestFocus()
            }
        } else {
            // Focus vào EditText đầu tiên nếu có và set hint chỉ cho EditText đầu tiên nếu rỗng
            val firstEditText = children.firstOrNull { it is EditText } as? EditText
            firstEditText?.let {
                // Chỉ set hint cho EditText đầu tiên nếu nó rỗng
                if (it.text.isBlank()) {
                    it.hint = "Type something..."
                }
                post {
                    it.requestFocus()
                }
            }
        }
    }
    
    private fun addEditTextListener(editText: EditText) {
        onContentChangeListener?.let { listener ->
            editText.addTextChangedListener(object : android.text.TextWatcher {
                override fun afterTextChanged(s: android.text.Editable?) {
                    // Xóa hint "Type something..." từ EditText đầu tiên khi có text
                    if (editText == children.firstOrNull { it is EditText } && s?.isNotBlank() == true) {
                        editText.hint = null
                    }
                    listener()
                }
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            })
        }
        // Add selection listener
        if (editText is SelectableEditText) {
            onTextSelectionListener?.let { listener ->
                editText.onSelectionChangedListener = { selStart, selEnd ->
                    if (selEnd > selStart) {
                        listener(editText)
                    }
                }
            }
        }
        
        // Add key listener để xử lý xóa dòng trống
        editText.setOnKeyListener { view, keyCode, event ->
            if (keyCode == android.view.KeyEvent.KEYCODE_DEL && event.action == android.view.KeyEvent.ACTION_DOWN) {
                val currentEditText = view as EditText
                val cursorPos = currentEditText.selectionStart
                val text = currentEditText.text.toString()
                
                // Nếu con trỏ ở đầu (position 0) và EditText rỗng hoặc chỉ có whitespace
                if (cursorPos == 0 && text.isBlank()) {
                    handleEmptyLineDeletion(currentEditText)
                    return@setOnKeyListener true // Đã xử lý, không cho hệ thống xử lý tiếp
                }
            }
            false // Không xử lý, để hệ thống xử lý bình thường
        }
    }
    
    /**
     * Xử lý xóa dòng trống: xóa EditText rỗng và merge nội dung phía dưới lên phía trên
     */
    private fun handleEmptyLineDeletion(editText: EditText) {
        val currentIndex = indexOfChild(editText)
        if (currentIndex < 0) return
        
        // Tìm EditText phía trên và phía dưới
        var prevEditText: EditText? = null
        var nextEditText: EditText? = null
        
        // Tìm EditText phía trên (bỏ qua media views)
        for (i in currentIndex - 1 downTo 0) {
            val view = getChildAt(i)
            if (view is EditText) {
                prevEditText = view
                break
            }
        }
        
        // Tìm EditText phía dưới (bỏ qua media views)
        for (i in currentIndex + 1 until childCount) {
            val view = getChildAt(i)
            if (view is EditText) {
                nextEditText = view
                break
            }
        }
        
        // Lưu nội dung EditText phía dưới (nếu có)
        val nextText = nextEditText?.text?.toString()?.trim() ?: ""
        
        // Xóa EditText rỗng hiện tại
        removeView(editText)
        
        // Merge nội dung
        if (prevEditText != null && nextEditText != null) {
            // Có cả EditText phía trên và phía dưới
            val prevText = prevEditText.text.toString().trim()
            
            if (nextText.isNotBlank()) {
                // EditText phía dưới có nội dung: merge vào EditText phía trên
                val mergedText = if (prevText.isNotBlank()) {
                    "$prevText $nextText"
                } else {
                    nextText
                }
                prevEditText.setText(mergedText)
                prevEditText.setSelection(mergedText.length)
                
                // Xóa EditText phía dưới vì đã merge
                removeView(nextEditText)
                
                // Focus vào EditText đã merge
                post {
                    prevEditText.requestFocus()
                }
            } else {
                // EditText phía dưới cũng rỗng: xóa luôn để tránh nhiều dòng trống liên tiếp
                // và focus vào EditText phía trên
                removeView(nextEditText)
                val cursorPos = prevText.length
                prevEditText.setSelection(cursorPos)
                post {
                    prevEditText.requestFocus()
                }
            }
        } else if (prevEditText != null) {
            // Chỉ có EditText phía trên: focus vào đó
            val prevText = prevEditText.text.toString().trim()
            prevEditText.setSelection(prevText.length)
            post {
                prevEditText.requestFocus()
            }
        } else if (nextEditText != null) {
            // Chỉ có EditText phía dưới: focus vào đó
            nextEditText.setSelection(0)
            post {
                nextEditText.requestFocus()
            }
        } else {
            // Không còn EditText nào, tạo EditText mới nếu còn media views
            if (childCount > 0) {
                // Tìm vị trí để insert EditText mới (sau media view đầu tiên hoặc trước media view đầu tiên)
                val firstChild = getChildAt(0)
                val insertIndex = if (firstChild is FrameLayout) 0 else 0
                
                val newEditText = createEditText()
                // Nếu là EditText đầu tiên và rỗng, set hint
                if (childCount == 0 || (childCount == 1 && getChildAt(0) is FrameLayout)) {
                    newEditText.hint = "Type something..."
                }
                addEditTextListener(newEditText)
                addView(newEditText, insertIndex)
                post {
                    newEditText.requestFocus()
                }
            } else {
                // Không còn view nào, tạo EditText mới với hint
                val newEditText = createEditText()
                newEditText.hint = "Type something..."
                addEditTextListener(newEditText)
                addView(newEditText, 0)
                post {
                    newEditText.requestFocus()
                }
            }
        }
        
        // Trigger content change listener
        onContentChangeListener?.invoke()
    }

    /**
     * Lấy content dạng HTML (với markers cho media)
     * Formatting (bold, italic, underline, strikethrough) được lưu dưới dạng HTML
     */
    fun getContent(): String {
        // Tách HTML content và media markers để tránh markers bị HTML encode
        val htmlParts = mutableListOf<String>()
        val mediaMarkers = mutableListOf<String>()
        var lastViewIndex = -1
        
        // Đảm bảo lấy content từ main thread
        // Lưu ý: getContent() phải được gọi từ main thread
        // Nếu được gọi từ background thread, sẽ return empty string
        // Caller phải đảm bảo gọi từ main thread bằng withContext(Dispatchers.Main)
        
        children.forEachIndexed { index, view ->
            when (view) {
                is EditText -> {
                    // Lấy text từ EditText, convert SpannableString sang HTML để giữ formatting
                    val text = view.text
                    if (text != null && text.isNotBlank()) {
                        val htmlContent = if (text is android.text.Spannable) {
                            // Convert SpannableString sang HTML để giữ formatting
                            android.text.Html.toHtml(text, android.text.Html.TO_HTML_PARAGRAPH_LINES_CONSECUTIVE)
                        } else {
                            // Nếu không phải Spannable, chỉ escape HTML
                            android.text.Html.escapeHtml(text.toString())
                        }
                        
                        val trimmedHtml = htmlContent.trim()
                        if (trimmedHtml.isNotBlank()) {
                            htmlParts.add(trimmedHtml)
                        }
                    } else {
                        // EditText rỗng, thêm empty string để giữ vị trí
                        htmlParts.add("")
                    }
                    lastViewIndex = index
                }
                is FrameLayout -> {
                    // Tìm mediaId từ view tag
                    val uri = findMediaUri(view)
                    if (uri != null) {
                        val mediaId = view.tag as? Int
                        val isVideo = mediaId?.let { mediaTypes[it] } ?: false
                        // Sử dụng URI string làm marker để đảm bảo unique và dễ match khi load lại
                        // Format: [MEDIA:IMAGE:uri_string] hoặc [MEDIA:VIDEO:uri_string]
                        val uriString = uri.toString()
                        // Base64 encode URI để tránh ký tự đặc biệt (], :, etc.) làm hỏng marker
                        // Nhưng đơn giản hơn: chỉ escape ] và đảm bảo marker trên dòng riêng
                        val escapedUri = uriString.replace("]", "%5D").replace("[", "%5B")
                        val marker = if (isVideo) "[MEDIA:VIDEO:$escapedUri]" else "[MEDIA:IMAGE:$escapedUri]"
                        mediaMarkers.add(marker)
                        android.util.Log.d("ContentEditor", "Added media marker: $marker (uri: $uriString)")
                    } else {
                        android.util.Log.w("ContentEditor", "FrameLayout view found but no URI: tag=${view.tag}")
                    }
                    lastViewIndex = index
                }
            }
        }
        
        // Kết hợp HTML content và media markers theo thứ tự
        // Strategy: Alternating giữa HTML và markers dựa trên thứ tự views
        // QUAN TRỌNG: Markers phải được đặt TRƯỚC hoặc SAU HTML content, không bị nhúng vào HTML tags
        // Để tránh markers bị HTML encode, ta đặt markers trên dòng riêng và không nằm trong HTML tags
        val result = StringBuilder()
        var htmlIndex = 0
        var markerIndex = 0
        
        children.forEachIndexed { index, view ->
            when (view) {
                is EditText -> {
                    if (htmlIndex < htmlParts.size) {
                        val htmlPart = htmlParts[htmlIndex++]
                        if (htmlPart.isNotBlank()) {
                            // Thêm newline trước HTML nếu cần (để tách biệt với markers)
                            if (result.isNotEmpty() && !result.endsWith("\n")) {
                                result.append("\n")
                            }
                            result.append(htmlPart)
                            // Không thêm newline sau HTML vì marker sẽ tự thêm newline
                        }
                    }
                }
                is FrameLayout -> {
                    if (markerIndex < mediaMarkers.size) {
                        val marker = mediaMarkers[markerIndex++]
                        // Đảm bảo marker trên dòng riêng, không bị nhúng vào HTML
                        // Thêm newline trước marker nếu cần
                        if (result.isNotEmpty() && !result.endsWith("\n")) {
                            result.append("\n")
                        }
                        // Thêm marker (không bị HTML encode vì nằm ngoài HTML tags)
                        result.append(marker)
                        result.append("\n")
                    }
                }
            }
        }
        
        val finalResult = result.toString()
        android.util.Log.d("ContentEditor", "getContent() returned - length: ${finalResult.length}, markers: ${mediaMarkers.size}, htmlParts: ${htmlParts.size}")
        android.util.Log.d("ContentEditor", "getContent() preview: ${finalResult.take(300)}")
        android.util.Log.d("ContentEditor", "getContent() - getMediaUris() count: ${getMediaUris().size}")
        return finalResult
    }

    private fun findMediaUri(view: View): Uri? {
        // Lưu mediaId vào view tag để dễ tìm lại
        val mediaId = view.tag as? Int
        return mediaId?.let { mediaUris[it] }
    }

    /**
     * Set text từ HTML string, giữ formatting (bold, italic, underline, strikethrough)
     * Hỗ trợ cả HTML format mới và plain text format cũ (backward compatible)
     */
    private fun setTextFromHtml(editText: EditText, htmlContent: String) {
        try {
            // Kiểm tra xem content có phải là HTML không (có chứa HTML tags)
            val isHtml = htmlContent.contains(Regex("<[^>]+>")) || htmlContent.contains("&lt;") || htmlContent.contains("&gt;")
            
            if (isHtml) {
                // Parse HTML và convert sang SpannableString
                val spanned = android.text.Html.fromHtml(htmlContent, android.text.Html.FROM_HTML_MODE_LEGACY)
                // Sử dụng setText() với BufferType.SPANNABLE để giữ formatting
                editText.setText(spanned, android.widget.TextView.BufferType.SPANNABLE)
                android.util.Log.d("ContentEditor", "Loaded HTML content: ${htmlContent.take(50)}...")
            } else {
                // Plain text (backward compatible với content cũ)
                editText.setText(htmlContent)
                android.util.Log.d("ContentEditor", "Loaded plain text content: ${htmlContent.take(50)}...")
            }
        } catch (e: Exception) {
            // Nếu parse HTML thất bại, fallback về text thuần
            android.util.Log.w("ContentEditor", "Failed to parse HTML, using plain text", e)
            // Remove HTML tags manually và decode HTML entities
            val plainText = htmlContent
                .replace(Regex("<b>|</b>"), "")
                .replace(Regex("<strong>|</strong>"), "")
                .replace(Regex("<i>|</i>"), "")
                .replace(Regex("<em>|</em>"), "")
                .replace(Regex("<u>|</u>"), "")
                .replace(Regex("<s>|</s>"), "")
                .replace(Regex("<strike>|</strike>"), "")
                .replace(Regex("<p>|</p>"), "")
                .replace(Regex("<br>|<br/>"), "\n")
                .replace(Regex("&nbsp;"), " ")
                .replace(Regex("&lt;"), "<")
                .replace(Regex("&gt;"), ">")
                .replace(Regex("&amp;"), "&")
                .replace(Regex("&quot;"), "\"")
                .replace(Regex("&#39;"), "'")
            editText.setText(plainText)
        }
    }
    
    private fun getFileName(uri: Uri): String {
        var result = "media_${System.currentTimeMillis()}"
        try {
            // Thử lấy tên file từ URI
            if (uri.scheme == "content") {
                context.contentResolver.query(
                    uri,
                    arrayOf(android.provider.MediaStore.MediaColumns.DISPLAY_NAME),
                    null, null, null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIndex = cursor.getColumnIndex(android.provider.MediaStore.MediaColumns.DISPLAY_NAME)
                        if (nameIndex >= 0) {
                            result = cursor.getString(nameIndex) ?: result
                        }
                    }
                }
            } else {
                // Nếu là file:// URI, lấy tên từ path
                val path = uri.path
                if (path != null) {
                    val fileName = path.substringAfterLast('/')
                    if (fileName.isNotBlank()) {
                        result = fileName
                    }
                }
            }
        } catch (e: SecurityException) {
            // Không có quyền truy cập URI, dùng tên mặc định
            android.util.Log.w("ContentEditor", "No permission to read URI: $uri", e)
        } catch (e: Exception) {
            // Lỗi khác, dùng tên mặc định
            android.util.Log.w("ContentEditor", "Error getting file name for URI: $uri", e)
        }
        return result
    }

    private val Int.dp: Int get() = (this * resources.displayMetrics.density).toInt()
}

