package com.example.translation

import com.example.engine.impl.LocalDictionary
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class TranslationLanguage(
    val code: String,
    val displayName: String
)

enum class TranslationStatus {
    IDLE,
    DOWNLOADING_MODEL,
    TRANSLATING
}

sealed interface LiveTranslationResult {
    data class Success(
        val translatedText: String,
        val resolvedSourceCode: String,
        val resolvedTargetCode: String
    ) : LiveTranslationResult

    data class Error(
        val message: String,
        val isDownloadOrNetworkError: Boolean = false
    ) : LiveTranslationResult
}

/**
 * On-device ML Kit translation manager supporting automatic language detection ("auto"),
 * dynamic offline model downloads, cached translators, and zero external app redirects.
 */
class TranslationManager {

    val supportedLanguages: List<TranslationLanguage> = listOf(
        TranslationLanguage("vi", "Tiếng Việt"),
        TranslationLanguage("en", "Tiếng Anh"),
        TranslationLanguage("zh", "Tiếng Trung"),
        TranslationLanguage("ja", "Tiếng Nhật"),
        TranslationLanguage("ko", "Tiếng Hàn"),
        TranslationLanguage("fr", "Tiếng Pháp"),
        TranslationLanguage("de", "Tiếng Đức"),
        TranslationLanguage("es", "Tiếng Tây Ban Nha"),
        TranslationLanguage("th", "Tiếng Thái"),
        TranslationLanguage("id", "Tiếng Indonesia")
    )

    val supportedSourceLanguages: List<TranslationLanguage> =
        listOf(TranslationLanguage(AUTO_LANG_CODE, "Tự động")) + supportedLanguages

    val supportedTargetLanguages: List<TranslationLanguage> = supportedLanguages

    private val translatorCache = mutableMapOf<String, Translator>()
    private val cacheLock = Any()

    fun displayNameFor(code: String): String {
        if (code == AUTO_LANG_CODE) return "Tự động"
        return supportedLanguages.firstOrNull { it.code == code }?.displayName ?: code.uppercase(Locale.ROOT)
    }

    fun swapPair(sourceCode: String, targetCode: String): Pair<String, String> {
        val cleanTarget = targetCode.takeIf { it != AUTO_LANG_CODE && it.isNotBlank() } ?: "en"
        return if (sourceCode == AUTO_LANG_CODE || sourceCode.isBlank()) {
            val newTarget = if (cleanTarget == "vi") "en" else "vi"
            cleanTarget to newTarget
        } else if (sourceCode == cleanTarget) {
            val fallback = if (cleanTarget == "vi") "en" else "vi"
            cleanTarget to fallback
        } else {
            cleanTarget to sourceCode
        }
    }

    fun resolveSourceLanguage(
        text: String,
        configuredSource: String,
        targetCode: String
    ): String {
        if (configuredSource != AUTO_LANG_CODE && configuredSource.isNotBlank()) {
            return configuredSource
        }
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            return if (targetCode == "vi") "en" else "vi"
        }

        // Script-based fast detection for CJK / Kana / Hangul / Thai
        for (ch in trimmed) {
            val code = ch.code
            when {
                code in 0x3040..0x30FF -> return "ja"
                code in 0xAC00..0xD7AF || code in 0x1100..0x11FF -> return "ko"
                code in 0x4E00..0x9FFF -> return "zh"
                code in 0x0E00..0x0E7F -> return "th"
            }
        }

        // Vietnamese accented characters immediately identify Vietnamese
        if (trimmed.any { it in VIETNAMESE_ACCENTED_CHARS }) {
            return "vi"
        }

        val words = trimmed.lowercase(Locale.ROOT)
            .split(Regex("[^\\p{L}]+"))
            .filter { it.isNotEmpty() }
        if (words.isEmpty()) {
            return if (targetCode == "vi") "en" else "vi"
        }

