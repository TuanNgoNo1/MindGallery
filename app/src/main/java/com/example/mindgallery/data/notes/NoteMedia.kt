package com.example.mindgallery.data.notes

import androidx.room.Entity
import androidx.room.Index

@Entity(
    tableName = "note_media",
    primaryKeys = ["noteId", "uriString"],
    indices = [Index("noteId")]
)
data class NoteMedia(
    val noteId: Long,
    val uriString: String
)