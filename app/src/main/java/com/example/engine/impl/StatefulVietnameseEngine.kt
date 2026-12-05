package com.example.engine.impl

import com.example.data.prefs.VietnameseMethod
import com.example.engine.api.CompositionConfig
import com.example.engine.api.CompositionResult
import com.example.engine.api.TextTokenizer
import com.example.engine.api.VietnameseComposer

/**
 * Stateful Vietnamese Telex & VNI syllable input engine in pure Kotlin,
 * modeled after OpenKey Vietnamese orthographic & syllable composition rules:
 * - Parses [Onset (incl. qu, gi) + VowelCluster + Coda] cleanly.
 * - Enforces valid Vietnamese phonotactics (onsets, vowel clusters, codas) so English words
 *   and mixed Vietnamese-English sentences remain intact.
 * - Supports modern ("hoà", "thuỷ") and traditional ("hòa", "thủy") tone placement.
 * - Supports OpenKey uơ/ươ distinction ("huơ", "thuở", "quơ" vs. "thương", "nước", "người", "rượu").
 * - Supports immediate & deferred modifiers after codas, repeated-key escapes, tone clearing,
 *   uppercase preservation, Backspace tone/syllable rebalancing, and NFC Unicode output.
 */
class StatefulVietnameseEngine : VietnameseComposer {

    enum class Tone { NONE, ACUTE, GRAVE, HOOK, TILDE, DOT }
    enum class VowelShape { PLAIN, CIRCUMFLEX, BREVE, HORN }

    private data class VowelInfo(val base: Char, val shape: VowelShape, val tone: Tone)

    private data class ParsedSyllable(
        val onset: String,
        val vowels: String,
        val coda: String
    )

    override fun normalizeNfc(text: String): String = TextTokenizer.normalizeNfc(text)

    override fun processChar(
        currentWord: String,
        rawHistory: String,
        ch: Char,
        config: CompositionConfig
    ): CompositionResult {
        val nextRaw = rawHistory + ch
        if (config.method == VietnameseMethod.OFF) {
            return CompositionResult(
                composedText = normalizeNfc(currentWord + ch),
                rawKeystrokes = nextRaw,
                consumedKey = false
            )
        }

        val normalizedWord = normalizeNfc(currentWord)
        if (normalizedWord.isEmpty()) {
            return CompositionResult(ch.toString(), nextRaw, consumedKey = false)
        }

        if (!ch.isLetterOrDigit()) {
            return CompositionResult(normalizeNfc(normalizedWord + ch), nextRaw, consumedKey = false)
        }

        val result = when (config.method) {
            VietnameseMethod.TELEX -> processTelex(normalizedWord, rawHistory, ch, config)
            VietnameseMethod.VNI -> processVni(normalizedWord, rawHistory, ch, config)
            VietnameseMethod.OFF -> null
        }
        if (result != null) return result

        val candidate = normalizeNfc(normalizedWord + ch)
        if (ch.isLetter()) {
            // Upgrade 'uơ' -> 'ươ' once a valid coda or trailing 'i'/'u' arrives (e.g. 'thuơ'+'ng' -> 'thương', 'mươ'+'i' -> 'mười')
            val upgradedUo = upgradeCompoundUoIfNeeded(candidate, config.modernTonePlacement)
            if (upgradedUo != null) {
                return CompositionResult(
                    composedText = upgradedUo,
                    rawKeystrokes = nextRaw,
                    consumedKey = false
                )
            }

            // Re-balance tone placement when extending a toned vowel cluster with a valid Vietnamese coda
            val rebalanced = rebalanceToneAfterCodaAppend(candidate, config.modernTonePlacement)
            if (rebalanced != null) {
                return CompositionResult(
                    composedText = rebalanced,
                    rawKeystrokes = nextRaw,
                    consumedKey = false
                )
            }
        }

        return CompositionResult(
            composedText = candidate,
            rawKeystrokes = nextRaw,
            consumedKey = false
        )
    }

    override fun processBackspace(
        currentWord: String,
        rawHistory: String,
        config: CompositionConfig
    ): CompositionResult {
        if (currentWord.isEmpty()) {
            return CompositionResult("", "", consumedKey = false)
        }
        val shortened = TextTokenizer.dropLastGrapheme(normalizeNfc(currentWord))
        val shortenedRaw = if (rawHistory.isNotEmpty()) rawHistory.dropLast(1) else shortened
        if (shortened.isEmpty()) {
            return CompositionResult("", "", consumedKey = true)
        }
        val parsed = parseSyllable(shortened)
        val rebalanced = if (parsed != null && parsed.vowels.isNotEmpty()) {
            val activeTone = extractTone(parsed.vowels)
            if (activeTone != Tone.NONE) {
                val strippedVowels = stripTones(parsed.vowels)
                val placed = applyToneToVowels(strippedVowels, activeTone, parsed.coda.isNotEmpty(), config.modernTonePlacement)
                parsed.onset + placed + parsed.coda
            } else {
                shortened
            }
        } else {
            shortened
        }
        return CompositionResult(
            composedText = normalizeNfc(rebalanced),
            rawKeystrokes = shortenedRaw,
            consumedKey = true
        )
    }

