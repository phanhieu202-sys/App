package com.example.math

import com.example.model.AccentType
import com.example.model.MathNode

/**
 * Recursive-descent LaTeX parser tailored for Vietnamese secondary & high school mathematics.
 * Supports fractions, radicals, scripts, integrals/sums/limits, vectors/accents,
 * auto-stretching delimiters, matrices, systems of equations (cases), aligned lines,
 * blackboard bold sets, Greek letters, geometry, and logic notation.
 */
object LatexParser {

    fun parse(input: String): MathNode {
        val cleaned = input.trim()
        if (cleaned.isEmpty()) return MathNode.Row(emptyList())
        val parser = ParserState(cleaned)
        return parser.parseExpression()
    }

    private val symbolTable: Map<String, Pair<String, Boolean>> = mapOf(
        // Greek lowercase
        "alpha" to ("α" to true),
        "beta" to ("β" to true),
        "gamma" to ("γ" to true),
        "delta" to ("δ" to true),
        "epsilon" to ("ϵ" to true),
        "varepsilon" to ("ε" to true),
        "zeta" to ("ζ" to true),
        "eta" to ("η" to true),
        "theta" to ("θ" to true),
        "vartheta" to ("ϑ" to true),
        "iota" to ("ι" to true),
        "kappa" to ("κ" to true),
        "lambda" to ("λ" to true),
        "mu" to ("μ" to true),
        "nu" to ("ν" to true),
        "xi" to ("ξ" to true),
        "pi" to ("π" to false),
        "rho" to ("ρ" to true),
        "sigma" to ("σ" to true),
        "tau" to ("τ" to true),
        "upsilon" to ("υ" to true),
        "phi" to ("ϕ" to true),
        "varphi" to ("φ" to true),
        "chi" to ("χ" to true),
        "psi" to ("ψ" to true),
        "omega" to ("ω" to true),
        // Greek uppercase
        "Gamma" to ("Γ" to false),
        "Delta" to ("Δ" to false),
        "Theta" to ("Θ" to false),
        "Lambda" to ("Λ" to false),
        "Xi" to ("Ξ" to false),
        "Pi" to ("Π" to false),
        "Sigma" to ("Σ" to false),
        "Phi" to ("Φ" to false),
        "Psi" to ("Ψ" to false),
        "Omega" to ("Ω" to false),
        // Operators & relations
        "pm" to ("±" to false),
        "mp" to ("∓" to false),
        "times" to ("×" to false),
        "cdot" to ("·" to false),
        "div" to ("÷" to false),
        "neq" to ("≠" to false),
        "ne" to ("≠" to false),
        "le" to ("≤" to false),
        "leq" to ("≤" to false),
        "ge" to ("≥" to false),
        "geq" to ("≥" to false),
        "approx" to ("≈" to false),
        "equiv" to ("≡" to false),
        "sim" to ("∼" to false),
        "simeq" to ("≃" to false),
        "cong" to ("≅" to false),
        "infty" to ("∞" to false),
        "partial" to ("∂" to false),
        "nabla" to ("∇" to false),
        // Set theory & Logic
        "in" to ("∈" to false),
        "notin" to ("∉" to false),
        "subset" to ("⊂" to false),
        "subseteq" to ("⊆" to false),
        "supset" to ("⊃" to false),
        "supseteq" to ("⊇" to false),
        "cup" to ("∪" to false),
        "cap" to ("∩" to false),
        "setminus" to ("∖" to false),
        "emptyset" to ("∅" to false),
        "varnothing" to ("∅" to false),
        "forall" to ("∀" to false),
        "exists" to ("∃" to false),
        "nexists" to ("∄" to false),
        "neg" to ("¬" to false),
        "lnot" to ("¬" to false),
        "land" to ("∧" to false),
        "wedge" to ("∧" to false),
        "lor" to ("∨" to false),
        "vee" to ("∨" to false),
        "Rightarrow" to ("⇒" to false),
        "implies" to ("⇒" to false),
        "Leftarrow" to ("⇐" to false),
        "Leftrightarrow" to ("⇔" to false),
        "iff" to ("⇔" to false),
        "to" to ("→" to false),
        "rightarrow" to ("→" to false),
        "leftarrow" to ("←" to false),
        "leftrightarrow" to ("↔" to false),
        "mapsto" to ("↦" to false),
        // Geometry & misc
        "angle" to ("∠" to false),
        "triangle" to ("△" to false),
        "perp" to ("⊥" to false),
        "parallel" to ("∥" to false),
        "circ" to ("°" to false),
        "degree" to ("°" to false),
        "cdots" to ("⋯" to false),
        "ldots" to ("…" to false),
        "dots" to ("…" to false),
        "vdots" to ("⋮" to false),
        "ddots" to ("⋱" to false),
        "therefore" to ("∴" to false),
        "because" to ("∵" to false),
        "prime" to ("′" to false),
    )

