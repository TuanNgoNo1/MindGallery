package com.example.mindgallery.data.notes

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.mindgallery.data.collections.Collection
import com.example.mindgallery.data.collections.CollectionMedia
import com.example.mindgallery.data.collections.CollectionDao

@Database(
    entities = [Note::class, NoteMedia::class, Collection::class, CollectionMedia::class],
    version = 4,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
    abstract fun collectionDao(): CollectionDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null
        
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("""
                    CREATE TABLE IF NOT EXISTS collections (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        coverUri TEXT,
                        createdAt INTEGER NOT NULL
                    )
                """)
                database.execSQL("""
                    CREATE TABLE IF NOT EXISTS collection_media (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        collectionId INTEGER NOT NULL,
                        mediaUri TEXT NOT NULL,
                        addedAt INTEGER NOT NULL,
                        FOREIGN KEY(collectionId) REFERENCES collections(id) ON DELETE CASCADE
                    )
                """)
                database.execSQL("CREATE INDEX IF NOT EXISTS index_collection_media_collectionId ON collection_media(collectionId)")
            }
        }
        
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // Thêm index trên coverUri để tối ưu query
                database.execSQL("CREATE INDEX IF NOT EXISTS index_notes_coverUri ON notes(coverUri)")
            }
        }
        
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // Thêm cột noteId vào collection_media để lưu chính xác note nào trong collection
                // Chỉ thêm cột, không cập nhật dữ liệu cũ (sẽ để NULL)
                // Application logic sẽ tự động cập nhật noteId khi thêm note mới vào collection
                // Các records cũ vẫn hoạt động với mediaUri (backward compatible)
                database.execSQL("ALTER TABLE collection_media ADD COLUMN noteId INTEGER")
            }
        }
        
        fun get(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "mindgallery.db"
                )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .fallbackToDestructiveMigration()
                .build().also { INSTANCE = it }
            }
    }
}