    private fun processTelex(
        word: String,
        rawHistory: String,
        ch: Char,
        config: CompositionConfig
    ): CompositionResult? {
        val lower = ch.lowercaseChar()
        val nextRaw = rawHistory + ch
        val parsed = parseSyllable(word) ?: return null

        // 1. Handle d -> đ (and đ + d -> dd escape)
        if (lower == 'd') {
            val onsetLower = parsed.onset.lowercase()
            if (onsetLower == "d" && parsed.vowels.isEmpty() && parsed.coda.isEmpty()) {
                val isUpper = parsed.onset[0].isUpperCase()
                return CompositionResult(
                    composedText = if (isUpper) "Đ" else "đ",
                    rawKeystrokes = nextRaw,
                    consumedKey = true
                )
            }
            if (onsetLower == "d" &&
                parsed.vowels.isNotEmpty() &&
                isValidBaseVowelCluster(parsed.vowels) &&
                isValidCodaOrEmpty(parsed.coda)
            ) {
                val isUpper = parsed.onset[0].isUpperCase()
                val replacedOnset = if (isUpper) "Đ" else "đ"
                return CompositionResult(
                    composedText = normalizeNfc(replacedOnset + parsed.vowels + parsed.coda),
                    rawKeystrokes = nextRaw,
                    consumedKey = true
                )
            }
            if (onsetLower == "đ") {
                val isUpper = parsed.onset[0].isUpperCase()
                val reverted = (if (isUpper) "D" else "d") + parsed.vowels + parsed.coda + ch
                return CompositionResult(
                    composedText = normalizeNfc(reverted),
                    rawKeystrokes = nextRaw,
                    consumedKey = true
                )
            }
            if (shouldRevertInvalidEnglishCoda(parsed, rawHistory, ch)) {
                return CompositionResult(rawHistory + ch, nextRaw, consumedKey = false)
            }
            return null
        }

        // 2. Tone keys: s, f, r, x, j, z
        val toneForKey = telexToneFor(lower)
        if (toneForKey != null || lower == 'z') {
            if (parsed.vowels.isEmpty()) return null
            if (!isPlausibleVietnameseForTone(parsed)) {
                if (shouldRevertInvalidEnglishCoda(parsed, rawHistory, ch)) {
                    return CompositionResult(rawHistory + ch, nextRaw, consumedKey = false)
                }
                return null
            }

            val existingTone = extractTone(parsed.vowels)
            if (lower == 'z') {
                if (existingTone != Tone.NONE) {
                    val cleared = parsed.onset + stripTones(parsed.vowels) + parsed.coda
                    return CompositionResult(normalizeNfc(cleared), nextRaw, consumedKey = true)
                }
                return null
            }

            if (toneForKey != null) {
                // Repeated same tone key -> escape (remove tone and append literal key)
                if (existingTone == toneForKey) {
                    val escaped = parsed.onset + stripTones(parsed.vowels) + parsed.coda + ch
                    return CompositionResult(normalizeNfc(escaped), nextRaw, consumedKey = true)
                }
                val stripped = stripTones(parsed.vowels)
                val toned = applyToneToVowels(stripped, toneForKey, parsed.coda.isNotEmpty(), config.modernTonePlacement)
                return CompositionResult(
                    composedText = normalizeNfc(parsed.onset + toned + parsed.coda),
                    rawKeystrokes = nextRaw,
                    consumedKey = true
                )
            }
        }

        // 3. Vowel shape modifiers: a->â, e->ê, o->ô (immediate adjacent OR deferred after valid coda)
        if (lower in charArrayOf('a', 'e', 'o') &&
            parsed.vowels.isNotEmpty() &&
            isPlausibleVietnameseOnset(parsed.onset) &&
            isValidCodaOrEmpty(parsed.coda)
        ) {
            val activeTone = extractTone(parsed.vowels)
            val chars = parsed.vowels.toCharArray()
            val canApplyDeferred = parsed.coda.isEmpty() || !isEnglishTwoSyllableCollision(rawHistory + ch)
            if (canApplyDeferred) {
                for (i in chars.indices.reversed()) {
                    val info = decodeVowel(chars[i]) ?: continue
                    if (info.base != lower) continue
                    if (parsed.coda.isNotEmpty() && i != chars.lastIndex && parsed.vowels.length > 2) continue
                    val isUpper = chars[i].isUpperCase()
                    if (info.shape == VowelShape.CIRCUMFLEX) {
                        chars[i] = encodeVowel(lower, VowelShape.PLAIN, Tone.NONE, isUpper)
                        val newVowels = String(chars)
                        val retoned = if (activeTone != Tone.NONE) {
                            applyToneToVowels(stripTones(newVowels), activeTone, parsed.coda.isNotEmpty(), config.modernTonePlacement)
                        } else newVowels
                        return CompositionResult(
                            composedText = normalizeNfc(parsed.onset + retoned + parsed.coda + ch),
                            rawKeystrokes = nextRaw,
                            consumedKey = true
                        )
                    } else if (info.shape == VowelShape.PLAIN) {
                        chars[i] = encodeVowel(lower, VowelShape.CIRCUMFLEX, Tone.NONE, isUpper)
                        val newVowels = String(chars)
                        val retoned = if (activeTone != Tone.NONE) {
                            applyToneToVowels(stripTones(newVowels), activeTone, parsed.coda.isNotEmpty(), config.modernTonePlacement)
                        } else newVowels
                        return CompositionResult(
                            composedText = normalizeNfc(parsed.onset + retoned + parsed.coda),
                            rawKeystrokes = nextRaw,
                            consumedKey = true
                        )
                    }
                }
            }
        }

        // 4. Breve / Horn modifier 'w'
        if (lower == 'w' &&
            parsed.vowels.isNotEmpty() &&
            isPlausibleVietnameseOnset(parsed.onset) &&
            isValidCodaOrEmpty(parsed.coda)
        ) {
            val modified = applyHornOrBreveW(parsed, ch, config.modernTonePlacement)
            if (modified != null) {
                return CompositionResult(normalizeNfc(modified), nextRaw, consumedKey = true)
            }
        }

        // 5. Revert accented sequence back to ASCII when appending a non-Vietnamese coda
        if (shouldRevertInvalidEnglishCoda(parsed, rawHistory, ch)) {
            return CompositionResult(rawHistory + ch, nextRaw, consumedKey = false)
        }

        return null
    }