    private val functionNames = setOf(
        "sin", "cos", "tan", "cot", "sec", "csc",
        "arcsin", "arccos", "arctan", "arccot",
        "sinh", "cosh", "tanh",
        "log", "ln", "lg", "exp", "det", "gcd", "mod", "deg"
    )

    private val blackboardMap = mapOf(
        "N" to "ℕ",
        "Z" to "ℤ",
        "Q" to "ℚ",
        "R" to "ℝ",
        "C" to "ℂ",
        "P" to "ℙ",
        "E" to "𝔼",
    )

    private class ParserState(private val src: String) {
        var pos = 0

        fun parseExpression(stopTokens: Set<String> = emptySet()): MathNode {
            val nodes = mutableListOf<MathNode>()
            while (pos < src.length) {
                skipWhitespace()
                if (pos >= src.length) break
                if (shouldStop(stopTokens)) break

                val atom = parseAtom() ?: break
                val withScripts = attachScripts(atom)
                nodes.add(withScripts)
            }
            return when (nodes.size) {
                0 -> MathNode.Row(emptyList())
                1 -> nodes[0]
                else -> MathNode.Row(nodes)
            }
        }

        private fun shouldStop(stopTokens: Set<String>): Boolean {
            if (stopTokens.isEmpty()) return false
            for (token in stopTokens) {
                if (src.startsWith(token, pos)) return true
            }
            return false
        }

        private fun attachScripts(base: MathNode): MathNode {
            var sub: MathNode? = null
            var sup: MathNode? = null
            var loop = true
            while (loop && pos < src.length) {
                skipWhitespace()
                when {
                    pos < src.length && src[pos] == '_' -> {
                        pos++
                        sub = parseGroupOrAtom()
                    }
                    pos < src.length && src[pos] == '^' -> {
                        pos++
                        sup = parseGroupOrAtom()
                    }
                    pos < src.length && src[pos] == '\'' -> {
                        var primes = ""
                        while (pos < src.length && src[pos] == '\'') {
                            primes += "′"
                            pos++
                        }
                        val primeNode = MathNode.Operator(primes)
                        sup = if (sup == null) primeNode else MathNode.Row(listOf(sup, primeNode))
                    }
                    else -> loop = false
                }
            }
            if (sub == null && sup == null) return base
            if (base is MathNode.BigOp) {
                return base.copy(lower = sub ?: base.lower, upper = sup ?: base.upper)
            }
            return MathNode.SubSup(base = base, sub = sub, sup = sup)
        }

        private fun parseGroupOrAtom(): MathNode {
            skipWhitespace()
            if (pos >= src.length) return MathNode.Row(emptyList())
            if (src[pos] == '{') {
                pos++
                val content = parseExpression(setOf("}"))
                if (pos < src.length && src[pos] == '}') pos++
                return content
            }
            return parseAtom() ?: MathNode.Row(emptyList())
        }

        private fun parseAtom(): MathNode? {
            skipWhitespace()
            if (pos >= src.length) return null
            val ch = src[pos]
            return when (ch) {
                '{' -> {
                    pos++
                    val content = parseExpression(setOf("}"))
                    if (pos < src.length && src[pos] == '}') pos++
                    content
                }
                '}' -> null
                '\\' -> parseCommand()
                in '0'..'9' -> {
                    val start = pos
                    while (pos < src.length && (src[pos].isDigit() || src[pos] == '.')) pos++
                    MathNode.NumberNode(src.substring(start, pos))
                }
                '+', '-', '=', '<', '>', ',', ';', ':', '!', '|', '/', '*' -> {
                    pos++
                    val display = when (ch) {
                        '-' -> "−"
                        '*' -> "·"
                        else -> ch.toString()
                    }
                    MathNode.Operator(display)
                }
                '(', ')', '[', ']' -> {
                    pos++
                    MathNode.Operator(ch.toString())
                }
                else -> {
                    pos++
                    val isLetter = ch.isLetter()
                    MathNode.Identifier(ch.toString(), italic = isLetter)
                }
            }
        }

