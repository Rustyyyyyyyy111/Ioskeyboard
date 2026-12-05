package com.example.engine.api

import com.example.data.prefs.VietnameseMethod
import java.text.BreakIterator
import java.text.Normalizer

/**
 * Pure Kotlin interfaces for text processing.
 * Designed with immutable value snapshots so selected engines can be swapped to Rust/JNI later
 * without changing InputMethodService or UI views.
 */
data class CompositionConfig(
    val method: VietnameseMethod = VietnameseMethod.TELEX,
    val modernTonePlacement: Boolean = true
)

data class CompositionResult(
    val composedText: String,
    val rawKeystrokes: String,
    val consumedKey: Boolean
)

interface VietnameseComposer {
    fun processChar(
        currentWord: String,
        rawHistory: String,
        ch: Char,
        config: CompositionConfig
    ): CompositionResult

    fun processBackspace(
        currentWord: String,
        rawHistory: String,
        config: CompositionConfig
    ): CompositionResult

    fun normalizeNfc(text: String): String
}

data class SuggestionCandidate(
    val text: String,
    val isAutocorrect: Boolean = false,
    val isLearned: Boolean = false,
    val score: Double = 0.0,
    val confidence: Float = 0f
)

data class AutocorrectResult(
    val replacement: String?,
    val original: String
)

interface SuggestionEngine {
    fun suggest(
        composingWord: String,
        previousWord: String?,
        learnedWords: Map<String, Int>,
        maxSuggestions: Int = 3
    ): List<SuggestionCandidate>

    fun checkAutocorrect(
        committedWord: String,
        learnedWords: Set<String>
    ): AutocorrectResult
}

data class KeyCoordinate(
    val code: Char,
    val centerX: Float,
    val centerY: Float
)

data class SwipePoint(
    val x: Float,
    val y: Float,
    val timestampMs: Long
)

interface SwipeDecoder {
    fun decode(
        path: List<SwipePoint>,
        keyLayout: List<KeyCoordinate>,
        maxCandidates: Int = 3
    ): List<SuggestionCandidate>
}

object TextTokenizer {
    fun normalizeNfc(input: String): String =
        if (input.isEmpty()) input else Normalizer.normalize(input, Normalizer.Form.NFC)

    /**
     * Returns the number of UTF-16 chars occupied by the final Unicode grapheme cluster
     * (handles ZWJ emoji families, flags, skin-tone modifiers, and combining marks safely).
     */
    fun lastGraphemeCharCount(text: String): Int {
        if (text.isEmpty()) return 0
        val iterator = BreakIterator.getCharacterInstance()
        iterator.setText(text)
        val end = iterator.last()
        val start = iterator.previous()
        return if (start == BreakIterator.DONE) text.length else (end - start).coerceAtLeast(1)
    }

    fun dropLastGrapheme(text: String): String {
        val count = lastGraphemeCharCount(text)
        return if (count <= 0) "" else text.dropLast(count)
    }
}
