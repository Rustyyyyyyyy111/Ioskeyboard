package com.example.translation

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri

data class TranslationLanguage(
    val code: String,
    val displayName: String
)

sealed interface TranslateLaunchResult {
    data object OpenedApp : TranslateLaunchResult
    data object OpenedWeb : TranslateLaunchResult
    data class Unavailable(val message: String) : TranslateLaunchResult
}

/**
 * Lightweight Google Translate handoff manager (no bundled offline dictionaries).
 * Opens the Google Translate app if installed, or falls back safely to translate.google.com
 * in the default browser without touching or discarding typed user text.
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

    fun buildTranslateWebUri(
        text: String,
        sourceCode: String,
        targetCode: String
    ): Uri {
        val cleanText = text.trim()
        val builder = GOOGLE_TRANSLATE_WEB_URL.toUri()
            .buildUpon()
            .appendQueryParameter("sl", sourceCode.ifBlank { "auto" })
            .appendQueryParameter("tl", targetCode.ifBlank { "en" })
            .appendQueryParameter("op", "translate")
        if (cleanText.isNotEmpty()) {
            builder.appendQueryParameter("text", cleanText)
        }
        return builder.build()
    }

    fun createAppIntent(
        text: String,
        sourceCode: String,
        targetCode: String
    ): Intent {
        val uri = buildTranslateWebUri(text, sourceCode, targetCode)
        return Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage(GOOGLE_TRANSLATE_PACKAGE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun createWebFallbackIntent(
        text: String,
        sourceCode: String,
        targetCode: String
    ): Intent {
        val uri = buildTranslateWebUri(text, sourceCode, targetCode)
        return Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun isGoogleTranslateInstalled(context: Context): Boolean {
        val pm = context.packageManager ?: return false
        return runCatching {
            val probe = Intent(Intent.ACTION_VIEW, buildTranslateWebUri("", "vi", "en")).apply {
                setPackage(GOOGLE_TRANSLATE_PACKAGE)
            }
            probe.resolveActivity(pm) != null || pm.getLaunchIntentForPackage(GOOGLE_TRANSLATE_PACKAGE) != null
        }.getOrDefault(false)
    }

    fun openGoogleTranslate(
        context: Context,
        text: String,
        sourceCode: String,
        targetCode: String
    ): TranslateLaunchResult {
        val pm = context.packageManager
        val appIntent = createAppIntent(text, sourceCode, targetCode)
        val hasAppTarget = pm != null && appIntent.resolveActivity(pm) != null
        if (hasAppTarget) {
            try {
                context.startActivity(appIntent)
                return TranslateLaunchResult.OpenedApp
            } catch (_: ActivityNotFoundException) {
                // Fall through to browser handoff
            } catch (_: SecurityException) {
                // Fall through to browser handoff
            }
        }

        val webIntent = createWebFallbackIntent(text, sourceCode, targetCode)
        val hasBrowser = pm != null && webIntent.resolveActivity(pm) != null
        if (hasBrowser) {
            try {
                context.startActivity(webIntent)
                return TranslateLaunchResult.OpenedWeb
            } catch (_: ActivityNotFoundException) {
                // Handled below
            } catch (_: SecurityException) {
                // Handled below
            }
        }

        return TranslateLaunchResult.Unavailable(
            "Chưa tìm thấy ứng dụng Google Dịch hoặc trình duyệt để mở trang dịch."
        )
    }

    fun displayNameFor(code: String): String =
        supportedLanguages.firstOrNull { it.code == code }?.displayName ?: code.uppercase()

    companion object {
        const val GOOGLE_TRANSLATE_PACKAGE = "com.google.android.apps.translate"
        const val GOOGLE_TRANSLATE_WEB_URL = "https://translate.google.com/"
    }
}