        private fun parseCommand(): MathNode {
            pos++ // skip '\'
            if (pos >= src.length) return MathNode.Text("\\")

            // Single non-letter control symbol like \, \; \! \{ \} \\
            val first = src[pos]
            if (!first.isLetter()) {
                pos++
                return when (first) {
                    ',' -> MathNode.Space(0.18f)
                    ';' -> MathNode.Space(0.30f)
                    ':' -> MathNode.Space(0.24f)
                    '!' -> MathNode.Space(0.0f)
                    ' ' -> MathNode.Space(0.32f)
                    '{' -> MathNode.Operator("{")
                    '}' -> MathNode.Operator("}")
                    '|' -> MathNode.Operator("‖")
                    '\\' -> MathNode.Space(0.4f)
                    else -> MathNode.Operator(first.toString())
                }
            }

            val start = pos
            while (pos < src.length && src[pos].isLetter()) pos++
            val cmd = src.substring(start, pos)

            return when (cmd) {
                "frac", "dfrac", "tfrac", "cfrac" -> {
                    val num = parseGroupOrAtom()
                    val den = parseGroupOrAtom()
                    MathNode.Fraction(num, den)
                }
                "sqrt" -> {
                    skipWhitespace()
                    var index: MathNode? = null
                    if (pos < src.length && src[pos] == '[') {
                        pos++
                        index = parseExpression(setOf("]"))
                        if (pos < src.length && src[pos] == ']') pos++
                    }
                    val radicand = parseGroupOrAtom()
                    MathNode.Sqrt(radicand = radicand, index = index)
                }
                "int" -> MathNode.BigOp(symbol = "∫")
                "iint" -> MathNode.BigOp(symbol = "∬")
                "oint" -> MathNode.BigOp(symbol = "∮")
                "sum" -> MathNode.BigOp(symbol = "∑")
                "prod" -> MathNode.BigOp(symbol = "∏")
                "lim" -> MathNode.BigOp(symbol = "lim", isWordOperator = true)
                "max" -> MathNode.BigOp(symbol = "max", isWordOperator = true)
                "min" -> MathNode.BigOp(symbol = "min", isWordOperator = true)
                "vec" -> MathNode.Accent(AccentType.VEC, parseGroupOrAtom())
                "overrightarrow" -> MathNode.Accent(AccentType.OVERARROW, parseGroupOrAtom())
                "overline", "bar" -> MathNode.Accent(AccentType.OVERLINE, parseGroupOrAtom())
                "hat" -> MathNode.Accent(AccentType.HAT, parseGroupOrAtom())
                "widehat" -> MathNode.Accent(AccentType.WIDEHAT, parseGroupOrAtom())
                "tilde", "widetilde" -> MathNode.Accent(AccentType.TILDE, parseGroupOrAtom())
                "mathbb" -> {
                    val inner = extractRawBracedOrChar()
                    val mapped = inner.map { ch -> blackboardMap[ch.toString()] ?: ch.toString() }.joinToString("")
                    MathNode.Text(mapped)
                }
                "text", "mathrm", "operatorname", "mbox" -> {
                    val inner = extractRawBracedOrChar()
                    MathNode.Text(inner)
                }
                "mathbf", "textbf", "boldsymbol" -> {
                    val inner = extractRawBracedOrChar()
                    MathNode.Text(inner, isBold = true)
                }
                "quad" -> MathNode.Space(0.9f)
                "qquad" -> MathNode.Space(1.6f)
                "left" -> parseDelimited()
                "right" -> MathNode.Row(emptyList())
                "begin" -> parseEnvironment()
                "limits", "displaystyle", "textstyle", "scriptstyle" -> MathNode.Row(emptyList())
                in functionNames -> MathNode.Text(cmd)
                else -> {
                    val entry = symbolTable[cmd]
                    if (entry != null) {
                        if (entry.second) {
                            MathNode.Identifier(entry.first, italic = true)
                        } else {
                            MathNode.Operator(entry.first)
                        }
                    } else {
                        MathNode.Text(cmd)
                    }
                }
            }
        }

