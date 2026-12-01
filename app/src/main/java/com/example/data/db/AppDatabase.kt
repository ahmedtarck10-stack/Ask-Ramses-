package com.example.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import com.example.data.model.ChatMessageEntity
import com.example.data.model.ChatSession
import com.example.data.model.ChatSessionSummary
import com.example.data.model.RagDocument
import com.example.data.model.RoomMessageSearchHit
import com.example.data.model.SavedBookmarkEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_sessions ORDER BY isPinned DESC, updatedAt DESC")
    fun getAllSessions(): Flow<List<ChatSession>>

    @Query("SELECT * FROM chat_sessions ORDER BY isPinned DESC, updatedAt DESC")
    suspend fun getAllSessionsList(): List<ChatSession>

    @Query("SELECT * FROM chat_sessions WHERE id = :sessionId LIMIT 1")
    suspend fun getSessionById(sessionId: String): ChatSession?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: ChatSession)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSessionIfAbsent(session: ChatSession)

    @Query("SELECT COUNT(*) FROM chat_messages WHERE sessionId = :sessionId")
    suspend fun getMessageCountForSession(sessionId: String): Int

    @Query(
        """
        SELECT s.* FROM chat_sessions s
        WHERE EXISTS (SELECT 1 FROM chat_messages m WHERE m.sessionId = s.id)
        ORDER BY s.isPinned DESC, s.updatedAt DESC
        LIMIT 1
        """
    )
    suspend fun getMostRecentNonEmptySession(): ChatSession?

    @Update
    suspend fun updateSession(session: ChatSession)

    @Query("UPDATE chat_sessions SET title = :title, updatedAt = :updatedAt WHERE id = :sessionId")
    suspend fun updateSessionTitleAndTimestamp(sessionId: String, title: String, updatedAt: Long)

    @Query("UPDATE chat_sessions SET updatedAt = :updatedAt WHERE id = :sessionId")
    suspend fun updateSessionTimestamp(sessionId: String, updatedAt: Long)

    @Query("UPDATE chat_sessions SET title = :title WHERE id = :sessionId")
    suspend fun renameSession(sessionId: String, title: String)

    @Query("UPDATE chat_sessions SET isPinned = :isPinned WHERE id = :sessionId")
    suspend fun setSessionPinned(sessionId: String, isPinned: Boolean)

    @Query("DELETE FROM chat_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: String)

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY timestamp ASC, rowid ASC")
    fun getMessagesForSession(sessionId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY timestamp ASC, rowid ASC")
    suspend fun getMessagesForSessionList(sessionId: String): List<ChatMessageEntity>

    @Query(
        """
        SELECT
            s.id AS sessionId,
            (SELECT COUNT(*) FROM chat_messages m WHERE m.sessionId = s.id) AS messageCount,
            (SELECT m2.text FROM chat_messages m2 WHERE m2.sessionId = s.id ORDER BY m2.timestamp DESC, m2.rowid DESC LIMIT 1) AS lastMessageText,
            (SELECT m3.sender FROM chat_messages m3 WHERE m3.sessionId = s.id ORDER BY m3.timestamp DESC, m3.rowid DESC LIMIT 1) AS lastMessageSender,
            (SELECT m4.timestamp FROM chat_messages m4 WHERE m4.sessionId = s.id ORDER BY m4.timestamp DESC, m4.rowid DESC LIMIT 1) AS lastMessageTimestamp
        FROM chat_sessions s
        """
    )
    fun getAllSessionSummaries(): Flow<List<ChatSessionSummary>>

    @Query(
        """
        SELECT sessionId, id AS messageId, sender, text, timestamp
        FROM chat_messages
        WHERE text LIKE '%' || :query || '%'
        ORDER BY timestamp DESC, rowid DESC
        """
    )
    fun searchMessagesContent(query: String): Flow<List<RoomMessageSearchHit>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity)

    @Update
    suspend fun updateMessage(message: ChatMessageEntity)

    @Query("DELETE FROM chat_messages WHERE sessionId = :sessionId")
    suspend fun deleteMessagesForSession(sessionId: String)

    @Query("DELETE FROM chat_messages WHERE id = :messageId")
    suspend fun deleteMessage(messageId: String)

    @Query("DELETE FROM chat_messages")
    suspend fun clearAllMessages()

    @Query("DELETE FROM chat_sessions")
    suspend fun clearAllSessions()
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM saved_bookmarks ORDER BY timestamp DESC")
    fun getAllBookmarks(): Flow<List<SavedBookmarkEntity>>

    @Query("SELECT * FROM saved_bookmarks ORDER BY timestamp DESC")
    suspend fun getAllBookmarksList(): List<SavedBookmarkEntity>

    @Query("SELECT * FROM saved_bookmarks WHERE messageId = :messageId LIMIT 1")
    suspend fun getBookmarkByMessageId(messageId: String): SavedBookmarkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: SavedBookmarkEntity)

    @Query("DELETE FROM saved_bookmarks WHERE id = :id")
    suspend fun deleteBookmarkById(id: String)

    @Query("DELETE FROM saved_bookmarks WHERE messageId = :messageId")
    suspend fun deleteBookmarkByMessageId(messageId: String)

    @Query("DELETE FROM saved_bookmarks")
    suspend fun clearAllBookmarks()
}

@Dao
interface RagDao {
    @Query("SELECT * FROM rag_documents ORDER BY timestamp DESC")
    fun getAllDocuments(): Flow<List<RagDocument>>

    @Query("SELECT * FROM rag_documents WHERE isEnabled = 1")
    suspend fun getActiveDocuments(): List<RagDocument>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDocument(document: RagDocument)

    @Update
    suspend fun updateDocument(document: RagDocument)

    @Query("DELETE FROM rag_documents WHERE id = :id")
    suspend fun deleteDocument(id: String)

    @Query("SELECT * FROM rag_documents WHERE isEnabled = 1 AND (sourceType = 'PDF_GCS' OR gcsUri LIKE 'gs://%') ORDER BY timestamp ASC")
    suspend fun getActiveCloudPdfBooks(): List<RagDocument>
}

@Database(
    entities = [ChatSession::class, ChatMessageEntity::class, RagDocument::class, SavedBookmarkEntity::class],
    version = 4,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun ragDao(): RagDao
    abstract fun bookmarkDao(): BookmarkDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE rag_documents ADD COLUMN gcsUri TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE rag_documents ADD COLUMN searchStoreName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE rag_documents ADD COLUMN sourceType TEXT NOT NULL DEFAULT 'TEXT'")
                db.execSQL("ALTER TABLE rag_documents ADD COLUMN sizeBytes INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE chat_messages ADD COLUMN groundingSourcesJson TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE chat_messages ADD COLUMN imageBase64 TEXT")
                db.execSQL("ALTER TABLE chat_messages ADD COLUMN responderPersona TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE chat_sessions ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS saved_bookmarks (
                        id TEXT NOT NULL PRIMARY KEY,
                        messageId TEXT NOT NULL,
                        text TEXT NOT NULL,
                        responderPersona TEXT NOT NULL DEFAULT '',
                        timestamp INTEGER NOT NULL,
                        category TEXT NOT NULL DEFAULT ''
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "ramses_ai_database"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
