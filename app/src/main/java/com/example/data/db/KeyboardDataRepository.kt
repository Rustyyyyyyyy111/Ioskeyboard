package com.example.data.db

import com.example.data.prefs.ClipboardExpiration
import kotlinx.coroutines.flow.Flow
import java.security.MessageDigest

class KeyboardDataRepository(
    private val clipboardDao: ClipboardDao,
    private val quickTextDao: QuickTextDao,
    private val learnedWordDao: LearnedWordDao,
    private val emojiUsageDao: EmojiUsageDao
) {
    val clipboardEntries: Flow<List<ClipboardEntry>> = clipboardDao.observeAll()
    val quickTextSnippets: Flow<List<QuickTextSnippet>> = quickTextDao.observeAll()
    val learnedWords: Flow<List<LearnedWord>> = learnedWordDao.observeAll()
    val recentEmojis: Flow<List<EmojiUsage>> = emojiUsageDao.observeRecent(24)
    val frequentEmojis: Flow<List<EmojiUsage>> = emojiUsageDao.observeFrequent(24)

    fun searchClipboard(query: String): Flow<List<ClipboardEntry>> =
        if (query.isBlank()) clipboardEntries else clipboardDao.search(query.trim())

    fun searchQuickText(query: String): Flow<List<QuickTextSnippet>> =
        if (query.isBlank()) quickTextSnippets else quickTextDao.search(query.trim())

    suspend fun saveClipboardText(
        rawText: String,
        expiration: ClipboardExpiration,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val text = rawText.trim()
        if (text.isEmpty() || text.length > 4000) return
        val hash = sha256(text)
        val expiresAt = expiration.durationMs?.let { nowMs + it }
        val existing = clipboardDao.getAllSnapshot().firstOrNull { it.contentHash == hash }
        val entry = ClipboardEntry(
            id = existing?.id ?: 0L,
            text = text,
            contentHash = hash,
            timestamp = nowMs,
            expiresAt = if (existing?.isPinned == true) null else expiresAt,
            isPinned = existing?.isPinned ?: false
        )
        clipboardDao.upsert(entry)
    }

    suspend fun togglePin(entry: ClipboardEntry, expiration: ClipboardExpiration, nowMs: Long = System.currentTimeMillis()) {
        val nextPinned = !entry.isPinned
        val nextExpires = if (nextPinned) null else expiration.durationMs?.let { nowMs + it }
        clipboardDao.updatePinState(entry.id, nextPinned, nextExpires)
    }

    suspend fun deleteClipboardEntry(id: Long) = clipboardDao.deleteById(id)

    suspend fun clearAllClipboard() = clipboardDao.clearAll()

    suspend fun clearUnpinnedClipboard() = clipboardDao.clearUnpinned()

    suspend fun purgeExpiredClipboard(nowMs: Long = System.currentTimeMillis()): Int =
        clipboardDao.deleteExpired(nowMs)

    suspend fun getClipboardSnapshot(): List<ClipboardEntry> = clipboardDao.getAllSnapshot()

    suspend fun addOrUpdateQuickText(snippet: QuickTextSnippet) {
        val clean = snippet.copy(
            title = snippet.title.trim().ifEmpty { snippet.content.trim().take(28) },
            content = snippet.content.trim(),
            category = snippet.category.trim().ifEmpty { "Chung" },
            updatedAt = System.currentTimeMillis()
        )
        if (clean.content.isEmpty()) return
        if (clean.id == 0L) quickTextDao.insert(clean) else quickTextDao.update(clean)
    }

    suspend fun deleteQuickText(id: Long) = quickTextDao.deleteById(id)

    suspend fun getQuickTextSnapshot(): List<QuickTextSnippet> = quickTextDao.getAllSnapshot()

    suspend fun recordLearnedWord(word: String, locale: String, nowMs: Long = System.currentTimeMillis()) {
        val clean = word.trim()
        if (clean.length < 2 || clean.length > 40 || clean.any { it.isDigit() }) return
        val existing = learnedWordDao.getWord(clean, locale)
        val updated = LearnedWord(
            word = clean,
            locale = locale,
            frequency = (existing?.frequency ?: 0) + 1,
            lastUsedAt = nowMs
        )
        learnedWordDao.upsert(updated)
    }

    suspend fun findLearnedWords(prefix: String, limit: Int = 8): List<LearnedWord> =
        if (prefix.isBlank()) emptyList() else learnedWordDao.findByPrefix(prefix, limit)

    suspend fun clearLearnedWords() = learnedWordDao.clearAll()

    suspend fun recordEmojiUsage(emoji: String, nowMs: Long = System.currentTimeMillis()) {
        if (emoji.isBlank()) return
        val existing = emojiUsageDao.getByEmoji(emoji)
        emojiUsageDao.upsert(
            EmojiUsage(
                emoji = emoji,
                count = (existing?.count ?: 0) + 1,
                lastUsedAt = nowMs
            )
        )
    }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
