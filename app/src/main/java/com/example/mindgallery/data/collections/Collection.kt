package com.example.mindgallery.data.collections

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "collections")
data class Collection(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val coverUri: String? = null,  // URI của ảnh đầu tiên trong collection
    val createdAt: Long = System.currentTimeMillis()
)

