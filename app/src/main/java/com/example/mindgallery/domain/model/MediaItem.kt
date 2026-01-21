package com.example.mindgallery.domain.model

import android.net.Uri

enum class MediaType { IMAGE, VIDEO }

data class MediaItem(
    val uri: Uri,
    val displayName: String,
    val dateTaken: Long,
    val width: Int,
    val height: Int,
    val durationMs: Long? = null,   // null nếu là ảnh
    val type: MediaType,
    val isFavorite: Boolean = false

)