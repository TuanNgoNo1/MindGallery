package com.example.mindgallery.ui.albums

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.example.mindgallery.R
import com.example.mindgallery.domain.model.Album
import com.google.android.material.imageview.ShapeableImageView

class AlbumAdapter(
    private val onClick: (Album) -> Unit
) : ListAdapter<Album, AlbumAdapter.VH>(Diff) {

    object Diff : DiffUtil.ItemCallback<Album>() {
        override fun areItemsTheSame(oldItem: Album, newItem: Album) =
            oldItem.bucketId == newItem.bucketId

        override fun areContentsTheSame(oldItem: Album, newItem: Album) = oldItem == newItem
    }

    inner class VH(v: View) : RecyclerView.ViewHolder(v) {
        val cover: ShapeableImageView = v.findViewById(R.id.cover)
        val title: TextView = v.findViewById(R.id.title)
        val count: TextView = v.findViewById(R.id.count)

        init {
            v.setOnClickListener {
                val pos = bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION) onClick(getItem(pos))
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_album, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val album = getItem(position)
        holder.title.text = album.name
        holder.count.text = "${album.count} items"

        Glide.with(holder.cover.context)
            .load(album.coverUri)
            .centerCrop()
            .into(holder.cover)
    }
}
