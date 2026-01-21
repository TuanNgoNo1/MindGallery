package com.example.mindgallery.data.collections

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CollectionDao {
    
    @Query("SELECT * FROM collections ORDER BY createdAt DESC")
    fun getAllFlow(): Flow<List<Collection>>
    
    @Query("SELECT * FROM collections ORDER BY createdAt DESC")
    suspend fun getAll(): List<Collection>
    
    @Query("SELECT * FROM collections WHERE id = :id")
    suspend fun getById(id: Long): Collection?
    
    @Insert
    suspend fun insert(collection: Collection): Long
    
    @Update
    suspend fun update(collection: Collection)
    
    @Query("DELETE FROM collections WHERE id = :id")
    suspend fun delete(id: Long)
    
    // Media operations
    @Insert
    suspend fun insertMedia(media: CollectionMedia)
    
    @Query("SELECT * FROM collection_media WHERE collectionId = :collectionId ORDER BY addedAt ASC")
    suspend fun getMediaByCollection(collectionId: Long): List<CollectionMedia>
    
    // Lấy coverUri của note được add gần nhất trong collection (dựa trên updatedAt của note)
    // excludeNoteId: ID của note cần loại trừ khỏi kết quả (ví dụ: note đang bị xóa)
    @Query("""
        SELECT n.coverUri 
        FROM notes n
        INNER JOIN collection_media cm ON (
            (cm.noteId IS NOT NULL AND cm.noteId = n.id) OR
            (cm.noteId IS NULL AND n.coverUri = cm.mediaUri)
        )
        WHERE cm.collectionId = :collectionId
          AND n.coverUri IS NOT NULL 
          AND n.coverUri != ''
          AND (:excludeNoteId IS NULL OR n.id != :excludeNoteId)
        ORDER BY n.updatedAt DESC
        LIMIT 1
    """)
    suspend fun getLatestNoteCoverUri(collectionId: Long, excludeNoteId: Long? = null): String?
    
    // Lấy tất cả collections chứa note cụ thể (sử dụng noteId)
    @Query("""
        SELECT DISTINCT c.* 
        FROM collections c
        INNER JOIN collection_media cm ON c.id = cm.collectionId
        WHERE cm.noteId = :noteId
    """)
    suspend fun getCollectionsByNoteId(noteId: Long): List<Collection>
    
    // Lấy tất cả collections chứa mediaUri cụ thể (backward compatible)
    @Query("""
        SELECT DISTINCT c.* 
        FROM collections c
        INNER JOIN collection_media cm ON c.id = cm.collectionId
        WHERE cm.mediaUri = :mediaUri
    """)
    suspend fun getCollectionsByMediaUri(mediaUri: String): List<Collection>
    
    @Query("SELECT COUNT(*) FROM collection_media WHERE collectionId = :collectionId")
    suspend fun getMediaCount(collectionId: Long): Int
    
    @Query("DELETE FROM collection_media WHERE collectionId = :collectionId")
    suspend fun clearMedia(collectionId: Long)
    
    @Query("DELETE FROM collection_media WHERE collectionId = :collectionId AND mediaUri = :mediaUri")
    suspend fun removeMediaFromCollection(collectionId: Long, mediaUri: String)
    
    // Xóa note cụ thể khỏi collection (sử dụng noteId nếu có, fallback về mediaUri)
    @Query("""
        DELETE FROM collection_media 
        WHERE collectionId = :collectionId 
        AND (
            (noteId IS NOT NULL AND noteId = :noteId) OR
            (noteId IS NULL AND mediaUri = :coverUri)
        )
    """)
    suspend fun removeNoteFromCollection(collectionId: Long, noteId: Long, coverUri: String)
    
    // Kiểm tra xem note có trong collection không
    @Query("""
        SELECT COUNT(*) > 0
        FROM collection_media
        WHERE collectionId = :collectionId
        AND (
            (noteId IS NOT NULL AND noteId = :noteId) OR
            (noteId IS NULL AND mediaUri = :coverUri)
        )
    """)
    suspend fun isNoteInCollection(collectionId: Long, noteId: Long, coverUri: String?): Boolean
    
    // Xóa mediaUri khỏi collection khi note bị xóa (chỉ xóa nếu mediaUri không còn được dùng bởi note nào khác)
    @Query("""
        DELETE FROM collection_media 
        WHERE mediaUri = :mediaUri 
        AND NOT EXISTS (
            SELECT 1 FROM notes 
            WHERE coverUri = :mediaUri 
            AND coverUri IS NOT NULL 
            AND coverUri != ''
        )
    """)
    suspend fun removeMediaByUriIfNotUsed(mediaUri: String)
    
    // Get collection with item count - đếm số lượng notes trong collection
    @Query("""
        SELECT c.id, c.name, c.coverUri, c.createdAt,
               COUNT(DISTINCT n.id) as count 
        FROM collections c 
        LEFT JOIN collection_media cm ON c.id = cm.collectionId 
        LEFT JOIN notes n ON (
            (cm.noteId IS NOT NULL AND cm.noteId = n.id) OR
            (cm.noteId IS NULL AND n.coverUri = cm.mediaUri)
        )
        GROUP BY c.id, c.name, c.coverUri, c.createdAt
        ORDER BY c.createdAt DESC
    """)
    fun getCollectionsWithCount(): Flow<List<CollectionWithCount>>
}

data class CollectionWithCount(
    val id: Long,
    val name: String,
    val coverUri: String?,
    val createdAt: Long,
    val count: Int
)