    private fun upgradeCompoundUoIfNeeded(word: String, modernTone: Boolean): String? {
        val parsed = parseSyllable(word) ?: return null
        if (!isPlausibleVietnameseOnset(parsed.onset) || !isValidCodaOrEmpty(parsed.coda)) return null
        val chars = parsed.vowels.toCharArray()
        if (chars.size < 2) return null

        val activeTone = extractTone(parsed.vowels)
        var changed = false
        for (i in 0 until chars.size - 1) {
            val first = decodeVowel(chars[i]) ?: continue
            val second = decodeVowel(chars[i + 1]) ?: continue
            if (first.base == 'u' && first.shape == VowelShape.PLAIN &&
                second.base == 'o' && second.shape == VowelShape.HORN
            ) {
                val hasTrailingVowelIU = (i + 2 < chars.size) && (decodeVowel(chars[i + 2])?.base in setOf('i', 'u'))
                if (parsed.coda.isNotEmpty() || hasTrailingVowelIU) {
                    chars[i] = encodeVowel('u', VowelShape.HORN, Tone.NONE, chars[i].isUpperCase())
                    changed = true
                }
            }
        }
        if (!changed) return null

        val newVowels = String(chars)
        val retoned = if (activeTone != Tone.NONE) {
            applyToneToVowels(stripTones(newVowels), activeTone, parsed.coda.isNotEmpty(), modernTone)
        } else newVowels
        return normalizeNfc(parsed.onset + retoned + parsed.coda)
    }

    private fun shouldRevertInvalidEnglishCoda(
        parsed: ParsedSyllable,
        rawHistory: String,
        ch: Char
    ): Boolean {
        if (parsed.vowels.isEmpty() || !ch.isLetter()) return false
        if (parsed.coda.isEmpty() && isVowel(ch)) return false
        val hasDiacritic = extractTone(parsed.vowels) != Tone.NONE || hasShapedVowel(parsed.vowels)
        if (!hasDiacritic) return false
        val candidateCoda = parsed.coda + ch
        if (isValidCodaOrEmpty(candidateCoda)) return false
        return rawHistory.all { it.isLetter() && it.code < 128 }
    }

    private fun rebalanceToneAfterCodaAppend(word: String, modernTone: Boolean): String? {
        val parsed = parseSyllable(word) ?: return null
        if (parsed.vowels.length < 2 || parsed.coda.isEmpty()) return null
        if (!isPlausibleVietnameseForTone(parsed)) return null
        val activeTone = extractTone(parsed.vowels)
        if (activeTone == Tone.NONE) return null
        val stripped = stripTones(parsed.vowels)
        val retoned = applyToneToVowels(stripped, activeTone, hasCoda = true, modernTone = modernTone)
        val result = normalizeNfc(parsed.onset + retoned + parsed.coda)
        return if (result != word) result else null
    }

    private fun hasShapedVowel(vowels: String): Boolean =
        vowels.any { c ->
            val info = decodeVowel(c)
            info != null && info.shape != VowelShape.PLAIN
        }

    private fun isPlausibleVietnameseOnset(onset: String): Boolean {
        val lower = onset.lowercase()
        return lower.isEmpty() || lower in VALID_ONSETS
    }

    private fun isValidBaseVowelCluster(vowels: String): Boolean {
        val base = buildString(vowels.length) {
            for (c in vowels) {
                val info = decodeVowel(c) ?: return false
                append(info.base)
            }
        }
        return base in VALID_BASE_VOWEL_CLUSTERS
    }

