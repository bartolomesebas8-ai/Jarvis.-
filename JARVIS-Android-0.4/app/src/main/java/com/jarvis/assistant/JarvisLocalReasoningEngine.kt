package com.jarvis.assistant

import java.util.Locale
import java.text.Normalizer

/**
 * Razonador aritmético local seguro: analiza expresiones con un parser pequeño,
 * sin eval(), scripts, red ni ejecución de código proporcionado por el usuario.
 */
object JarvisLocalReasoningEngine {
    fun looksLikeCalculation(text: String): Boolean {
        val value = expressionFrom(text)
        return value != null && value.any { it.isDigit() } &&
            (value.any { it in "+-*/()" } || Regex("\\b(mas|menos|por|entre)\\b").containsMatchIn(text))
    }

    fun calculate(message: String): String? {
        val expression = expressionFrom(message) ?: return null
        return runCatching {
            val parser = Parser(expression)
            val result = parser.parse()
            if (!result.isFinite()) return null
            val formatted = if (result % 1.0 == 0.0 && kotlin.math.abs(result) < 1.0e15) {
                result.toLong().toString()
            } else {
                String.format(Locale("es", "PE"), "%.8f", result).trimEnd('0').trimEnd(',')
            }
            "El resultado es $formatted."
        }.getOrNull()
    }

    private fun expressionFrom(input: String): String? {
        var value = Normalizer.normalize(input.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace("¿", "").replace("?", "").replace("¡", "").trim()
        val prefixes = listOf("cuanto es ", "cuanto da ", "calcula ", "resuelve ", "resultado de ", "cuanto seria ")
        prefixes.forEach { prefix -> if (value.startsWith(prefix)) value = value.removePrefix(prefix) }
        value = Regex("(\\d+(?:[.,]\\d+)?)\\s*%\\s*de\\s*").replace(value) { match ->
            "(${match.groupValues[1].replace(',', '.')}/100)*"
        }
        value = value.replace(Regex("\\bmas\\b"), "+")
            .replace(Regex("\\bmenos\\b"), "-")
            .replace(Regex("\\bpor\\b"), "*")
            .replace(Regex("\\bentre\\b"), "/")
            .replace("×", "*").replace("÷", "/")
            .replace(",", ".").trim()
        if (value.isBlank() || value.length > 80) return null
        if (!value.all { it.isDigit() || it in "+-*/(). " }) return null
        return value
    }

    private class Parser(private val source: String) {
        private var index = 0
        fun parse(): Double {
            val result = expression()
            skipSpaces()
            require(index == source.length) { "Unexpected input" }
            return result
        }
        private fun expression(): Double {
            var value = term()
            while (true) {
                skipSpaces()
                value = when {
                    take('+') -> value + term()
                    take('-') -> value - term()
                    else -> return value
                }
            }
        }
        private fun term(): Double {
            var value = factor()
            while (true) {
                skipSpaces()
                value = when {
                    take('*') -> value * factor()
                    take('/') -> {
                        val divisor = factor()
                        require(divisor != 0.0) { "Division by zero" }
                        value / divisor
                    }
                    else -> return value
                }
            }
        }
        private fun factor(): Double {
            skipSpaces()
            if (take('+')) return factor()
            if (take('-')) return -factor()
            if (take('(')) {
                val value = expression()
                skipSpaces()
                require(take(')')) { "Missing parenthesis" }
                return value
            }
            val start = index
            var dots = 0
            while (index < source.length && (source[index].isDigit() || source[index] == '.')) {
                if (source[index] == '.') dots++
                require(dots <= 1) { "Invalid number" }
                index++
            }
            require(index > start) { "Number expected" }
            return source.substring(start, index).toDouble()
        }
        private fun take(char: Char): Boolean {
            if (index < source.length && source[index] == char) { index++; return true }
            return false
        }
        private fun skipSpaces() { while (index < source.length && source[index].isWhitespace()) index++ }
    }
}
