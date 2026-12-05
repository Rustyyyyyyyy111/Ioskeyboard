package com.example.engine.impl

import com.example.engine.api.KeyCoordinate
import com.example.engine.api.SuggestionCandidate
import com.example.engine.api.SwipeDecoder
import com.example.engine.api.SwipePoint
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Geometric continuous-gesture swipe decoder with calibrated confidence scoring.
 * Samples the user's touch path across QWERTY key centroids and ranks matching Vietnamese + English
 * dictionary words using endpoint proximity, resampled path alignment, and length consistency.
 */
class GeometricSwipeDecoder : SwipeDecoder {

    override fun decode(
        path: List<SwipePoint>,
        keyLayout: List<KeyCoordinate>,
        maxCandidates: Int
    ): List<SuggestionCandidate> {
        if (path.size < 3 || keyLayout.isEmpty() || maxCandidates <= 0) return emptyList()

        val keyMap = keyLayout.associateBy { it.code.lowercaseChar() }
        val startPoint = path.first()
        val endPoint = path.last()

        val startNearKeys = nearestKeys(startPoint.x, startPoint.y, keyLayout, 2)
        val endNearKeys = nearestKeys(endPoint.x, endPoint.y, keyLayout, 2)
        if (startNearKeys.isEmpty() || endNearKeys.isEmpty()) return emptyList()

        val resampledInput = resample(path, SAMPLE_COUNT)
        val inputLength = totalLength(path)
        val rawScored = mutableListOf<Pair<SuggestionCandidate, Float>>()

        for ((word, freq) in LocalDictionary.allWords) {
            val ascii = LocalDictionary.stripVietnameseDiacritics(word).lowercase()
            if (ascii.length < 2) continue
            val firstChar = ascii.first()
            val lastChar = ascii.last()
            if (firstChar !in startNearKeys || lastChar !in endNearKeys) continue

            val idealPoints = ascii.mapNotNull { keyMap[it] }
            if (idealPoints.size != ascii.length) continue

            val idealPath = idealPoints.map { SwipePoint(it.centerX, it.centerY, 0L) }
            val resampledIdeal = resample(idealPath, SAMPLE_COUNT)
            val avgDist = averageDistance(resampledInput, resampledIdeal)

            if (avgDist >= MAX_ACCEPTABLE_MEAN_DISTANCE) continue

            val idealLength = totalLength(idealPath)
            val lengthRatio = if (idealLength > 1f && inputLength > 1f) {
                val ratio = minOf(idealLength, inputLength) / maxOf(idealLength, inputLength)
                ratio.coerceIn(0f, 1f)
            } else {
                0.5f
            }

            val distFit = (1f - (avgDist / MAX_ACCEPTABLE_MEAN_DISTANCE)).coerceIn(0f, 1f)
            val freqNorm = (freq / 1000f).coerceIn(0f, 1f)
            val baseConfidence = (distFit * 0.72f + lengthRatio * 0.18f + freqNorm * 0.10f).coerceIn(0f, 1f)
            val geoScore = 1000.0 - avgDist * 2.2 + (freq / 20.0) + lengthRatio * 40.0

            rawScored.add(
                SuggestionCandidate(
                    text = word,
                    score = geoScore,
                    confidence = baseConfidence
                ) to avgDist
            )
        }

        val sorted = rawScored
            .sortedByDescending { it.first.score }
            .distinctBy { it.first.text.lowercase() }
            .take(maxCandidates)

        if (sorted.isEmpty()) return emptyList()

        // Penalize confidence if a different-orthography runner-up is geometrically almost tied
        val top = sorted[0].first
        val runnerUp = sorted.getOrNull(1)?.first
        val adjustedTopConf = if (runnerUp != null && !sameBaseLetters(top.text, runnerUp.text)) {
            val margin = abs(sorted[0].second - sorted[1].second)
            if (margin < 12f) (top.confidence * 0.85f).coerceIn(0f, 1f) else top.confidence
        } else {
            top.confidence
        }

        return sorted.mapIndexed { idx, pair ->
            if (idx == 0) pair.first.copy(confidence = adjustedTopConf) else pair.first
        }
    }

    private fun sameBaseLetters(a: String, b: String): Boolean {
        return LocalDictionary.stripVietnameseDiacritics(a).equals(
            LocalDictionary.stripVietnameseDiacritics(b),
            ignoreCase = true
        )
    }

    private fun nearestKeys(x: Float, y: Float, keys: List<KeyCoordinate>, count: Int): Set<Char> {
        return keys
            .sortedBy { hypot((it.centerX - x).toDouble(), (it.centerY - y).toDouble()) }
            .take(count)
            .map { it.code.lowercaseChar() }
            .toSet()
    }

    private fun resample(points: List<SwipePoint>, n: Int): List<Pair<Float, Float>> {
        if (points.size == 1) return List(n) { points[0].x to points[0].y }
        val totalLen = totalLength(points)
        if (totalLen <= 1e-3f) return List(n) { points[0].x to points[0].y }

        val step = totalLen / (n - 1)
        val out = ArrayList<Pair<Float, Float>>(n)
        out.add(points[0].x to points[0].y)

        var accum = 0f
        var i = 1
        var prevX = points[0].x
        var prevY = points[0].y
        while (i < points.size && out.size < n) {
            val curX = points[i].x
            val curY = points[i].y
            val seg = hypot((curX - prevX).toDouble(), (curY - prevY).toDouble()).toFloat()
            if (accum + seg >= step && seg > 1e-4f) {
                val t = (step - accum) / seg
                val nx = prevX + t * (curX - prevX)
                val ny = prevY + t * (curY - prevY)
                out.add(nx to ny)
                prevX = nx
                prevY = ny
                accum = 0f
            } else {
                accum += seg
                prevX = curX
                prevY = curY
                i++
            }
        }
        while (out.size < n) {
            out.add(points.last().x to points.last().y)
        }
        return out
    }

    private fun totalLength(points: List<SwipePoint>): Float {
        var len = 0f
        for (i in 1 until points.size) {
            len += hypot(
                (points[i].x - points[i - 1].x).toDouble(),
                (points[i].y - points[i - 1].y).toDouble()
            ).toFloat()
        }
        return len
    }

    private fun averageDistance(a: List<Pair<Float, Float>>, b: List<Pair<Float, Float>>): Float {
        var sum = 0.0
        for (i in a.indices) {
            sum += hypot((a[i].first - b[i].first).toDouble(), (a[i].second - b[i].second).toDouble())
        }
        return (sum / a.size).toFloat()
    }

    companion object {
        const val AUTO_COMMIT_CONFIDENCE_THRESHOLD = 0.72f
        private const val SAMPLE_COUNT = 24
        private const val MAX_ACCEPTABLE_MEAN_DISTANCE = 260f
    }
}