    private fun isEnglishTwoSyllableCollision(candidate: String): Boolean =
        candidate.lowercase() in ENGLISH_CIRCUMFLEX_COLLISIONS

    private fun processVni(
        word: String,
        rawHistory: String,
        ch: Char,
        config: CompositionConfig
    ): CompositionResult? {
        if (!ch.isDigit()) return null
        val nextRaw = rawHistory + ch
        val parsed = parseSyllable(word) ?: return null

        return when (ch) {
            '0' -> {
                val tone = extractTone(parsed.vowels)
                if (tone != Tone.NONE) {
                    val cleared = parsed.onset + stripTones(parsed.vowels) + parsed.coda
                    CompositionResult(normalizeNfc(cleared), nextRaw, consumedKey = true)
                } else null
            }
            '1', '2', '3', '4', '5' -> {
                if (parsed.vowels.isEmpty() || !isPlausibleVietnameseForTone(parsed)) return null
                val tone = vniToneFor(ch) ?: return null
                val existing = extractTone(parsed.vowels)
                if (existing == tone) {
                    val escaped = parsed.onset + stripTones(parsed.vowels) + parsed.coda + ch
                    CompositionResult(normalizeNfc(escaped), nextRaw, consumedKey = true)
                } else {
                    val toned = applyToneToVowels(stripTones(parsed.vowels), tone, parsed.coda.isNotEmpty(), config.modernTonePlacement)
                    CompositionResult(normalizeNfc(parsed.onset + toned + parsed.coda), nextRaw, consumedKey = true)
                }
            }
            '6' -> applyVniShape(parsed, setOf('a', 'e', 'o'), VowelShape.CIRCUMFLEX, ch, nextRaw, config.modernTonePlacement)
            '7' -> {
                val modified = applyHornToVowels(parsed, ch, config.modernTonePlacement) ?: return null
                CompositionResult(normalizeNfc(modified), nextRaw, consumedKey = true)
            }
            '8' -> applyVniShape(parsed, setOf('a'), VowelShape.BREVE, ch, nextRaw, config.modernTonePlacement)
            '9' -> {
                val onsetLower = parsed.onset.lowercase()
                when (onsetLower) {
                    "d" -> {
                        val isUpper = parsed.onset[0].isUpperCase()
                        val rep = if (isUpper) "Đ" else "đ"
                        CompositionResult(normalizeNfc(rep + parsed.vowels + parsed.coda), nextRaw, consumedKey = true)
                    }
                    "đ" -> {
                        val isUpper = parsed.onset[0].isUpperCase()
                        val rep = if (isUpper) "D" else "d"
                        CompositionResult(normalizeNfc(rep + parsed.vowels + parsed.coda + ch), nextRaw, consumedKey = true)
                    }
                    else -> null
                }
            }
            else -> null
        }
    }

    private fun applyVniShape(
        parsed: ParsedSyllable,
        targets: Set<Char>,
        targetShape: VowelShape,
        digit: Char,
        nextRaw: String,
        modernTone: Boolean
    ): CompositionResult? {
        if (parsed.vowels.isEmpty()) return null
        val activeTone = extractTone(parsed.vowels)
        val chars = parsed.vowels.toCharArray()
        for (i in chars.indices.reversed()) {
            val info = decodeVowel(chars[i]) ?: continue
            if (info.base in targets) {
                val isUpper = chars[i].isUpperCase()
                return if (info.shape == targetShape) {
                    chars[i] = encodeVowel(info.base, VowelShape.PLAIN, Tone.NONE, isUpper)
                    val newV = String(chars)
                    val retoned = if (activeTone != Tone.NONE) applyToneToVowels(stripTones(newV), activeTone, parsed.coda.isNotEmpty(), modernTone) else newV
                    CompositionResult(normalizeNfc(parsed.onset + retoned + parsed.coda + digit), nextRaw, consumedKey = true)
                } else {
                    chars[i] = encodeVowel(info.base, targetShape, Tone.NONE, isUpper)
                    val newV = String(chars)
                    val retoned = if (activeTone != Tone.NONE) applyToneToVowels(stripTones(newV), activeTone, parsed.coda.isNotEmpty(), modernTone) else newV
                    CompositionResult(normalizeNfc(parsed.onset + retoned + parsed.coda), nextRaw, consumedKey = true)
                }
            }
        }
        return null
    }

