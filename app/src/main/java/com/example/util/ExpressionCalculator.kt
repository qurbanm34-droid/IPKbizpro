package com.example.util

import kotlin.math.roundToInt

/**
 * DigiKhata-style arithmetic expression evaluator.
 * Supports:
 * - "12+24" -> 36.0
 * - "36x15", "36×15", "36*15" -> 540.0
 * - "(12+24)*15" -> 540.0
 * - "100-25/5" -> 95.0
 */
object ExpressionCalculator {

    private fun normalize(rawInput: String): String {
        return rawInput
            .replace(",", "")
            .replace("×", "*")
            .replace("x", "*", ignoreCase = true)
            .replace("÷", "/")
            .replace("\\s+".toRegex(), "")
            .trim()
    }

    fun hasOperator(rawInput: String): Boolean {
        val norm = normalize(rawInput)
        if (norm.isEmpty()) return false
        for (i in norm.indices) {
            val ch = norm[i]
            if (ch == '+' || ch == '*' || ch == '/' || ch == '%' || ch == '(' || ch == ')') return true
            if (ch == '-' && i > 0) return true
        }
        return false
    }

    /**
     * Parses a simple "Qty x Rate" expression like "36x15" or "36*15" into Pair(36, 15.0).
     */
    fun extractQtyAndRate(rawInput: String): Pair<Int, Double>? {
        val norm = normalize(rawInput)
        val starIdx = norm.indexOf('*')
        if (starIdx <= 0 || starIdx != norm.lastIndexOf('*')) return null
        val left = norm.substring(0, starIdx)
        val right = norm.substring(starIdx + 1)
        if (left.any { it !in '0'..'9' }) return null
        val qty = left.toIntOrNull() ?: return null
        val rate = right.toDoubleOrNull() ?: return null
        if (qty <= 0 || qty > 1_000_000 || rate <= 0.0) return null
        return Pair(qty, MoneyMath.round2(rate))
    }

    fun evaluate(rawInput: String): Double? {
        val s = normalize(rawInput)
        if (s.isEmpty()) return null
        s.toDoubleOrNull()?.let { plain ->
            return if (plain.isFinite()) MoneyMath.round2(plain) else null
        }

        return try {
            val parser = Parser(s)
            val result = parser.parseExpression()
            if (parser.hasMore() || !result.isFinite()) null
            else MoneyMath.round2(result)
        } catch (_: Exception) {
            null
        }
    }

    fun formatCompact(value: Double): String {
        val rounded = MoneyMath.round2(value)
        return if (rounded == rounded.toLong().toDouble()) {
            rounded.toLong().toString()
        } else {
            String.format(java.util.Locale.US, "%.2f", rounded)
                .trimEnd('0')
                .trimEnd('.')
        }
    }

    private data class TermResult(val value: Double, val isPercent: Boolean)

    private class Parser(private val input: String) {
        private var pos = 0

        fun hasMore(): Boolean = pos < input.length

        private fun peek(): Char? = if (pos < input.length) input[pos] else null

        fun parseExpression(): Double {
            val first = parseTermWithPercent()
            var x = if (first.isPercent) first.value / 100.0 else first.value
            while (true) {
                when (peek()) {
                    '+' -> {
                        pos++
                        val rhs = parseTermWithPercent()
                        x += if (rhs.isPercent) (x * rhs.value / 100.0) else rhs.value
                    }
                    '-' -> {
                        pos++
                        val rhs = parseTermWithPercent()
                        x -= if (rhs.isPercent) (x * rhs.value / 100.0) else rhs.value
                    }
                    else -> return x
                }
            }
        }

        private fun parseTermWithPercent(): TermResult {
            val firstFactor = parseFactorWithPercent()
            if (peek() != '*' && peek() != '/') {
                return firstFactor
            }
            var x = if (firstFactor.isPercent) firstFactor.value / 100.0 else firstFactor.value
            while (true) {
                when (peek()) {
                    '*' -> {
                        pos++
                        val rhs = parseFactorWithPercent()
                        x *= if (rhs.isPercent) (rhs.value / 100.0) else rhs.value
                    }
                    '/' -> {
                        pos++
                        val rhs = parseFactorWithPercent()
                        val divisor = if (rhs.isPercent) (rhs.value / 100.0) else rhs.value
                        if (divisor == 0.0) throw ArithmeticException("Division by zero")
                        x /= divisor
                    }
                    else -> return TermResult(x, isPercent = false)
                }
            }
        }

        private fun parseFactorWithPercent(): TermResult {
            var value = parsePrimaryFactor()
            var hadPercent = false
            while (peek() == '%') {
                pos++
                if (hadPercent) {
                    value /= 100.0
                } else {
                    hadPercent = true
                }
            }
            return TermResult(value, hadPercent)
        }

        private fun parsePrimaryFactor(): Double {
            return when (peek()) {
                '+' -> {
                    pos++
                    val next = parseFactorWithPercent()
                    if (next.isPercent) next.value / 100.0 else next.value
                }
                '-' -> {
                    pos++
                    val next = parseFactorWithPercent()
                    -(if (next.isPercent) next.value / 100.0 else next.value)
                }
                '(' -> {
                    pos++
                    val x = parseExpression()
                    if (peek() != ')') throw IllegalArgumentException("Missing ')'")
                    pos++
                    x
                }
                else -> parseNumber()
            }
        }

        private fun parseNumber(): Double {
            val start = pos
            var dotSeen = false
            while (pos < input.length) {
                val c = input[pos]
                if (c in '0'..'9') {
                    pos++
                } else if (c == '.' && !dotSeen) {
                    dotSeen = true
                    pos++
                } else {
                    break
                }
            }
            if (start == pos) throw IllegalArgumentException("Expected number at $pos")
            return input.substring(start, pos).toDouble()
        }
    }
}
