package com.example.mindgallery.ui.photos

import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.decode.VideoFrameDecoder
import coil.load
import coil.request.videoFrameMillis
import com.example.mindgallery.R
import com.example.mindgallery.domain.model.MediaItem
import com.example.mindgallery.domain.model.MediaType

class MediaAdapter(
    private val onClick: (MediaItem) -> Unit,
    private val onToggleFav: (MediaItem) -> Unit,
    private val onLongClick: (MediaItem) -> Unit,  // bật selection mode
    private val toggleSelect: (MediaItem) -> Unit,  // toggle chọn
    private val showFavoriteButton: Boolean = true // ẩn nút favorite nếu cần
) : ListAdapter<MediaItem, MediaAdapter.VH>(DIFF) {

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<MediaItem>() {
            override fun areItemsTheSame(o: MediaItem, n: MediaItem) = o.uri == n.uri
            override fun areContentsTheSame(o: MediaItem, n: MediaItem) = o == n
        }
        
    }
    
    // Constants để tránh magic numbers
    private val SPAN_COUNT = 2
    private val SPACING_DP = 5

    // ===== Multi-select state =====
    private val selected: LinkedHashSet<Uri> = linkedSetOf()
    var selectionMode: Boolean = false
        private set
    
    // Cache itemWidth ở adapter level (giống nhau cho tất cả items)
    private var cachedParentWidth = -1
    private var cachedItemWidth = -1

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

    fun toggleSelection(item: MediaItem) {
        val u = item.uri
        if (selected.contains(u)) selected.remove(u) else selected.add(u)
        val idx = currentList.indexOf(item)
        if (idx >= 0) notifyItemChanged(idx)
    }

    fun isSelected(item: MediaItem) = selected.contains(item.uri)
    fun getSelectedUris(): ArrayList<String> = ArrayList(selected.map { it.toString() })
    fun getSelectedCount(): Int = selected.size

    init { setHasStableIds(true) }
    override fun getItemId(position: Int) = getItem(position).uri.hashCode().toLong()

    inner class VH(v: View, private val adapter: MediaAdapter) : RecyclerView.ViewHolder(v) {
        private val img: ImageView = v.findViewById(R.id.thumb)
        private val badge: TextView = v.findViewById(R.id.badge)
        private val btnFavorite: ImageButton = v.findViewById(R.id.btnFavorite)
        private val cbSelect: CheckBox? = v.findViewById(R.id.cbSelect)

        fun bind(item: MediaItem) {
            // Clear image và reset state khi bind mới
            img.setImageDrawable(null)
            
            // Tính toán và set kích thước item ngay lập tức
            updateItemSize(item)
            
            // Load image
            loadMedia(item)

            // Badge video
            if (item.type == MediaType.VIDEO) {
                val s = (item.durationMs ?: 0L) / 1000
                badge.text = "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
                badge.visibility = View.VISIBLE
            } else {
                badge.text = ""
                badge.visibility = View.INVISIBLE
            }

            // Favorite icon (optimistic UI, không mutate model nếu isFavorite là val)
            if (showFavoriteButton) {
                btnFavorite.visibility = View.VISIBLE
                btnFavorite.setImageResource(
                    if (item.isFavorite) R.drawable.ic_heart_fill_24
                    else R.drawable.ic_heart_border_24
                )
                btnFavorite.setOnClickListener {
                    onToggleFav(item) // repo/VM sẽ sync thật
                    val newFav = !item.isFavorite
                    btnFavorite.setImageResource(
                        if (newFav) R.drawable.ic_heart_fill_24
                        else R.drawable.ic_heart_border_24
                    )
                }
            } else {
                btnFavorite.visibility = View.GONE
            }

            // Selection UI
            cbSelect?.apply {
                visibility = if (selectionMode) View.VISIBLE else View.GONE
                isChecked = isSelected(item)
                setOnClickListener { toggleSelect(item) }
            }

            // Long press => bật selection mode
            itemView.setOnLongClickListener { onLongClick(item); true }

            // Click: nếu đang chọn thì toggle; không thì mở viewer
            itemView.setOnClickListener {
                if (selectionMode) toggleSelect(item) else onClick(item)
            }
        }
        
        internal fun updateItemSize(item: MediaItem) {
            val parent = itemView.parent as? androidx.recyclerview.widget.RecyclerView ?: return
            
            // Lấy available width từ parent
            val availableWidth = parent.width - parent.paddingLeft - parent.paddingRight
            
            // Nếu chưa có width hợp lệ, không làm gì
            if (availableWidth <= 0) {
                return
            }
            
            // Lấy itemWidth từ adapter cache (tính toán lại nếu parent width thay đổi)
            val itemWidth = adapter.calculateItemWidth(availableWidth, itemView.context)
            
            // Tính height dựa trên aspect ratio của item (phải tính lại cho mỗi item)
            val itemHeight = if (item.width > 0 && item.height > 0) {
                val aspectRatio = item.height.toFloat() / item.width.toFloat()
                (itemWidth * aspectRatio).toInt()
            } else {
                itemWidth // Default square nếu không có dimensions
            }
            
            // Set itemView width cụ thể để đảm bảo items được phân bố đều 2 cột
            // StaggeredGridLayoutManager sẽ tự động căn giữa items trong available space
            val itemViewParams = itemView.layoutParams
            itemViewParams.width = itemWidth
            itemView.layoutParams = itemViewParams
            
            // Set ImageView size để giữ tỉ lệ
            val layoutParams = img.layoutParams
            layoutParams.width = ViewGroup.LayoutParams.MATCH_PARENT
            layoutParams.height = itemHeight
            img.layoutParams = layoutParams
        }
        
        private fun loadMedia(item: MediaItem) {
            // MaterialCardView tự động xử lý shadow với cardElevation
            // Không cần set elevation programmatically nữa vì đã dùng MaterialCardView
            img.clipToOutline = true
            
            if (item.type == MediaType.IMAGE) {
                img.load(item.uri) {
                    crossfade(false) // Disable crossfade để tránh flickering
                    placeholder(android.R.color.darker_gray)
                    error(android.R.color.darker_gray)
                    allowHardware(true)
                }
            } else {
                img.load(item.uri) {
                    decoderFactory { result, options, _ -> VideoFrameDecoder(result.source, options) }
                    videoFrameMillis(1000)
                    crossfade(false)
                    placeholder(android.R.color.darker_gray)
                    error(android.R.color.darker_gray)
                    allowHardware(true)
                }
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_media, parent, false)
        return VH(v, this)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.bind(getItem(position))
    }
    
    override fun onViewRecycled(holder: VH) {
        super.onViewRecycled(holder)
        // Clear image khi recycle để tránh hiển thị sai
        val img = holder.itemView.findViewById<ImageView>(R.id.thumb)
        img?.setImageDrawable(null)
    }
    
    override fun onViewAttachedToWindow(holder: VH) {
        super.onViewAttachedToWindow(holder)
        // Đảm bảo layout được update khi view được attach lại sau khi scroll
        val position = holder.bindingAdapterPosition
        if (position != RecyclerView.NO_POSITION) {
            val item = getItem(position)
            // Update size ngay khi view được attach để đảm bảo layout đúng
            holder.updateItemSize(item)
        }
    }
    
    /**
     * Tính toán itemWidth và cache lại nếu parent width thay đổi
     * Cache ở adapter level vì itemWidth giống nhau cho tất cả items
     */
    internal fun calculateItemWidth(availableWidth: Int, context: android.content.Context): Int {
        // Chỉ tính toán lại nếu parent width thay đổi
        if (cachedParentWidth == availableWidth && cachedItemWidth > 0) {
            return cachedItemWidth
        }
        
        // Tính toán itemWidth mới
        val spacingPx = (SPACING_DP * context.resources.displayMetrics.density).toInt()
        
        // Tính toán itemWidth chính xác để căn đều 2 cột
        // SpacingDecoration thêm spacingPx ở cả 4 phía mỗi item
        // Với 2 cột: spacing giữa 2 cột = spacingPx (right của item trái) + spacingPx (left của item phải) = 2 * spacingPx
        // Tổng spacing giữa các cột = (spanCount - 1) * 2 * spacingPx = 2 * spacingPx
        // Item width = (availableWidth - tổng_spacing_giữa_các_cột) / spanCount
        val spacingBetweenColumns = (SPAN_COUNT - 1) * 2 * spacingPx // = 2 * spacingPx với 2 cột
        val itemWidth = (availableWidth - spacingBetweenColumns) / SPAN_COUNT
        
        // Đảm bảo itemWidth không âm
        if (itemWidth <= 0) {
            return 0
        }
        
        // Cache values
        cachedParentWidth = availableWidth
        cachedItemWidth = itemWidth
        
        return itemWidth
    }
}
