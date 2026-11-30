package com.example.domain

/**
 * Pure-Kotlin safe recursive-descent mathematical expression evaluator.
 * Supports +, -, *, /, %, ^, parentheses, and decimals.
 */
object MathEvaluator {
    fun evaluate(expression: String): Result<Double> {
        val cleaned = expression.replace(" ", "")
            .replace("×", "*")
            .replace("÷", "/")
            .replace("−", "-")
        if (cleaned.isEmpty()) return Result.failure(IllegalArgumentException("Empty expression"))

        return try {
            val parser = Parser(cleaned)
            val result = parser.parseExpression()
            if (parser.pos != cleaned.length) {
                Result.failure(IllegalArgumentException("Unexpected character at ${parser.pos}"))
            } else {
                Result.success(result)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private class Parser(private val str: String) {
        var pos = 0

        private fun ch(): Char = if (pos < str.length) str[pos] else '\u0000'

        fun parseExpression(): Double {
            var x = parseTerm()
            while (true) {
                when (ch()) {
                    '+' -> { pos++; x += parseTerm() }
                    '-' -> { pos++; x -= parseTerm() }
                    else -> return x
                }
            }
        }

        private fun parseTerm(): Double {
            var x = parseFactor()
            while (true) {
                when (ch()) {
                    '*' -> { pos++; x *= parseFactor() }
                    '/' -> {
                        pos++
                        val d = parseFactor()
                        if (d == 0.0) throw ArithmeticException("Division by zero")
                        x /= d
                    }
                    '%' -> { pos++; x %= parseFactor() }
                    else -> return x
                }
            }
        }

        private fun parseFactor(): Double {
            if (ch() == '+') { pos++; return parseFactor() }
            if (ch() == '-') { pos++; return -parseFactor() }
            var x: Double
            val startPos = pos
            if (ch() == '(') {
                pos++
                x = parseExpression()
                if (ch() != ')') throw IllegalArgumentException("Missing closing parenthesis")
                pos++
            } else if (ch() in '0'..'9' || ch() == '.') {
                while (ch() in '0'..'9' || ch() == '.') pos++
                x = str.substring(startPos, pos).toDouble()
            } else {
                throw IllegalArgumentException("Unexpected character: ${ch()}")
            }
            if (ch() == '^') {
                pos++
                x = Math.pow(x, parseFactor())
            }
            return x
        }
    }
}
