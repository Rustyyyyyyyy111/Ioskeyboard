package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ClipboardDao {
    @Query("SELECT * FROM clipboard_entries ORDER BY isPinned DESC, timestamp DESC")
    fun observeAll(): Flow<List<ClipboardEntry>>

    @Query("SELECT * FROM clipboard_entries ORDER BY isPinned DESC, timestamp DESC")
    suspend fun getAllSnapshot(): List<ClipboardEntry>

    @Query(
        "SELECT * FROM clipboard_entries WHERE text LIKE '%' || :query || '%' ORDER BY isPinned DESC, timestamp DESC"
    )
    fun search(query: String): Flow<List<ClipboardEntry>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: ClipboardEntry): Long

    @Query("UPDATE clipboard_entries SET isPinned = :pinned, expiresAt = :expiresAt WHERE id = :id")
    suspend fun updatePinState(id: Long, pinned: Boolean, expiresAt: Long?)

    @Query("DELETE FROM clipboard_entries WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM clipboard_entries WHERE isPinned = 0")
    suspend fun clearUnpinned()

    @Query("DELETE FROM clipboard_entries")
    suspend fun clearAll()

    @Query("DELETE FROM clipboard_entries WHERE isPinned = 0 AND expiresAt IS NOT NULL AND expiresAt <= :nowMs")
    suspend fun deleteExpired(nowMs: Long): Int
}

@Dao
interface QuickTextDao {
    @Query("SELECT * FROM quick_text_snippets ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<QuickTextSnippet>>

    @Query("SELECT * FROM quick_text_snippets ORDER BY updatedAt DESC")
    suspend fun getAllSnapshot(): List<QuickTextSnippet>

    @Query(
        "SELECT * FROM quick_text_snippets WHERE title LIKE '%' || :query || '%' OR content LIKE '%' || :query || '%' OR category LIKE '%' || :query || '%' ORDER BY updatedAt DESC"
    )
    fun search(query: String): Flow<List<QuickTextSnippet>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(snippet: QuickTextSnippet): Long

    @Update
    suspend fun update(snippet: QuickTextSnippet)

    @Query("DELETE FROM quick_text_snippets WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface LearnedWordDao {
    @Query("SELECT * FROM learned_words ORDER BY frequency DESC, lastUsedAt DESC")
    fun observeAll(): Flow<List<LearnedWord>>

    @Query("SELECT * FROM learned_words WHERE word LIKE :prefix || '%' ORDER BY frequency DESC LIMIT :limit")
    suspend fun findByPrefix(prefix: String, limit: Int = 10): List<LearnedWord>

    @Query("SELECT * FROM learned_words WHERE word = :word AND locale = :locale LIMIT 1")
    suspend fun getWord(word: String, locale: String): LearnedWord?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(word: LearnedWord)

    @Query("DELETE FROM learned_words")
    suspend fun clearAll()
}

@Dao
interface EmojiUsageDao {
    @Query("SELECT * FROM emoji_usage ORDER BY lastUsedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 24): Flow<List<EmojiUsage>>

    @Query("SELECT * FROM emoji_usage ORDER BY count DESC, lastUsedAt DESC LIMIT :limit")
    fun observeFrequent(limit: Int = 24): Flow<List<EmojiUsage>>

    @Query("SELECT * FROM emoji_usage WHERE emoji = :emoji LIMIT 1")
    suspend fun getByEmoji(emoji: String): EmojiUsage?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(usage: EmojiUsage)

    @Query("DELETE FROM emoji_usage")
    suspend fun clearAll()
}
