package com.example.mindgallery.ui.notes

import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.example.mindgallery.R
import com.example.mindgallery.data.notes.Note
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup

class NoteAdapter(
    private val onClick: (Note) -> Unit,
    private val onLongClick: (Note) -> Unit = {},
    private val onToggleFav: (Note) -> Unit = {},
    private val favoriteIds: () -> Set<Long> = { emptySet() },
    private val toggleSelect: (Note) -> Unit = {},
    private val showFavoriteButton: Boolean = true // Ẩn nút favorite khi note đã trong collection
) : ListAdapter<Note, NoteAdapter.VH>(DIFF) {

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<Note>() {
            override fun areItemsTheSame(o: Note, n: Note) = o.id == n.id
            override fun areContentsTheSame(o: Note, n: Note) = o == n
        }
    }
    
    // Multi-select state
    private val selected: LinkedHashSet<Long> = linkedSetOf()
    var selectionMode: Boolean = false
        private set
    
    fun enterSelectionMode() {
        if (!selectionMode) {
            selectionMode = true
            // Chỉ notify items đang visible thay vì toàn bộ list
            notifyItemRangeChanged(0, currentList.size)
        }
    }
    
    fun exitSelectionMode() {
        if (selectionMode) {
            selectionMode = false
            selected.clear()
            // Chỉ notify items đang visible thay vì toàn bộ list
            notifyItemRangeChanged(0, currentList.size)
        }
    }
    
    fun toggleSelection(note: Note) {
        val id = note.id
        if (selected.contains(id)) selected.remove(id) else selected.add(id)
        val idx = currentList.indexOf(note)
        if (idx >= 0) notifyItemChanged(idx)
    }
    
    fun isSelected(note: Note) = selected.contains(note.id)
    fun getSelectedIds(): List<Long> = selected.toList()
    fun getSelectedCount(): Int = selected.size

    inner class VH(v: View) : RecyclerView.ViewHolder(v) {
        val img: ImageView = v.findViewById(R.id.imgCover) // Đổi thành public để có thể truy cập từ onBindViewHolder
        val contentArea: android.view.ViewGroup = v.findViewById(R.id.contentArea) // Content area để set fixed height
        private val tvTitle: TextView = v.findViewById(R.id.tvTitle)
        private val tvTags: TextView = v.findViewById(R.id.tvTags)
        private val chipGroupTags: ChipGroup = v.findViewById(R.id.chipGroupTags)
        private val tvMeta: TextView = v.findViewById(R.id.tvMeta)
        private val btnFavorite: android.widget.ImageButton = v.findViewById(R.id.btnFavorite)
        private val cbSelect: CheckBox? = v.findViewById(R.id.cbSelect)

        fun bind(n: Note, isFavorite: Boolean = false) {
            // dùng itemView.context để tránh lỗi 'v' không resolve
            tvTitle.text = if (n.title.isNullOrBlank())
                itemView.context.getString(R.string.untitled)
            else n.title
            
            // Hiển thị/ẩn nút favorite dựa trên showFavoriteButton
            if (showFavoriteButton) {
                btnFavorite.visibility = View.VISIBLE
                // Update favorite icon với màu theme
                if (isFavorite) {
                    btnFavorite.setImageResource(R.drawable.ic_heart_fill_24)
                    btnFavorite.setColorFilter(itemView.context.getColor(R.color.text_dark_brown))
                } else {
                    btnFavorite.setImageResource(R.drawable.ic_heart_border_24)
                    btnFavorite.setColorFilter(itemView.context.getColor(R.color.text_dark_brown))
                }
            } else {
                // Ẩn nút favorite khi note đã trong collection
                btnFavorite.visibility = View.GONE
            }

            // Hiển thị tags dạng text thuần (1-2 dòng)
            val tags = parseTags(n.tags)
            if (tags.isNotEmpty()) {
                // Ẩn ChipGroup, hiển thị TextView
                chipGroupTags.visibility = View.GONE
                tvTags.visibility = View.VISIBLE
                // Nối các tags thành một chuỗi text, cách nhau bằng dấu cách
                val tagsText = tags.joinToString(" ") { "#$it" }
                tvTags.text = tagsText
            } else {
                chipGroupTags.visibility = View.GONE
                tvTags.visibility = View.GONE
            }
            
            // Format date
            val date = n.updatedAt.takeIf { it > 0 } ?: n.createdAt
            tvMeta.text = DateFormat.format("MMM d", date)

            // Load cover image - luôn hiển thị ImageView
            val cover = n.coverUri
            img.visibility = View.VISIBLE
            
            // Đảm bảo scaleType là CENTER_CROP (đã set trong XML)
            img.scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
            
            if (!cover.isNullOrBlank()) {
                // Có coverUri - load ảnh từ URI
                try {
                    val uri = android.net.Uri.parse(cover)
                    android.util.Log.d("NoteAdapter", "Loading cover image for note ${n.id}: $cover")
                    
                    // Request persistable URI permission trước khi load ảnh nếu cần
                    val authority = uri.authority ?: ""
                    val isMediaDocumentsProvider = authority.contains("media.documents")
                    val isSafUri = authority.contains("documents") || cover.contains("/documents/")
                    val needsPersistablePermission = isMediaDocumentsProvider || isSafUri
                    
                    if (needsPersistablePermission) {
                        try {
                            val persistedUris = itemView.context.contentResolver.persistedUriPermissions
                            val hasPermission = persistedUris.any { it.uri == uri && it.isReadPermission }
                            
                            if (!hasPermission) {
                                try {
                                    itemView.context.contentResolver.takePersistableUriPermission(
                                        uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                                    )
                                    android.util.Log.d("NoteAdapter", "Granted persistable permission for cover URI: $cover")
                                } catch (e: SecurityException) {
                                    // Không thể grant permission - có thể URI đã hết hạn
                                    android.util.Log.w("NoteAdapter", "Cannot take persistable permission for $cover (URI may have expired)", e)
                                } catch (e: Exception) {
                                    android.util.Log.e("NoteAdapter", "Error taking persistable permission for $cover", e)
                                }
                            }
                        } catch (e: Exception) {
                            android.util.Log.e("NoteAdapter", "Error checking persistable permission for $cover", e)
                        }
                    }
                    
                    img.load(uri) { 
                        crossfade(true)
                        placeholder(R.drawable.ic_image_placeholder)
                        error(R.drawable.ic_image_placeholder)
                        allowHardware(true)
                        listener(
                            onSuccess = { _, _ ->
                                android.util.Log.d("NoteAdapter", "Image loaded successfully for note ${n.id}")
                            },
                            onError = { _, result ->
                                android.util.Log.e("NoteAdapter", "Error loading image for note ${n.id}: ${result.throwable.message}", result.throwable)
                            }
                        )
                    }
                } catch (e: Exception) {
                    // Nếu URI không hợp lệ, load placeholder
                    android.util.Log.e("NoteAdapter", "Invalid URI for note ${n.id}: $cover", e)
                    img.load(R.drawable.ic_image_placeholder) {
                        crossfade(false)
                    }
                }
            } else {
                // Không có coverUri - load placeholder
                android.util.Log.d("NoteAdapter", "No coverUri for note ${n.id}, showing placeholder")
                img.load(R.drawable.ic_image_placeholder) {
                    crossfade(false)
                }
            }
            itemView.setOnClickListener {
                if (selectionMode) {
                    // Trong selection mode, toggle selection
                    toggleSelection(n)
                    toggleSelect(n)
                } else {
                    // Không trong selection mode, mở note editor
                    onClick(n)
                }
            }
            itemView.setOnLongClickListener {
                if (!selectionMode) {
                    // Chưa vào selection mode - vào selection mode
                    onLongClick(n)
                    // Toggle selection cho item được long-press
                    toggleSelection(n)
                    toggleSelect(n)
                } else {
                    // Đã trong selection mode - toggle selection khi long press
                    toggleSelection(n)
                    toggleSelect(n)
                }
                true
            }
            btnFavorite.setOnClickListener {
                if (!selectionMode && showFavoriteButton) {
                    onToggleFav(n)
                }
            }
            
            // Selection UI - checkbox chỉ hiển thị trạng thái, không chặn click
            cbSelect?.apply {
                visibility = if (selectionMode) View.VISIBLE else View.GONE
                isChecked = isSelected(n)
                isClickable = false
                isFocusable = false
                isFocusableInTouchMode = false
            }
        }
        
        private fun Float.toDp(): Float {
            return this * itemView.context.resources.displayMetrics.density
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_note, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(h: VH, p: Int) {
        val note = getItem(p)
        
        // Tính toán kích thước ImageView để vuông (2 cột) và set fixed height cho content area
        val parent = h.itemView.parent as? RecyclerView
        val setSizes: (Int) -> Unit = { itemWidth ->
            // Set height cho ImageView = width để vuông
            val imgParams = h.img.layoutParams
            imgParams.height = itemWidth
            h.img.layoutParams = imgParams
            
            // Set fixed height cho content area để đảm bảo tất cả note cards có cùng height
            // Tính toán: Title (2 lines max) + Tags (2 lines max) + Date (1 line) + Padding + Spacing
            val density = h.itemView.context.resources.displayMetrics.density
            // Title: 15sp * 2 lines + lineSpacingExtra 2dp = ~32dp
            // Tags: 11sp * 2 lines + lineSpacingExtra 2dp = ~24dp (nếu có tags)
            // Date: 11sp = ~11dp
            // Padding: 12dp top + 12dp bottom = 24dp
            // Spacing: 6dp (title-tags) + 4dp (tags-date) = 10dp
            // Total với tags: 32 + 24 + 11 + 24 + 10 = 101dp
            // Total không có tags: 32 + 11 + 24 + 4 = 71dp
            // Dùng max height (101dp) để đảm bảo tất cả cards có cùng height
            val contentHeight = (101 * density).toInt()
            val contentParams = h.contentArea.layoutParams
            contentParams.height = contentHeight
            h.contentArea.layoutParams = contentParams
        }
        
        if (parent != null && parent.width > 0) {
            val spanCount = (parent.layoutManager as? GridLayoutManager)?.spanCount ?: 2
            val screenWidth = parent.width - parent.paddingLeft - parent.paddingRight
            val spacing = (4 * h.itemView.context.resources.displayMetrics.density).toInt()
            val itemWidth = (screenWidth - (spanCount - 1) * spacing * 2) / spanCount
            setSizes(itemWidth)
        } else {
            // Nếu chưa measure, đợi đến khi measure xong
            h.itemView.viewTreeObserver.addOnGlobalLayoutListener(object : android.view.ViewTreeObserver.OnGlobalLayoutListener {
                override fun onGlobalLayout() {
                    h.itemView.viewTreeObserver.removeOnGlobalLayoutListener(this)
                    val parent = h.itemView.parent as? RecyclerView
                    if (parent != null && parent.width > 0) {
                        val spanCount = (parent.layoutManager as? GridLayoutManager)?.spanCount ?: 2
                        val screenWidth = parent.width - parent.paddingLeft - parent.paddingRight
                        val spacing = (4 * h.itemView.context.resources.displayMetrics.density).toInt()
                        val itemWidth = (screenWidth - (spanCount - 1) * spacing * 2) / spanCount
                        setSizes(itemWidth)
                        h.itemView.requestLayout()
                    }
                }
            })
        }
        
        h.bind(note, note.id in favoriteIds())
    }
    
    override fun onViewAttachedToWindow(holder: VH) {
        super.onViewAttachedToWindow(holder)
        // Đảm bảo kích thước được cập nhật khi view được attach lại
        // Đặc biệt quan trọng khi note content được cập nhật (ví dụ: sau khi chỉnh sửa title/tags)
        holder.itemView.post {
            val parent = holder.itemView.parent as? RecyclerView
            if (parent != null && parent.width > 0) {
                val spanCount = (parent.layoutManager as? GridLayoutManager)?.spanCount ?: 2
                val screenWidth = parent.width - parent.paddingLeft - parent.paddingRight
                val spacing = (4 * holder.itemView.context.resources.displayMetrics.density).toInt()
                val itemWidth = (screenWidth - (spanCount - 1) * spacing * 2) / spanCount
                
                // Set height cho ImageView
                val imgParams = holder.img.layoutParams
                imgParams.height = itemWidth
                holder.img.layoutParams = imgParams
                
                // Set fixed height cho content area
                val density = holder.itemView.context.resources.displayMetrics.density
                val contentHeight = (101 * density).toInt()
                val contentParams = holder.contentArea.layoutParams
                contentParams.height = contentHeight
                holder.contentArea.layoutParams = contentParams
                
                holder.itemView.requestLayout()
            }
        }
    }

    private fun parseTags(tags: String?): List<String> {
        if (tags.isNullOrBlank()) return emptyList()
        // chấp nhận "a,b,c" hoặc "#a #b"
        return tags.replace("#", "")
            .split(',', ' ')
            .map { it.trim() }
            .filter { it.isNotBlank() }
    }
}
