package com.liquidsearch.app.util

import java.text.DecimalFormat
import kotlin.math.pow

object MathEvaluator {
    private val formatter = DecimalFormat("#,##0.######")

    /**
     * Evaluates basic arithmetic expressions like "245 * 18", "(120 + 45) / 3", or "2^10".
     * Returns a formatted string if the input is a valid non-trivial expression, or null otherwise.
     */
    fun tryEvaluate(rawInput: String): String? {
        val cleaned = rawInput
            .replace("×", "*")
            .replace("÷", "/")
            .replace(" ", "")
            .trim()

        if (cleaned.length < 3) return null
        if (!cleaned.any { it in listOf('+', '-', '*', '/', '^') }) return null
        if (!cleaned.all { it.isDigit() || it in "+-*/^()." }) return null

        return try {
            val parser = Parser(cleaned)
            val result = parser.parseExpression()
            if (!parser.isAtEnd() || result.isNaN() || result.isInfinite()) {
                null
            } else {
                formatter.format(result)
            }
        } catch (_: Exception) {
            null
        }
    }

    private class Parser(private val expr: String) {
        private var pos = 0

        fun isAtEnd(): Boolean = pos >= expr.length

        fun parseExpression(): Double {
            var x = parseTerm()
            while (pos < expr.length) {
                when (expr[pos]) {
                    '+' -> { pos++; x += parseTerm() }
                    '-' -> { pos++; x -= parseTerm() }
                    else -> return x
                }
            }
            return x
        }

        private fun parseTerm(): Double {
            var x = parsePower()
            while (pos < expr.length) {
                when (expr[pos]) {
                    '*' -> { pos++; x *= parsePower() }
                    '/' -> { pos++; x /= parsePower() }
                    else -> return x
                }
            }
            return x
        }

        private fun parsePower(): Double {
            var x = parseFactor()
            if (pos < expr.length && expr[pos] == '^') {
                pos++
                x = x.pow(parsePower())
            }
            return x
        }

        private fun parseFactor(): Double {
            if (pos < expr.length && expr[pos] == '+') {
                pos++
                return parseFactor()
            }
            if (pos < expr.length && expr[pos] == '-') {
                pos++
                return -parseFactor()
            }
            if (pos < expr.length && expr[pos] == '(') {
                pos++
                val value = parseExpression()
                if (pos >= expr.length || expr[pos] != ')') {
                    throw IllegalArgumentException("Unclosed parenthesis")
                }
                pos++
                return value
            }

            val start = pos
            while (pos < expr.length && (expr[pos].isDigit() || expr[pos] == '.')) {
                pos++
            }
            if (start == pos) throw IllegalArgumentException("Expected number")
            return expr.substring(start, pos).toDouble()
        }
    }
}
