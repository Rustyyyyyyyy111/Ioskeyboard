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
     * Returns the number of UTF-16 chars occupied by the final Unicode grapheme cluster.
     * Combines BreakIterator with explicit UAX #29 extended grapheme rules (ZWJ sequences,
     * regional indicator flag pairs, Fitzpatrick skin-tone modifiers, variation selectors,
     * keycaps, tag sequences, and combining marks) so behavior is deterministic across both
     * desktop JVM CI environments and Android ICU runtimes.
     */
    fun lastGraphemeCharCount(text: String): Int {
        if (text.isEmpty()) return 0

        val uaxStart = findLastExtendedGraphemeStart(text)
        val uaxCount = (text.length - uaxStart).coerceAtLeast(1)

        val iterator = BreakIterator.getCharacterInstance()
        iterator.setText(text)
        val end = iterator.last()
        val biStart = iterator.previous()
        val biCount = if (biStart == BreakIterator.DONE) text.length else (end - biStart).coerceAtLeast(1)

        return maxOf(uaxCount, biCount)
    }

    fun dropLastGrapheme(text: String): String {
        val count = lastGraphemeCharCount(text)
        return if (count <= 0) "" else text.dropLast(count)
    }

    private fun findLastExtendedGraphemeStart(text: String): Int {
        var cursor = text.length
        var curCp = Character.codePointBefore(text, cursor)
        cursor -= Character.charCount(curCp)

        if (cursor == 0) return 0

        // Handle CRLF (GB3)
        if (curCp == '\n'.code && Character.codePointBefore(text, cursor) == '\r'.code) {
            return cursor - 1
        }

        // Track regional indicator pairs (GB12/GB13)
        if (isRegionalIndicator(curCp)) {
            var runStart = cursor
            var riCount = 1
            while (runStart > 0) {
                val prev = Character.codePointBefore(text, runStart)
                if (!isRegionalIndicator(prev)) break
                runStart -= Character.charCount(prev)
                riCount++
            }
            return if (riCount % 2 == 0) {
                cursor - Character.charCount(Character.codePointBefore(text, cursor))
            } else {
                cursor
            }
        }

        while (cursor > 0) {
            val prevCp = Character.codePointBefore(text, cursor)
            val prevLen = Character.charCount(prevCp)

            if (isGraphemeJoinerOrExtend(curCp)) {
                if (prevCp == '\r'.code || prevCp == '\n'.code) break
                cursor -= prevLen
                curCp = prevCp
                continue
            }

            if (prevCp == 0x200D && cursor - prevLen > 0 && !isLineBreakOrControl(curCp)) {
                // Consume ZWJ (GB11) and continue backward through the joined emoji base + modifiers
                cursor -= prevLen
                curCp = Character.codePointBefore(text, cursor)
                cursor -= Character.charCount(curCp)
                continue
            }

            break
        }

        return cursor
    }

    private fun isGraphemeJoinerOrExtend(cp: Int): Boolean {
        if (cp == 0x200D || cp == 0x200C) return true
        if (cp == 0xFE0E || cp == 0xFE0F) return true
        if (cp == 0x20E3) return true
        if (cp in 0x1F3FB..0x1F3FF) return true
        if (cp in 0xE0020..0xE007F) return true
        if (cp in 0xE0100..0xE01EF) return true
        return when (Character.getType(cp)) {
            Character.NON_SPACING_MARK.toInt(),
            Character.ENCLOSING_MARK.toInt(),
            Character.COMBINING_SPACING_MARK.toInt() -> true
            else -> false
        }
    }

    private fun isRegionalIndicator(cp: Int): Boolean = cp in 0x1F1E6..0x1F1FF

    private fun isLineBreakOrControl(cp: Int): Boolean =
        cp == '\r'.code || cp == '\n'.code || Character.isISOControl(cp)
}
