package com.example.engine.impl

import com.example.engine.api.AutocorrectResult
import com.example.engine.api.SuggestionCandidate
import com.example.engine.api.SuggestionEngine
import kotlin.math.abs

class LocalSuggestionEngine : SuggestionEngine {

    private val asciiIndex: Map<String, List<Pair<String, Int>>> by lazy {
        val grouped = HashMap<String, MutableList<Pair<String, Int>>>()
        for ((word, freq) in LocalDictionary.allWords) {
            val ascii = LocalDictionary.stripVietnameseDiacritics(word).lowercase()
            grouped.getOrPut(ascii) { mutableListOf() }.add(word to freq)
        }
        grouped.values.forEach { list -> list.sortByDescending { it.second } }
        grouped
    }

    override fun suggest(
        composingWord: String,
        previousWord: String?,
        learnedWords: Map<String, Int>,
        maxSuggestions: Int
    ): List<SuggestionCandidate> {
        if (maxSuggestions <= 0) return emptyList()
        val query = composingWord.trim()

        // 1. Next-word contextual suggestions when composing buffer is empty
        if (query.isEmpty()) {
            val prevLower = previousWord?.trim()?.lowercase().orEmpty()
            val results = mutableListOf<SuggestionCandidate>()
            val bigramHits = LocalDictionary.nextWordBigrams[prevLower].orEmpty()
            for (word in bigramHits) {
                results.add(SuggestionCandidate(text = word, score = 1000.0))
                if (results.size >= maxSuggestions) return results
            }
            val defaults = if (prevLower.any { it.code > 127 }) {
                listOf("là", "và", "không")
            } else {
                listOf("I", "the", "thanks")
            }
            for (word in defaults) {
                if (results.none { it.text.equals(word, ignoreCase = true) }) {
                    results.add(SuggestionCandidate(text = word, score = 500.0))
                    if (results.size >= maxSuggestions) break
                }
            }
            return results
        }

        val lowerQuery = query.lowercase()
        val asciiQuery = LocalDictionary.stripVietnameseDiacritics(lowerQuery)
        val preserveTitleCase = query.firstOrNull()?.isUpperCase() == true
        val candidates = LinkedHashMap<String, SuggestionCandidate>()

        fun addCandidate(word: String, score: Double, isAutocorrect: Boolean = false, isLearned: Boolean = false) {
            val formatted = if (preserveTitleCase && word.isNotEmpty() && word[0].isLowerCase()) {
                word.replaceFirstChar { it.uppercaseChar() }
            } else {
                word
            }
            val existing = candidates[formatted]
            if (existing == null || score > existing.score) {
                candidates[formatted] = SuggestionCandidate(formatted, isAutocorrect, isLearned, score)
            }
        }

        // Exact typo correction suggestion
        LocalDictionary.commonTypos[lowerQuery]?.let { correction ->
            addCandidate(correction, 2200.0, isAutocorrect = true)
        }

        // Learned words matching prefix (highest personal priority)
        for ((word, freq) in learnedWords) {
            val wLower = word.lowercase()
            if (wLower.startsWith(lowerQuery) || LocalDictionary.stripVietnameseDiacritics(wLower).startsWith(asciiQuery)) {
                val exactBoost = if (wLower == lowerQuery) 1200.0 else 600.0
                addCandidate(word, exactBoost + freq * 45.0, isLearned = true)
            }
        }

        // Exact ASCII match for Vietnamese without diacritics (e.g., "tieng" -> "tiếng")
        asciiIndex[asciiQuery]?.forEach { (word, freq) ->
            val exactBonus = if (word.lowercase() == lowerQuery) 400.0 else 0.0
            addCandidate(word, freq + exactBonus + 300.0, isAutocorrect = word.lowercase() != lowerQuery)
        }

        // Prefix completions from bundled English + Vietnamese lexicons
        for ((word, freq) in LocalDictionary.allWords) {
            val wLower = word.lowercase()
            if (wLower.startsWith(lowerQuery)) {
                addCandidate(word, freq + 500.0 - (word.length - query.length) * 18.0)
            } else if (asciiQuery.length >= 2) {
                val wAscii = LocalDictionary.stripVietnameseDiacritics(wLower)
                if (wAscii.startsWith(asciiQuery)) {
                    addCandidate(word, freq + 200.0 - (word.length - query.length) * 18.0)
                }
            }
        }

        // Near-match edit distance (1-2 edits) if still fewer than maxSuggestions
        if (candidates.size < maxSuggestions && lowerQuery.length >= 3) {
            for ((word, freq) in LocalDictionary.allWords) {
                if (abs(word.length - lowerQuery.length) > 1) continue
                val dist = damerauLevenshtein(lowerQuery, word.lowercase())
                if (dist == 1) {
                    addCandidate(word, freq * 0.65, isAutocorrect = true)
                }
            }
        }

        return candidates.values
            .sortedByDescending { it.score }
            .take(maxSuggestions)
    }

