package com.example.mindgallery.ui.albums

import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.example.mindgallery.R
import com.example.mindgallery.data.collections.CollectionWithCount
import com.google.android.material.imageview.ShapeableImageView

class CollectionAdapter(
    private val onClick: (CollectionWithCount) -> Unit,
    private val onLongClick: (CollectionWithCount) -> Unit = {},
    private val toggleSelect: (CollectionWithCount) -> Unit = {}
) : ListAdapter<CollectionWithCount, CollectionAdapter.VH>(Diff) {
    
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
    
    fun toggleSelection(collection: CollectionWithCount) {
        val id = collection.id
        if (selected.contains(id)) selected.remove(id) else selected.add(id)
        val idx = currentList.indexOf(collection)
        if (idx >= 0) notifyItemChanged(idx)
    }
    
    fun isSelected(collection: CollectionWithCount) = selected.contains(collection.id)
    fun getSelectedIds(): List<Long> = selected.toList()
    fun getSelectedCount(): Int = selected.size

    object Diff : DiffUtil.ItemCallback<CollectionWithCount>() {
        override fun areItemsTheSame(oldItem: CollectionWithCount, newItem: CollectionWithCount) =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: CollectionWithCount, newItem: CollectionWithCount) = 
            oldItem == newItem
    }

    inner class VH(v: View) : RecyclerView.ViewHolder(v) {
        val cover: ShapeableImageView = v.findViewById(R.id.cover)
        val coverContainer: android.view.ViewGroup = v.findViewById(R.id.coverContainer)
        val title: TextView = v.findViewById(R.id.title)
        val count: TextView = v.findViewById(R.id.count)
        val cbSelect: CheckBox? = v.findViewById(R.id.cbSelect)

        init {
            v.setOnClickListener {
                val pos = bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION) {
                    val collection = getItem(pos)
                    if (selectionMode) {
                        // Trong selection mode, toggle selection
                        toggleSelection(collection)
                        toggleSelect(collection)
                    } else {
                        // Không trong selection mode, mở collection detail
                        onClick(collection)
                    }
                }
            }
            v.setOnLongClickListener {
                val pos = bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION) {
                    val collection = getItem(pos)
                    if (!selectionMode) {
                        // Chưa vào selection mode - vào selection mode
                        onLongClick(collection)
                        // Toggle selection cho item được long-press
                        toggleSelection(collection)
                        toggleSelect(collection)
                    } else {
                        // Đã trong selection mode - toggle selection khi long press
                        toggleSelection(collection)
                        toggleSelect(collection)
                    }
                    true
                } else {
                    false
                }
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_album, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val collection = getItem(position)
        holder.title.text = collection.name
        holder.count.text = "${collection.count} items"

        // Force set container height ngay lập tức để đảm bảo layout đồng đều
        // Đặc biệt quan trọng khi coverUri thay đổi (ví dụ: sau khi xóa note)
        holder.itemView.post {
            updateCoverImageSize(holder)
        }
        
        // Load cover image
        if (collection.coverUri != null) {
            holder.cover.load(Uri.parse(collection.coverUri)) {
                crossfade(true)
                error(R.drawable.ic_image_placeholder)
                listener(
                    onSuccess = { _, _ ->
                        // Sau khi image load thành công, đảm bảo container height vẫn đúng
                        // Đặc biệt quan trọng khi cover image thay đổi
                        holder.itemView.post {
                            updateCoverImageSize(holder)
                            // Force request layout để đảm bảo thay đổi được áp dụng
                            holder.itemView.requestLayout()
                        }
                    },
                    onError = { _, _ ->
                        // Nếu load lỗi, vẫn đảm bảo container height đúng
                        holder.itemView.post {
                            updateCoverImageSize(holder)
                            holder.itemView.requestLayout()
                        }
                    }
                )
            }
        } else {
            holder.cover.load(R.drawable.ic_image_placeholder) {
                listener(
                    onSuccess = { _, _ ->
                        holder.itemView.post {
                            updateCoverImageSize(holder)
                            holder.itemView.requestLayout()
                        }
                    },
                    onError = { _, _ ->
                        holder.itemView.post {
                            updateCoverImageSize(holder)
                            holder.itemView.requestLayout()
                        }
                    }
                )
            }
        }
        
        // Selection UI - checkbox chỉ hiển thị trạng thái, không chặn click
        holder.cbSelect?.apply {
            visibility = if (selectionMode) View.VISIBLE else View.GONE
            isChecked = isSelected(collection)
            isClickable = false
            isFocusable = false
            isFocusableInTouchMode = false
        }
    }
    
    private fun updateCoverImageSize(holder: VH) {
        val parent = holder.itemView.parent as? androidx.recyclerview.widget.RecyclerView ?: return
        
        val setImageHeight: (Int) -> Unit = { itemWidth ->
            // Set height cho cover image container = width để hình vuông (1:1 ratio)
            // Đảm bảo tất cả collection items có cùng chiều cao
            val containerParams = holder.coverContainer.layoutParams
            containerParams.height = itemWidth
            holder.coverContainer.layoutParams = containerParams
        }
        
        if (parent.width > 0) {
            calculateAndSetHeight(holder, parent)
        } else {
            // Nếu chưa measure, đợi đến khi measure xong
            holder.itemView.viewTreeObserver.addOnGlobalLayoutListener(object : android.view.ViewTreeObserver.OnGlobalLayoutListener {
                override fun onGlobalLayout() {
                    holder.itemView.viewTreeObserver.removeOnGlobalLayoutListener(this)
                    val parent = holder.itemView.parent as? androidx.recyclerview.widget.RecyclerView
                    if (parent != null && parent.width > 0) {
                        calculateAndSetHeight(holder, parent)
                        holder.itemView.requestLayout()
                    }
                }
            })
        }
    }
    
    private fun calculateAndSetHeight(holder: VH, parent: androidx.recyclerview.widget.RecyclerView) {
        val spanCount = (parent.layoutManager as? androidx.recyclerview.widget.GridLayoutManager)?.spanCount ?: 2
        val screenWidth = parent.width - parent.paddingLeft - parent.paddingRight
        val itemMargin = (8 * holder.itemView.context.resources.displayMetrics.density).toInt() // margin của item từ XML (8dp mỗi bên)
        // Tính itemWidth: (screenWidth - (spanCount - 1) * (itemMargin * 2)) / spanCount
        // Vì mỗi item có margin 8dp ở cả 2 bên, nên giữa 2 items có spacing = itemMargin * 2
        val totalSpacing = (spanCount - 1) * itemMargin * 2
        val itemWidth = (screenWidth - totalSpacing) / spanCount
        
        // Set height cho cover container = width để hình vuông (1:1 ratio)
        // LUÔN set lại height mỗi lần để đảm bảo consistency
        // Đặc biệt quan trọng khi cover image thay đổi (ví dụ: sau khi xóa note)
        val containerParams = holder.coverContainer.layoutParams
        containerParams.height = itemWidth
        holder.coverContainer.layoutParams = containerParams
    }
    
    override fun onViewAttachedToWindow(holder: VH) {
        super.onViewAttachedToWindow(holder)
        // Đảm bảo kích thước được cập nhật khi view được attach lại
        // Đặc biệt quan trọng khi collection cover được cập nhật sau khi xóa note
        holder.itemView.post {
            updateCoverImageSize(holder)
        }
    }
    
    override fun onViewRecycled(holder: VH) {
        super.onViewRecycled(holder)
        // Clear image để tránh hiển thị ảnh cũ khi recycle
        holder.cover.setImageDrawable(null)
    }
}