    private fun applyHornOrBreveW(parsed: ParsedSyllable, key: Char, modernTone: Boolean): String? {
        val chars = parsed.vowels.toCharArray()
        val activeTone = extractTone(parsed.vowels)

        val hornCompound = applyCompoundUoLogic(parsed, chars, activeTone, key, modernTone)
        if (hornCompound != null) return hornCompound

        for (i in chars.indices.reversed()) {
            val info = decodeVowel(chars[i]) ?: continue
            val isUpper = chars[i].isUpperCase()
            when (info.base) {
                'a' -> {
                    return if (info.shape == VowelShape.BREVE) {
                        chars[i] = encodeVowel('a', VowelShape.PLAIN, Tone.NONE, isUpper)
                        val newV = String(chars)
                        val retoned = if (activeTone != Tone.NONE) applyToneToVowels(stripTones(newV), activeTone, parsed.coda.isNotEmpty(), modernTone) else newV
                        parsed.onset + retoned + parsed.coda + key
                    } else {
                        chars[i] = encodeVowel('a', VowelShape.BREVE, Tone.NONE, isUpper)
                        val newV = String(chars)
                        val retoned = if (activeTone != Tone.NONE) applyToneToVowels(stripTones(newV), activeTone, parsed.coda.isNotEmpty(), modernTone) else newV
                        parsed.onset + retoned + parsed.coda
                    }
                }
                'o', 'u' -> {
                    return if (info.shape == VowelShape.HORN) {
                        chars[i] = encodeVowel(info.base, VowelShape.PLAIN, Tone.NONE, isUpper)
                        val newV = String(chars)
                        val retoned = if (activeTone != Tone.NONE) applyToneToVowels(stripTones(newV), activeTone, parsed.coda.isNotEmpty(), modernTone) else newV
                        parsed.onset + retoned + parsed.coda + key
                    } else {
                        chars[i] = encodeVowel(info.base, VowelShape.HORN, Tone.NONE, isUpper)
                        val newV = String(chars)
                        val retoned = if (activeTone != Tone.NONE) applyToneToVowels(stripTones(newV), activeTone, parsed.coda.isNotEmpty(), modernTone) else newV
                        parsed.onset + retoned + parsed.coda
                    }
                }
            }
        }
        return null
    }

    private fun applyHornToVowels(parsed: ParsedSyllable, key: Char, modernTone: Boolean): String? {
        if (parsed.vowels.isEmpty()) return null
        val chars = parsed.vowels.toCharArray()
        val activeTone = extractTone(parsed.vowels)

        val hornCompound = applyCompoundUoLogic(parsed, chars, activeTone, key, modernTone)
        if (hornCompound != null) return hornCompound

        for (i in chars.indices.reversed()) {
            val info = decodeVowel(chars[i]) ?: continue
            if (info.base == 'o' || info.base == 'u') {
                val isUpper = chars[i].isUpperCase()
                return if (info.shape == VowelShape.HORN) {
                    chars[i] = encodeVowel(info.base, VowelShape.PLAIN, Tone.NONE, isUpper)
                    val newV = String(chars)
                    val retoned = if (activeTone != Tone.NONE) applyToneToVowels(stripTones(newV), activeTone, parsed.coda.isNotEmpty(), modernTone) else newV
                    parsed.onset + retoned + parsed.coda + key
                } else {
                    chars[i] = encodeVowel(info.base, VowelShape.HORN, Tone.NONE, isUpper)
                    val newV = String(chars)
                    val retoned = if (activeTone != Tone.NONE) applyToneToVowels(stripTones(newV), activeTone, parsed.coda.isNotEmpty(), modernTone) else newV
                    parsed.onset + retoned + parsed.coda
                }
            }
        }
        return null
    }

    /**
     * OpenKey compound uo / ươ rule:
     * - Plain 'uo' without coda and without trailing 'i'/'u' becomes 'uơ' (e.g. "huơ", "thuở").
     * - Plain 'uo' WITH coda or trailing vowel ('i'/'u') becomes 'ươ' (e.g. "thương", "rượu", "nước").
     * - 'uơ' or 'ươ' followed by repeated horn key escapes cleanly back to plain 'uo' + literal key.
     */
    private fun applyCompoundUoLogic(
        parsed: ParsedSyllable,
        chars: CharArray,
        activeTone: Tone,
        key: Char,
        modernTone: Boolean
    ): String? {
        for (i in 0 until chars.size - 1) {
            val first = decodeVowel(chars[i]) ?: continue
            val second = decodeVowel(chars[i + 1]) ?: continue
            if (first.base != 'u' || second.base != 'o') continue

            val bothPlain = first.shape == VowelShape.PLAIN && second.shape == VowelShape.PLAIN
            val bothHorn = first.shape == VowelShape.HORN && second.shape == VowelShape.HORN
            val uPlainOHorn = first.shape == VowelShape.PLAIN && second.shape == VowelShape.HORN
            val uHornOPlain = first.shape == VowelShape.HORN && second.shape == VowelShape.PLAIN

            val needsFullUo = parsed.coda.isNotEmpty() || (i + 2 < chars.size)

            when {
                bothPlain -> {
                    chars[i] = encodeVowel('u', if (needsFullUo) VowelShape.HORN else VowelShape.PLAIN, Tone.NONE, chars[i].isUpperCase())
                    chars[i + 1] = encodeVowel('o', VowelShape.HORN, Tone.NONE, chars[i + 1].isUpperCase())
                    val newV = String(chars)
                    val retoned = if (activeTone != Tone.NONE) applyToneToVowels(stripTones(newV), activeTone, parsed.coda.isNotEmpty(), modernTone) else newV
                    return parsed.onset + retoned + parsed.coda
                }
                uHornOPlain -> {
                    chars[i + 1] = encodeVowel('o', VowelShape.HORN, Tone.NONE, chars[i + 1].isUpperCase())
                    val newV = String(chars)
                    val retoned = if (activeTone != Tone.NONE) applyToneToVowels(stripTones(newV), activeTone, parsed.coda.isNotEmpty(), modernTone) else newV
                    return parsed.onset + retoned + parsed.coda
                }
                uPlainOHorn -> {
                    if (needsFullUo) {
                        chars[i] = encodeVowel('u', VowelShape.HORN, Tone.NONE, chars[i].isUpperCase())
                        val newV = String(chars)
                        val retoned = if (activeTone != Tone.NONE) applyToneToVowels(stripTones(newV), activeTone, parsed.coda.isNotEmpty(), modernTone) else newV
                        return parsed.onset + retoned + parsed.coda
                    } else {
                        chars[i + 1] = encodeVowel('o', VowelShape.PLAIN, Tone.NONE, chars[i + 1].isUpperCase())
                        val newV = String(chars)
                        val retoned = if (activeTone != Tone.NONE) applyToneToVowels(stripTones(newV), activeTone, parsed.coda.isNotEmpty(), modernTone) else newV
                        return parsed.onset + retoned + parsed.coda + key
                    }
                }
                bothHorn -> {
                    chars[i] = encodeVowel('u', VowelShape.PLAIN, Tone.NONE, chars[i].isUpperCase())
                    chars[i + 1] = encodeVowel('o', VowelShape.PLAIN, Tone.NONE, chars[i + 1].isUpperCase())
                    val newV = String(chars)
                    val retoned = if (activeTone != Tone.NONE) applyToneToVowels(stripTones(newV), activeTone, parsed.coda.isNotEmpty(), modernTone) else newV
                    return parsed.onset + retoned + parsed.coda + key
                }
            }
        }
        return null
    }

