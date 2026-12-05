package com.example.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "clipboard_entries",
    indices = [Index(value = ["contentHash"], unique = true)]
)
data class ClipboardEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val contentHash: String,
    val timestamp: Long,
    val expiresAt: Long?,
    val isPinned: Boolean = false
)

@Entity(tableName = "quick_text_snippets")
data class QuickTextSnippet(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String,
    val category: String = "General",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "learned_words",
    primaryKeys = ["word", "locale"]
)
data class LearnedWord(
    val word: String,
    val locale: String,
    val frequency: Int = 1,
    val lastUsedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "emoji_usage")
data class EmojiUsage(
    @PrimaryKey val emoji: String,
    val count: Int = 1,
    val lastUsedAt: Long = System.currentTimeMillis()
)
