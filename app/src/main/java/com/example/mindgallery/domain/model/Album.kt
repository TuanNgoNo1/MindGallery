package com.example.mindgallery.domain.model

import android.net.Uri

data class Album(
    val bucketId: Long,
    val name: String,
    val coverUri: Uri,   // media mới nhất trong bucket
    val count: Int
)