    /**
     * Parses a syllable into [onset, vowelCluster, coda].
     * Treats 'qu' + vowel as onset 'qu', and 'gi' + vowel as onset 'gi'.
     */
    private fun parseSyllable(word: String): ParsedSyllable? {
        if (word.isEmpty()) return null
        val lower = word.lowercase()

        var idx = 0
        if (lower.startsWith("qu") && lower.length > 2 && isVowel(lower[2])) {
            idx = 2
        } else if (lower.startsWith("gi") && lower.length > 2 && isVowel(lower[2])) {
            idx = 2
        } else {
            while (idx < word.length && !isVowel(word[idx])) {
                idx++
            }
        }

        val onset = word.substring(0, idx)
        var vEnd = idx
        while (vEnd < word.length && isVowel(word[vEnd])) {
            vEnd++
        }
        val vowels = word.substring(idx, vEnd)
        val coda = word.substring(vEnd)
        return ParsedSyllable(onset, vowels, coda)
    }

    private fun isPlausibleVietnameseForTone(parsed: ParsedSyllable): Boolean {
        val onset = parsed.onset.lowercase()
        val coda = parsed.coda.lowercase()
        val validOnset = onset.isEmpty() || onset in VALID_ONSETS
        val validCoda = coda.isEmpty() || coda in VALID_CODAS
        return validOnset && validCoda && parsed.vowels.length in 1..3 && isValidBaseVowelCluster(parsed.vowels)
    }

    private fun isValidCodaOrEmpty(coda: String): Boolean {
        val lower = coda.lowercase()
        return lower.isEmpty() || lower in VALID_CODAS
    }

    /**
     * Determines exact tone target index inside [vowels] according to Vietnamese orthography.
     */
    fun chooseToneIndex(vowels: String, hasCoda: Boolean, modernTone: Boolean): Int {
        if (vowels.isEmpty()) return -1
        if (vowels.length == 1) return 0

        val infos = vowels.map { decodeVowel(it) }
        // 1. Compound 'ươ' -> always place tone on 'ơ'
        for (i in 0 until infos.size - 1) {
            if (infos[i]?.base == 'u' && infos[i]?.shape == VowelShape.HORN &&
                infos[i + 1]?.base == 'o' && infos[i + 1]?.shape == VowelShape.HORN
            ) {
                return i + 1
            }
        }

        // 2. Any vowel with circumflex, breve, or horn (preferring the last one if multiple, e.g. 'huơ' -> 'ơ')
        val shapedIdx = infos.indexOfLast { it != null && it.shape != VowelShape.PLAIN }
        if (shapedIdx >= 0) return shapedIdx

        // 3. Three-vowel cluster -> middle vowel
        if (vowels.length >= 3) return 1

        // 4. Two-vowel cluster without special shapes
        val pair = vowels.lowercase().let { stripTones(it) }
        if (hasCoda) return 1

        return when (pair) {
            "ia", "ua", "ưa" -> 0
            "oa", "oe", "uy" -> if (modernTone) 1 else 0
            else -> 0
        }
    }