    override fun checkAutocorrect(
        committedWord: String,
        learnedWords: Set<String>
    ): AutocorrectResult {
        val word = committedWord.trim()
        if (word.length < 2) return AutocorrectResult(null, committedWord)
        // Do not aggressively alter uppercase/TitleCase proper nouns, URLs, or known words
        if (word[0].isUpperCase() || word.any { it.isDigit() } || word.contains('@') || word.contains('.')) {
            return AutocorrectResult(null, committedWord)
        }
        val lower = word.lowercase()
        if (lower in learnedWords || LocalDictionary.allWords.containsKey(lower)) {
            return AutocorrectResult(null, committedWord)
        }

        // Direct typo table hit
        LocalDictionary.commonTypos[lower]?.let { fixed ->
            return AutocorrectResult(fixed, committedWord)
        }

        // Edit-distance 1 against very high-frequency English words only (conservative)
        if (lower.length >= 4) {
            var bestWord: String? = null
            var bestScore = 0
            for ((dictWord, freq) in LocalDictionary.englishWords) {
                if (freq < 450 || abs(dictWord.length - lower.length) > 1) continue
                if (damerauLevenshtein(lower, dictWord) == 1 && freq > bestScore) {
                    bestScore = freq
                    bestWord = dictWord
                }
            }
            if (bestWord != null) {
                return AutocorrectResult(bestWord, committedWord)
            }
        }

        return AutocorrectResult(null, committedWord)
    }

    /**
     * Checks whether [word] looks misspelled locally and returns a top correction candidate when available.
     */
    fun spellCheckSuggestion(word: String, learnedWords: Set<String>): String? {
        val clean = word.trim()
        if (clean.length < 3) return null
        if (clean.any { it.isDigit() } || clean.contains('@') || clean.contains('.')) return null
        val lower = clean.lowercase()
        if (lower in learnedWords || LocalDictionary.allWords.containsKey(lower)) return null
        LocalDictionary.commonTypos[lower]?.let { return it }

        val ascii = LocalDictionary.stripVietnameseDiacritics(lower)
        val exactAscii = asciiIndex[ascii]?.firstOrNull()?.first
        if (exactAscii != null && !exactAscii.equals(clean, ignoreCase = true)) {
            return exactAscii
        }

        var best: String? = null
        var bestFreq = 0
        for ((dictWord, freq) in LocalDictionary.allWords) {
            if (abs(dictWord.length - lower.length) > 1) continue
            if (damerauLevenshtein(lower, dictWord.lowercase()) == 1 && freq > bestFreq) {
                bestFreq = freq
                best = dictWord
            }
        }
        return best
    }

    private fun damerauLevenshtein(a: String, b: String): Int {
        val m = a.length
        val n = b.length
        if (m == 0) return n
        if (n == 0) return m
        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in 0..m) dp[i][0] = i
        for (j in 0..n) dp[0][j] = j
        for (i in 1..m) {
            for (j in 1..n) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var best = minOf(
                    dp[i - 1][j] + 1,
                    dp[i][j - 1] + 1,
                    dp[i - 1][j - 1] + cost
                )
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    best = minOf(best, dp[i - 2][j - 2] + cost)
                }
                dp[i][j] = best
            }
        }
        return dp[m][n]
    }
}
