package com.example.engine.impl

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

data class MathEvalResult(
    val expression: String,
    val formattedValue: String,
    val endsWithEquals: Boolean
) {
    val chipLabel: String
        get() = if (endsWithEquals) formattedValue else "= $formattedValue"

    val insertText: String
        get() = if (endsWithEquals) " $formattedValue" else " = $formattedValue"
}

/**
 * Lightweight, zero-dependency arithmetic evaluator for live math suggestions in the top bar.
 */
object MathEvaluator {

    private val EXPRESSION_REGEX = Regex("""([0-9]+(?:\.[0-9]+)?(?:\s*[+\-*/×÷%]\s*[0-9]+(?:\.[0-9]+)?)+|\([0-9+\-*/×÷%.\s]+\)(?:\s*[+\-*/×÷%]\s*[()0-9.\s]+)*)\s*(=?)$""")

    fun evaluateTrailing(textBeforeCursor: String): MathEvalResult? {
        if (textBeforeCursor.isBlank()) return null
        val normalized = textBeforeCursor
            .replace('×', '*')
            .replace('÷', '/')
            .trimEnd()
        if (normalized.isEmpty()) return null

        val match = EXPRESSION_REGEX.find(normalized) ?: return null
        val endsWithEquals = match.groupValues[2] == "="
        val rawExpr = match.groupValues[1].trim()

        // Require at least one binary operator so plain numbers don't trigger chips
        if (!rawExpr.any { it in charArrayOf('+', '-', '*', '/', '%') }) return null
        // Avoid triggering mid-URL/date/time patterns like 12/05 or 10.20.30
        if (rawExpr.startsWith("/") || match.range.first > 0) {
            val prevChar = normalized[match.range.first - 1]
            if (!prevChar.isWhitespace() && prevChar != '(' && prevChar != ':') return null
        }

        val value = runCatching { Parser(rawExpr).parse() }.getOrNull() ?: return null
        if (!value.isFinite()) return null

        val formatted = formatNumber(value)
        return MathEvalResult(
            expression = rawExpr,
            formattedValue = formatted,
            endsWithEquals = endsWithEquals
        )
    }

    private fun formatNumber(value: Double): String {
        val roundedLong = value.toLong()
        if (abs(value - roundedLong.toDouble()) < 1e-9 && abs(value) < 9e15) {
            return roundedLong.toString()
        }
        return BigDecimal.valueOf(value)
            .setScale(6, RoundingMode.HALF_UP)
            .stripTrailingZeros()
            .toPlainString()
    }

    private class Parser(raw: String) {
        private val input = raw.replace(" ", "")
        private var pos = -1
        private var ch = -1

        private fun nextChar() {
            ch = if (++pos < input.length) input[pos].code else -1
        }

        private fun eat(target: Int): Boolean {
            if (ch == target) {
                nextChar()
                return true
            }
            return false
        }

        fun parse(): Double {
            nextChar()
            val x = parseExpression()
            if (pos < input.length) error("Unexpected char at $pos")
            return x
        }

        private fun parseExpression(): Double {
            var x = parseTerm()
            while (true) {
                x = when {
                    eat('+'.code) -> x + parseTerm()
                    eat('-'.code) -> x - parseTerm()
                    else -> return x
                }
            }
        }

        private fun parseTerm(): Double {
            var x = parseFactor()
            while (true) {
                when {
                    eat('*'.code) -> x *= parseFactor()
                    eat('/'.code) -> {
                        val divisor = parseFactor()
                        if (abs(divisor) < 1e-12) error("Division by zero")
                        x /= divisor
                    }
                    eat('%'.code) -> {
                        val divisor = parseFactor()
                        if (abs(divisor) < 1e-12) error("Modulo by zero")
                        x %= divisor
                    }
                    else -> return x
                }
            }
        }

        private fun parseFactor(): Double {
            if (eat('+'.code)) return parseFactor()
            if (eat('-'.code)) return -parseFactor()

            val startPos = pos
            val x: Double
            if (eat('('.code)) {
                x = parseExpression()
                if (!eat(')'.code)) error("Missing closing paren")
            } else if ((ch in '0'.code..'9'.code) || ch == '.'.code) {
                while ((ch in '0'.code..'9'.code) || ch == '.'.code) nextChar()
                x = input.substring(startPos, pos).toDouble()
            } else {
                error("Unexpected token")
            }
            return x
        }
    }
}