    private fun applyToneToVowels(
        vowels: String,
        tone: Tone,
        hasCoda: Boolean,
        modernTone: Boolean
    ): String {
        if (vowels.isEmpty()) return vowels
        val idx = chooseToneIndex(vowels, hasCoda, modernTone)
        if (idx !in vowels.indices) return vowels
        val target = vowels[idx]
        val info = decodeVowel(target) ?: return vowels
        val replacement = encodeVowel(info.base, info.shape, tone, target.isUpperCase())
        return vowels.substring(0, idx) + replacement + vowels.substring(idx + 1)
    }

    private fun extractTone(vowels: String): Tone {
        for (c in vowels) {
            val info = decodeVowel(c)
            if (info != null && info.tone != Tone.NONE) return info.tone
        }
        return Tone.NONE
    }

    private fun stripTones(vowels: String): String {
        val sb = StringBuilder(vowels.length)
        for (c in vowels) {
            val info = decodeVowel(c)
            if (info != null) {
                sb.append(encodeVowel(info.base, info.shape, Tone.NONE, c.isUpperCase()))
            } else {
                sb.append(c)
            }
        }
        return sb.toString()
    }

    private fun isVowel(c: Char): Boolean = decodeVowel(c) != null

    private fun telexToneFor(lower: Char): Tone? = when (lower) {
        's' -> Tone.ACUTE
        'f' -> Tone.GRAVE
        'r' -> Tone.HOOK
        'x' -> Tone.TILDE
        'j' -> Tone.DOT
        else -> null
    }

    private fun vniToneFor(digit: Char): Tone? = when (digit) {
        '1' -> Tone.ACUTE
        '2' -> Tone.GRAVE
        '3' -> Tone.HOOK
        '4' -> Tone.TILDE
        '5' -> Tone.DOT
        else -> null
    }

    private fun decodeVowel(c: Char): VowelInfo? = CHAR_TO_INFO[c.lowercaseChar()]

    private fun encodeVowel(base: Char, shape: VowelShape, tone: Tone, upper: Boolean): Char {
        val lower = INFO_TO_CHAR[Triple(base, shape, tone)] ?: base
        return if (upper) lower.uppercaseChar() else lower
    }