        var viHits = 0
        var enHits = 0
        for (word in words) {
            if (LocalDictionary.englishWords.containsKey(word) || word in COMMON_ENGLISH_WORDS) {
                enHits++
            }
            if (LocalDictionary.vietnameseWords.containsKey(word) || word in COMMON_VIETNAMESE_UNACCENTED) {
                viHits++
            }
        }

        return when {
            viHits > enHits -> "vi"
            enHits > viHits -> "en"
            else -> if (targetCode == "vi") "en" else "vi"
        }
    }

    suspend fun isModelDownloaded(langCode: String): Boolean = withContext(Dispatchers.IO) {
        if (langCode == AUTO_LANG_CODE) return@withContext true
        val mlTag = TranslateLanguage.fromLanguageTag(langCode) ?: return@withContext false
        runCatching {
            val downloaded = awaitTask(
                RemoteModelManager.getInstance().getDownloadedModels(TranslateRemoteModel::class.java)
            )
            downloaded.any { it.language == mlTag }
        }.getOrDefault(false)
    }

    suspend fun isLanguagePairReady(sourceCode: String, targetCode: String): Boolean {
        val resolvedSrc = if (sourceCode == AUTO_LANG_CODE) {
            if (targetCode == "vi") "en" else "vi"
        } else {
            sourceCode
        }
        return isModelDownloaded(resolvedSrc) && isModelDownloaded(targetCode)
    }

    suspend fun downloadLanguagePairIfNeeded(sourceCode: String, targetCode: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val resolvedSrc = if (sourceCode == AUTO_LANG_CODE) {
                if (targetCode == "vi") "en" else "vi"
            } else {
                sourceCode
            }
            if (resolvedSrc == targetCode) return@withContext Result.success(Unit)
            val srcTag = TranslateLanguage.fromLanguageTag(resolvedSrc)
                ?: return@withContext Result.failure(IllegalArgumentException("Ngôn ngữ nguồn chưa được hỗ trợ"))
            val dstTag = TranslateLanguage.fromLanguageTag(targetCode)
                ?: return@withContext Result.failure(IllegalArgumentException("Ngôn ngữ đích chưa được hỗ trợ"))

            runCatching {
                val translator = getOrCreateTranslator(srcTag, dstTag)
                val conditions = DownloadConditions.Builder().build()
                awaitTask(translator.downloadModelIfNeeded(conditions))
                Unit
            }
        }

    suspend fun translate(
        text: String,
        sourceCode: String,
        targetCode: String,
        onStatus: ((TranslationStatus) -> Unit)? = null
    ): LiveTranslationResult = withContext(Dispatchers.IO) {
        val cleanText = text.trim()
        val resolvedSrc = resolveSourceLanguage(cleanText, sourceCode, targetCode)
        val cleanTarget = targetCode.takeIf { it != AUTO_LANG_CODE && it.isNotBlank() } ?: "en"

        if (cleanText.isEmpty()) {
            return@withContext LiveTranslationResult.Success("", resolvedSrc, cleanTarget)
        }
        if (resolvedSrc == cleanTarget) {
            return@withContext LiveTranslationResult.Success(cleanText, resolvedSrc, cleanTarget)
        }

        val srcTag = TranslateLanguage.fromLanguageTag(resolvedSrc)
            ?: return@withContext LiveTranslationResult.Error("Ngôn ngữ nguồn ($resolvedSrc) chưa được ML Kit hỗ trợ.")
        val dstTag = TranslateLanguage.fromLanguageTag(cleanTarget)
            ?: return@withContext LiveTranslationResult.Error("Ngôn ngữ đích ($cleanTarget) chưa được ML Kit hỗ trợ.")

        val translator = getOrCreateTranslator(srcTag, dstTag)
        val alreadyReady = isModelDownloaded(resolvedSrc) && isModelDownloaded(cleanTarget)

        if (!alreadyReady) {
            withContext(Dispatchers.Main) {
                onStatus?.invoke(TranslationStatus.DOWNLOADING_MODEL)
            }
            val downloadOutcome = runCatching {
                val conditions = DownloadConditions.Builder().build()
                awaitTask(translator.downloadModelIfNeeded(conditions))
            }
            if (downloadOutcome.isFailure) {
                return@withContext LiveTranslationResult.Error(
                    message = "Chưa tải được gói ngôn ngữ ngoại tuyến. Kiểm tra kết nối mạng và thử lại.",
                    isDownloadOrNetworkError = true
                )
            }
        }

        withContext(Dispatchers.Main) {
            onStatus?.invoke(TranslationStatus.TRANSLATING)
        }

        val translated = runCatching {
            awaitTask(translator.translate(cleanText))
        }
        return@withContext translated.fold(
            onSuccess = { out ->
                LiveTranslationResult.Success(
                    translatedText = out,
                    resolvedSourceCode = resolvedSrc,
                    resolvedTargetCode = cleanTarget
                )
            },
            onFailure = {
                LiveTranslationResult.Error("Không thể dịch văn bản lúc này. Vui lòng thử lại.")
            }
        )
    }

    private fun getOrCreateTranslator(srcTag: String, dstTag: String): Translator {
        val key = "$srcTag->$dstTag"
        synchronized(cacheLock) {
            translatorCache[key]?.let { return it }
            val options = TranslatorOptions.Builder()
                .setSourceLanguage(srcTag)
                .setTargetLanguage(dstTag)
                .build()
            val client = Translation.getClient(options)
            translatorCache[key] = client
            return client
        }
    }

    fun release() {
        synchronized(cacheLock) {
            translatorCache.values.forEach { translator ->
                runCatching { translator.close() }
            }
            translatorCache.clear()
        }
    }

    private suspend fun <T> awaitTask(task: Task<T>): T = suspendCancellableCoroutine { cont ->
        task.addOnSuccessListener { result ->
            if (cont.isActive) cont.resume(result)
        }.addOnFailureListener { e ->
            if (cont.isActive) cont.resumeWithException(e)
        }.addOnCanceledListener {
            cont.cancel()
        }
    }

    companion object {
        const val AUTO_LANG_CODE = "auto"

        private val VIETNAMESE_ACCENTED_CHARS: Set<Char> = (
            "àáảãạăằắẳẵặâầấẩẫậđèéẻẽẹêềếểễệìíỉĩịòóỏõọôồốổỗộơờớởỡợùúủũụưừứửữựỳýỷỹỵ" +
                "ÀÁẢÃẠĂẰẮẲẴẶÂẦẤẨẪẬĐÈÉẺẼẸÊỀẾỂỄỆÌÍỈĨỊÒÓỎÕỌÔỒỐỔỖỘƠỜỚỞỠỢÙÚỦŨỤƯỪỨỬỮỰỲÝỶỸỴ"
            ).toSet()

        private val COMMON_ENGLISH_WORDS = setOf(
            "the", "and", "you", "that", "was", "for", "are", "with", "his", "they",
            "this", "have", "from", "one", "had", "word", "but", "not", "what", "all",
            "were", "when", "your", "can", "said", "there", "use", "each", "which", "she",
            "how", "their", "will", "other", "about", "out", "many", "then", "them", "these",
            "would", "like", "make", "him", "into", "time", "has", "look", "two", "more",
            "hello", "good", "morning", "please", "thank", "thanks", "today", "tomorrow", "meet"
        )

        private val COMMON_VIETNAMESE_UNACCENTED = setOf(
            "xin", "chao", "ban", "toi", "minh", "anh", "chi", "em", "khong", "duoc",
            "nguoi", "nhieu", "lam", "vui", "gap", "cam", "on", "hen", "ngay", "hom",
            "nay", "mai", "chuc", "ngu", "ngon", "nha", "voi", "cua", "cho", "di", "ve"
        )
    }
}
