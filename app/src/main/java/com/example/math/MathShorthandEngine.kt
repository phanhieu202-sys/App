package com.example.math

data class ShorthandSuggestion(
    val trigger: String,
    val label: String,
    val previewLatex: String,
    val replacementLatex: String,
    val matchStartIndex: Int,
)

/**
 * Provides fast shorthand & TeX autocomplete suggestions for teachers typing on mobile.
 * Example: typing "a/b" -> suggests \frac{a}{b}; typing "int" -> \int_{a}^{b} f(x)\,dx
 */
object MathShorthandEngine {

    private val fractionRegex = Regex("([A-Za-z0-9()]+)\\s*/\\s*([A-Za-z0-9()]+)$")
    private val wordTailRegex = Regex("([A-Za-z]+)$")

    fun suggest(latexInput: String): List<ShorthandSuggestion> {
        val trimmed = latexInput.trimEnd()
        if (trimmed.isEmpty()) return emptyList()
        val results = mutableListOf<ShorthandSuggestion>()

        // 1. Detect simple fraction shorthand like "a/b", "dy/dx", "1/2", "(x+1)/(x-1)"
        val fracMatch = fractionRegex.find(trimmed)
        if (fracMatch != null) {
            val num = fracMatch.groupValues[1].removeSurrounding("(", ")")
            val den = fracMatch.groupValues[2].removeSurrounding("(", ")")
            val latex = "\\frac{$num}{$den}"
            results.add(
                ShorthandSuggestion(
                    trigger = fracMatch.value,
                    label = "Phân số",
                    previewLatex = latex,
                    replacementLatex = latex,
                    matchStartIndex = fracMatch.range.first,
                )
            )
        }

        // 2. Keyword shorthand triggers at end of input (not already prefixed by '\')
        val tailMatch = wordTailRegex.find(trimmed)
        if (tailMatch != null) {
            val start = tailMatch.range.first
            val precededByBackslash = start > 0 && trimmed[start - 1] == '\\'
            val word = tailMatch.groupValues[1].lowercase()
            if (!precededByBackslash) {
                when {
                    word == "int" || word == "tp" -> {
                        results.add(
                            ShorthandSuggestion(word, "Tích phân", "\\int_{a}^{b} f(x)\\,dx", "\\int_{a}^{b} f(x)\\,dx", start)
                        )
                        results.add(
                            ShorthandSuggestion(word, "Nguyên hàm", "\\int f(x)\\,dx", "\\int f(x)\\,dx", start)
                        )
                    }
                    word == "lim" -> {
                        results.add(
                            ShorthandSuggestion(word, "Giới hạn ∞", "\\lim_{x \\to +\\infty}", "\\lim_{x \\to +\\infty} ", start)
                        )
                        results.add(
                            ShorthandSuggestion(word, "Giới hạn x₀", "\\lim_{x \\to x_0}", "\\lim_{x \\to x_0} ", start)
                        )
                    }
                    word == "sqrt" || word == "can" -> {
                        results.add(
                            ShorthandSuggestion(word, "Căn bậc 2", "\\sqrt{x}", "\\sqrt{}", start)
                        )
                        results.add(
                            ShorthandSuggestion(word, "Căn bậc n", "\\sqrt[n]{x}", "\\sqrt[n]{}", start)
                        )
                    }
                    word == "vec" || word == "vt" -> {
                        results.add(
                            ShorthandSuggestion(word, "Vectơ AB", "\\overrightarrow{AB}", "\\overrightarrow{AB}", start)
                        )
                        results.add(
                            ShorthandSuggestion(word, "Vectơ a", "\\vec{a}", "\\vec{a}", start)
                        )
                    }
                    word == "he" || word == "sys" || word == "cases" -> {
                        results.add(
                            ShorthandSuggestion(
                                word,
                                "Hệ 2 PT",
                                "\\begin{cases} x + y = 3 \\\\ 2x - y = 0 \\end{cases}",
                                "\\begin{cases} x + y = 3 \\\\ 2x - y = 0 \\end{cases}",
                                start,
                            )
                        )
                    }
                    word == "mat" -> {
                        results.add(
                            ShorthandSuggestion(
                                word,
                                "Ma trận 2×2",
                                "\\begin{pmatrix} a & b \\\\ c & d \\end{pmatrix}",
                                "\\begin{pmatrix} a & b \\\\ c & d \\end{pmatrix}",
                                start,
                            )
                        )
                    }
                    word == "sum" || word == "tong" -> {
                        results.add(
                            ShorthandSuggestion(word, "Tổng Sigma", "\\sum_{i=1}^{n}", "\\sum_{i=1}^{n} ", start)
                        )
                    }
                    word == "td" || word == "iff" -> {
                        results.add(
                            ShorthandSuggestion(word, "Tương đương", "\\Leftrightarrow", "\\Leftrightarrow ", start)
                        )
                    }
                    word == "sr" || word == "imp" -> {
                        results.add(
                            ShorthandSuggestion(word, "Suy ra", "\\Rightarrow", "\\Rightarrow ", start)
                        )
                    }
                    word == "inf" || word == "vc" -> {
                        results.add(
                            ShorthandSuggestion(word, "Vô cực", "\\infty", "\\infty", start)
                        )
                    }
                    word == "delta" || word == "dt" -> {
                        results.add(
                            ShorthandSuggestion(word, "Delta Δ", "\\Delta", "\\Delta", start)
                        )
                    }
                    word == "log" -> {
                        results.add(
                            ShorthandSuggestion(word, "Logarit cơ số a", "\\log_{a} b", "\\log_{a} ", start)
                        )
                    }
                    word == "sin" || word == "cos" || word == "tan" || word == "cot" -> {
                        results.add(
                            ShorthandSuggestion(word, "Lượng giác", "\\$word x", "\\$word ", start)
                        )
                    }
                }
            }
        }

        return results.take(4)
    }

    fun applySuggestion(current: String, suggestion: ShorthandSuggestion): String {
        val prefix = current.substring(0, suggestion.matchStartIndex.coerceIn(0, current.length))
        return prefix + suggestion.replacementLatex
    }
}