    companion object {
        private val VALID_ONSETS = setOf(
            "b", "c", "ch", "d", "đ", "g", "gh", "gi", "h", "k", "kh",
            "l", "m", "n", "ng", "ngh", "nh", "p", "ph", "qu", "r", "s", "t", "th", "tr", "v", "x"
        )

        private val VALID_CODAS = setOf(
            "c", "ch", "m", "n", "ng", "nh", "p", "t"
        )

        private val VALID_BASE_VOWEL_CLUSTERS = setOf(
            "a", "e", "i", "o", "u", "y",
            "ai", "ao", "au", "ay", "eo", "eu", "ia", "ie", "iu",
            "oa", "oe", "oi", "oo", "ua", "ue", "ui", "uo", "uu", "uy", "ya", "ye",
            "ieu", "oai", "oao", "oay", "oeo", "uai", "uay", "uiu", "uoi", "uou", "uya", "uye", "uyu", "yeu"
        )

        private val ENGLISH_CIRCUMFLEX_COLLISIONS = setOf(
            "data", "mama", "papa", "baba", "haha", "gala", "nasa", "java", "lava",
            "photo", "promo", "moto", "polo", "todo", "coco", "momo", "bobo",
            "gene", "meme", "pete"
        )

        private val VOWEL_TABLE: List<Pair<Char, Triple<Char, VowelShape, Tone>>> = listOf(
            'a' to Triple('a', VowelShape.PLAIN, Tone.NONE),
            'á' to Triple('a', VowelShape.PLAIN, Tone.ACUTE),
            'à' to Triple('a', VowelShape.PLAIN, Tone.GRAVE),
            'ả' to Triple('a', VowelShape.PLAIN, Tone.HOOK),
            'ã' to Triple('a', VowelShape.PLAIN, Tone.TILDE),
            'ạ' to Triple('a', VowelShape.PLAIN, Tone.DOT),

            'ă' to Triple('a', VowelShape.BREVE, Tone.NONE),
            'ắ' to Triple('a', VowelShape.BREVE, Tone.ACUTE),
            'ằ' to Triple('a', VowelShape.BREVE, Tone.GRAVE),
            'ẳ' to Triple('a', VowelShape.BREVE, Tone.HOOK),
            'ẵ' to Triple('a', VowelShape.BREVE, Tone.TILDE),
            'ặ' to Triple('a', VowelShape.BREVE, Tone.DOT),

            'â' to Triple('a', VowelShape.CIRCUMFLEX, Tone.NONE),
            'ấ' to Triple('a', VowelShape.CIRCUMFLEX, Tone.ACUTE),
            'ầ' to Triple('a', VowelShape.CIRCUMFLEX, Tone.GRAVE),
            'ẩ' to Triple('a', VowelShape.CIRCUMFLEX, Tone.HOOK),
            'ẫ' to Triple('a', VowelShape.CIRCUMFLEX, Tone.TILDE),
            'ậ' to Triple('a', VowelShape.CIRCUMFLEX, Tone.DOT),

            'e' to Triple('e', VowelShape.PLAIN, Tone.NONE),
            'é' to Triple('e', VowelShape.PLAIN, Tone.ACUTE),
            'è' to Triple('e', VowelShape.PLAIN, Tone.GRAVE),
            'ẻ' to Triple('e', VowelShape.PLAIN, Tone.HOOK),
            'ẽ' to Triple('e', VowelShape.PLAIN, Tone.TILDE),
            'ẹ' to Triple('e', VowelShape.PLAIN, Tone.DOT),

            'ê' to Triple('e', VowelShape.CIRCUMFLEX, Tone.NONE),
            'ế' to Triple('e', VowelShape.CIRCUMFLEX, Tone.ACUTE),
            'ề' to Triple('e', VowelShape.CIRCUMFLEX, Tone.GRAVE),
            'ể' to Triple('e', VowelShape.CIRCUMFLEX, Tone.HOOK),
            'ễ' to Triple('e', VowelShape.CIRCUMFLEX, Tone.TILDE),
            'ệ' to Triple('e', VowelShape.CIRCUMFLEX, Tone.DOT),

            'i' to Triple('i', VowelShape.PLAIN, Tone.NONE),
            'í' to Triple('i', VowelShape.PLAIN, Tone.ACUTE),
            'ì' to Triple('i', VowelShape.PLAIN, Tone.GRAVE),
            'ỉ' to Triple('i', VowelShape.PLAIN, Tone.HOOK),
            'ĩ' to Triple('i', VowelShape.PLAIN, Tone.TILDE),
            'ị' to Triple('i', VowelShape.PLAIN, Tone.DOT),

            'o' to Triple('o', VowelShape.PLAIN, Tone.NONE),
            'ó' to Triple('o', VowelShape.PLAIN, Tone.ACUTE),
            'ò' to Triple('o', VowelShape.PLAIN, Tone.GRAVE),
            'ỏ' to Triple('o', VowelShape.PLAIN, Tone.HOOK),
            'õ' to Triple('o', VowelShape.PLAIN, Tone.TILDE),
            'ọ' to Triple('o', VowelShape.PLAIN, Tone.DOT),

            'ô' to Triple('o', VowelShape.CIRCUMFLEX, Tone.NONE),
            'ố' to Triple('o', VowelShape.CIRCUMFLEX, Tone.ACUTE),
            'ồ' to Triple('o', VowelShape.CIRCUMFLEX, Tone.GRAVE),
            'ổ' to Triple('o', VowelShape.CIRCUMFLEX, Tone.HOOK),
            'ỗ' to Triple('o', VowelShape.CIRCUMFLEX, Tone.TILDE),
            'ộ' to Triple('o', VowelShape.CIRCUMFLEX, Tone.DOT),

            'ơ' to Triple('o', VowelShape.HORN, Tone.NONE),
            'ớ' to Triple('o', VowelShape.HORN, Tone.ACUTE),
            'ờ' to Triple('o', VowelShape.HORN, Tone.GRAVE),
            'ở' to Triple('o', VowelShape.HORN, Tone.HOOK),
            'ỡ' to Triple('o', VowelShape.HORN, Tone.TILDE),
            'ợ' to Triple('o', VowelShape.HORN, Tone.DOT),

            'u' to Triple('u', VowelShape.PLAIN, Tone.NONE),
            'ú' to Triple('u', VowelShape.PLAIN, Tone.ACUTE),
            'ù' to Triple('u', VowelShape.PLAIN, Tone.GRAVE),
            'ủ' to Triple('u', VowelShape.PLAIN, Tone.HOOK),
            'ũ' to Triple('u', VowelShape.PLAIN, Tone.TILDE),
            'ụ' to Triple('u', VowelShape.PLAIN, Tone.DOT),

            'ư' to Triple('u', VowelShape.HORN, Tone.NONE),
            'ứ' to Triple('u', VowelShape.HORN, Tone.ACUTE),
            'ừ' to Triple('u', VowelShape.HORN, Tone.GRAVE),
            'ử' to Triple('u', VowelShape.HORN, Tone.HOOK),
            'ữ' to Triple('u', VowelShape.HORN, Tone.TILDE),
            'ự' to Triple('u', VowelShape.HORN, Tone.DOT),

            'y' to Triple('y', VowelShape.PLAIN, Tone.NONE),
            'ý' to Triple('y', VowelShape.PLAIN, Tone.ACUTE),
            'ỳ' to Triple('y', VowelShape.PLAIN, Tone.GRAVE),
            'ỷ' to Triple('y', VowelShape.PLAIN, Tone.HOOK),
            'ỹ' to Triple('y', VowelShape.PLAIN, Tone.TILDE),
            'ỵ' to Triple('y', VowelShape.PLAIN, Tone.DOT)
        )

        private val CHAR_TO_INFO: Map<Char, VowelInfo> = VOWEL_TABLE.associate { (ch, triple) ->
            ch to VowelInfo(triple.first, triple.second, triple.third)
        }

        private val INFO_TO_CHAR: Map<Triple<Char, VowelShape, Tone>, Char> = VOWEL_TABLE.associate { (ch, triple) ->
            triple to ch
        }
    }
}
