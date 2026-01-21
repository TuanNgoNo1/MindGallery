package com.example.mindgallery.data.collections

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "collection_media",
    foreignKeys = [
        ForeignKey(
            entity = Collection::class,
            parentColumns = ["id"],
            childColumns = ["collectionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("collectionId"),
        Index(value = ["collectionId", "noteId"])
    ]
)
data class CollectionMedia(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val collectionId: Long,
    val mediaUri: String, // Giữ lại để backward compatible và để query coverUri
    val noteId: Long? = null, // Thêm noteId để xác định chính xác note nào trong collection
    val addedAt: Long = System.currentTimeMillis()
)