        private fun parseDelimited(): MathNode {
            val leftDelim = readDelimiterToken()
            val inner = parseExpression(setOf("\\right"))
            var rightDelim = ""
            if (src.startsWith("\\right", pos)) {
                pos += "\\right".length
                rightDelim = readDelimiterToken()
            }
            return MathNode.Delimited(left = leftDelim, right = rightDelim, content = inner)
        }

        private fun readDelimiterToken(): String {
            skipWhitespace()
            if (pos >= src.length) return ""
            if (src[pos] == '.') {
                pos++
                return ""
            }
            if (src[pos] == '\\') {
                pos++
                if (pos >= src.length) return ""
                val ch = src[pos]
                return when (ch) {
                    '{', '}', '|' -> {
                        pos++
                        if (ch == '|') "‖" else ch.toString()
                    }
                    else -> {
                        val start = pos
                        while (pos < src.length && src[pos].isLetter()) pos++
                        when (src.substring(start, pos)) {
                            "langle" -> "⟨"
                            "rangle" -> "⟩"
                            "lvert", "rvert" -> "|"
                            "lVert", "rVert" -> "‖"
                            "lfloor" -> "⌊"
                            "rfloor" -> "⌋"
                            "lceil" -> "⌈"
                            "rceil" -> "⌉"
                            else -> ""
                        }
                    }
                }
            }
            val ch = src[pos++]
            return ch.toString()
        }

        private fun parseEnvironment(): MathNode {
            val envName = extractRawBracedOrChar()
            val endToken = "\\end{$envName}"
            val rows = mutableListOf<List<MathNode>>()
            var currentRow = mutableListOf<MathNode>()

            while (pos < src.length && !src.startsWith(endToken, pos)) {
                val cell = parseExpression(setOf("&", "\\\\", endToken))
                currentRow.add(cell)
                skipWhitespace()
                when {
                    src.startsWith("&", pos) -> pos++
                    src.startsWith("\\\\", pos) -> {
                        pos += 2
                        rows.add(currentRow)
                        currentRow = mutableListOf()
                    }
                    src.startsWith(endToken, pos) -> break
                    else -> break
                }
            }
            if (currentRow.isNotEmpty()) {
                rows.add(currentRow)
            }
            if (src.startsWith(endToken, pos)) {
                pos += endToken.length
            }

            return when (envName) {
                "cases", "dcases" -> MathNode.Matrix(
                    rows = rows,
                    leftDelim = "{",
                    rightDelim = "",
                    isCases = true,
                )
                "pmatrix" -> MathNode.Matrix(rows = rows, leftDelim = "(", rightDelim = ")")
                "bmatrix" -> MathNode.Matrix(rows = rows, leftDelim = "[", rightDelim = "]")
                "Bmatrix" -> MathNode.Matrix(rows = rows, leftDelim = "{", rightDelim = "}")
                "vmatrix" -> MathNode.Matrix(rows = rows, leftDelim = "|", rightDelim = "|")
                "Vmatrix" -> MathNode.Matrix(rows = rows, leftDelim = "‖", rightDelim = "‖")
                "aligned", "align", "align*", "gathered", "gather", "eqnarray" -> MathNode.Matrix(
                    rows = rows,
                    leftDelim = "",
                    rightDelim = "",
                    isAligned = true,
                )
                else -> MathNode.Matrix(rows = rows, leftDelim = "", rightDelim = "")
            }
        }

        private fun extractRawBracedOrChar(): String {
            skipWhitespace()
            if (pos >= src.length) return ""
            if (src[pos] != '{') {
                return src[pos++].toString()
            }
            pos++ // skip '{'
            var depth = 1
            val start = pos
            while (pos < src.length && depth > 0) {
                when (src[pos]) {
                    '{' -> depth++
                    '}' -> depth--
                }
                if (depth > 0) pos++
            }
            val result = src.substring(start, pos)
            if (pos < src.length && src[pos] == '}') pos++
            return result
        }

        private fun skipWhitespace() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }
    }
}
