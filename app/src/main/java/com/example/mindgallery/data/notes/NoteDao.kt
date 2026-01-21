package com.example.mindgallery.data.notes

import androidx.room.*
import kotlinx.coroutines.flow.Flow

data class NoteWithCover(
    val id: Long,
    val title: String,
    val content: String,
    val tags: String?,
    val coverUri: String?,
    val updatedAt: Long
)

@Dao
interface NoteDao {
    @Insert suspend fun insert(note: Note): Long
    @Update suspend fun update(note: Note)
    @Delete suspend fun delete(note: Note)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMedias(items: List<NoteMedia>)

    @Query("DELETE FROM note_media WHERE noteId = :noteId")
    suspend fun clearMedias(noteId: Long)

    @Query("SELECT * FROM notes ORDER BY updatedAt DESC")
    fun getAllFlow(): Flow<List<Note>>

    @Query("SELECT * FROM notes ORDER BY updatedAt DESC")
    suspend fun getAll(): List<Note>
    
    @Query("SELECT * FROM notes WHERE id = :id")
    suspend fun getById(id: Long): Note?
    
    @Query("SELECT uriString FROM note_media WHERE noteId = :noteId")
    suspend fun mediaOf(noteId: Long): List<String>
    
    // Get notes by collection
    // Ưu tiên sử dụng noteId nếu có, fallback về coverUri để backward compatible
    @Query("""
        SELECT DISTINCT n.* FROM notes n
        INNER JOIN collection_media cm ON (
            (cm.noteId IS NOT NULL AND cm.noteId = n.id) OR
            (cm.noteId IS NULL AND n.coverUri = cm.mediaUri)
        )
        WHERE cm.collectionId = :collectionId
        ORDER BY n.updatedAt DESC
    """)
    fun getNotesByCollectionFlow(collectionId: Long): Flow<List<Note>>
}