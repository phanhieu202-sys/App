package com.example.math

import org.w3c.dom.Element
import org.w3c.dom.Node

data class OmmlConversionResult(
    val latex: String,
    val rawTextFallback: String,
    val hasComplexityWarning: Boolean,
    val warningReason: String?,
)

/**
 * Converts Microsoft Word Office Math Markup Language (OMML) XML DOM elements
 * (m:oMath / m:oMathPara) into clean LaTeX while tracking Word-mobile risk flags
 * for the "So sánh: Xem gốc vs Xem chuẩn" diagnostic mode.
 */
object OmmlToLatexConverter {

    private val unicodeToLatex = mapOf(
        "∞" to "\\infty",
        "→" to "\\to ",
        "⇒" to "\\Rightarrow ",
        "⇔" to "\\Leftrightarrow ",
        "≤" to "\\le ",
        "≥" to "\\ge ",
        "≠" to "\\ne ",
        "≈" to "\\approx ",
        "±" to "\\pm ",
        "×" to "\\times ",
        "·" to "\\cdot ",
        "÷" to "\\div ",
        "∈" to "\\in ",
        "∉" to "\\notin ",
        "⊂" to "\\subset ",
        "⊆" to "\\subseteq ",
        "∪" to "\\cup ",
        "∩" to "\\cap ",
        "∅" to "\\emptyset ",
        "∀" to "\\forall ",
        "∃" to "\\exists ",
        "⊥" to "\\perp ",
        "∥" to "\\parallel ",
        "∠" to "\\angle ",
        "△" to "\\triangle ",
        "α" to "\\alpha ",
        "β" to "\\beta ",
        "γ" to "\\gamma ",
        "δ" to "\\delta ",
        "Δ" to "\\Delta ",
        "ε" to "\\varepsilon ",
        "θ" to "\\theta ",
        "λ" to "\\lambda ",
        "μ" to "\\mu ",
        "π" to "\\pi ",
        "φ" to "\\varphi ",
        "ω" to "\\omega ",
        "Ω" to "\\Omega ",
        "Σ" to "\\Sigma ",
        "ℕ" to "\\mathbb{N}",
        "ℤ" to "\\mathbb{Z}",
        "ℚ" to "\\mathbb{Q}",
        "ℝ" to "\\mathbb{R}",
        "ℂ" to "\\mathbb{C}",
        "−" to "-",
        "∫" to "\\int",
        "∑" to "\\sum",
        "∏" to "\\prod",
    )

    fun convert(element: Element): OmmlConversionResult {
        val reasons = mutableSetOf<String>()
        val latex = convertNode(element, reasons, depth = 0).trim()
        val rawFallback = extractPlainText(element).trim()
        val warningReason = reasons.firstOrNull()
        return OmmlConversionResult(
            latex = latex.ifEmpty { rawFallback },
            rawTextFallback = rawFallback.ifEmpty { latex },
            hasComplexityWarning = reasons.isNotEmpty(),
            warningReason = warningReason,
        )
    }

    private fun localName(node: Node): String {
        val ln = node.localName
        if (!ln.isNullOrEmpty()) return ln
        val name = node.nodeName ?: return ""
        val idx = name.indexOf(':')
        return if (idx >= 0) name.substring(idx + 1) else name
    }

    private fun childElements(element: Element): List<Element> {
        val list = mutableListOf<Element>()
        val children = element.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i)
            if (child is Element) list.add(child)
        }
        return list
    }

    private fun findChild(element: Element, name: String): Element? =
        childElements(element).firstOrNull { localName(it) == name }

    private fun findChildren(element: Element, name: String): List<Element> =
        childElements(element).filter { localName(it) == name }

    private fun getValAttr(element: Element?): String? {
        if (element == null) return null
        val attrs = element.attributes ?: return null
        for (i in 0 until attrs.length) {
            val attr = attrs.item(i)
            if (localName(attr) == "val") return attr.nodeValue
        }
        return null
    }

    private fun convertChildren(element: Element, reasons: MutableSet<String>, depth: Int): String {
        val sb = StringBuilder()
        for (child in childElements(element)) {
            sb.append(convertNode(child, reasons, depth))
        }
        return sb.toString()
    }

    private fun convertNode(element: Element, reasons: MutableSet<String>, depth: Int): String {
        return when (localName(element)) {
            "oMathPara", "oMath", "e", "box", "groupChr" -> convertChildren(element, reasons, depth)
            "r" -> convertMathRun(element)
            "f" -> convertFraction(element, reasons, depth)
            "rad" -> convertRadical(element, reasons, depth)
            "sSup" -> {
                val base = findChild(element, "e")?.let { convertChildren(it, reasons, depth + 1) }.orEmpty()
                val sup = findChild(element, "sup")?.let { convertChildren(it, reasons, depth + 1) }.orEmpty()
                "${wrapIfNeeded(base)}^{$sup}"
            }
            "sSub" -> {
                val base = findChild(element, "e")?.let { convertChildren(it, reasons, depth + 1) }.orEmpty()
                val sub = findChild(element, "sub")?.let { convertChildren(it, reasons, depth + 1) }.orEmpty()
                "${wrapIfNeeded(base)}_{$sub}"
            }
            "sSubSup" -> {
                val base = findChild(element, "e")?.let { convertChildren(it, reasons, depth + 1) }.orEmpty()
                val sub = findChild(element, "sub")?.let { convertChildren(it, reasons, depth + 1) }.orEmpty()
                val sup = findChild(element, "sup")?.let { convertChildren(it, reasons, depth + 1) }.orEmpty()
                "${wrapIfNeeded(base)}_{$sub}^{$sup}"
            }
            "nary" -> convertNary(element, reasons, depth)
            "d" -> convertDelimiter(element, reasons, depth)
            "m" -> convertMatrix(element, reasons, depth)
            "eqArr" -> convertEqArray(element, reasons, depth)
            "acc" -> convertAccent(element, reasons, depth)
            "bar" -> {
                val base = findChild(element, "e")?.let { convertChildren(it, reasons, depth + 1) }.orEmpty()
                "\\overline{$base}"
            }
            "func" -> {
                val fName = findChild(element, "fName")?.let { convertChildren(it, reasons, depth + 1) }.orEmpty().trim()
                val arg = findChild(element, "e")?.let { convertChildren(it, reasons, depth + 1) }.orEmpty()
                if (fName.startsWith("\\lim")) "$fName $arg" else "$fName $arg"
            }
            "limLow" -> {
                val base = findChild(element, "e")?.let { convertChildren(it, reasons, depth + 1) }.orEmpty().trim()
                val lim = findChild(element, "lim")?.let { convertChildren(it, reasons, depth + 1) }.orEmpty().trim()
                val op = if (base == "lim" || base == "\\lim") "\\lim" else base
                "${op}_{$lim}"
            }
            "limUpp" -> {
                val base = findChild(element, "e")?.let { convertChildren(it, reasons, depth + 1) }.orEmpty().trim()
                val lim = findChild(element, "lim")?.let { convertChildren(it, reasons, depth + 1) }.orEmpty().trim()
                "$base^{$lim}"
            }
            else -> convertChildren(element, reasons, depth)
        }
    }

    private fun convertMathRun(element: Element): String {
        val sb = StringBuilder()
        for (child in childElements(element)) {
            if (localName(child) == "t") {
                val raw = child.textContent ?: ""
                sb.append(mapUnicodeString(raw))
            }
        }
        return sb.toString()
    }

    private fun mapUnicodeString(raw: String): String {
        val out = StringBuilder()
        for (ch in raw) {
            val s = ch.toString()
            out.append(unicodeToLatex[s] ?: s)
        }
        return out.toString()
    }

    private fun convertFraction(element: Element, reasons: MutableSet<String>, depth: Int): String {
        if (depth >= 1) {
            reasons.add("Phân số lồng nhau thường bị thu nhỏ hoặc lệch dòng trên Word di động")
        }
        val num = findChild(element, "num")?.let { convertChildren(it, reasons, depth + 1) }.orEmpty().trim()
        val den = findChild(element, "den")?.let { convertChildren(it, reasons, depth + 1) }.orEmpty().trim()
        return "\\frac{$num}{$den}"
    }

    private fun convertRadical(element: Element, reasons: MutableSet<String>, depth: Int): String {
        val deg = findChild(element, "deg")?.let { convertChildren(it, reasons, depth + 1) }.orEmpty().trim()
        val base = findChild(element, "e")?.let { convertChildren(it, reasons, depth + 1) }.orEmpty().trim()
        return if (deg.isNotEmpty()) {
            "\\sqrt[$deg]{$base}"
        } else {
            "\\sqrt{$base}"
        }
    }

    private fun convertNary(element: Element, reasons: MutableSet<String>, depth: Int): String {
        val pr = findChild(element, "naryPr")
        val chr = getValAttr(pr?.let { findChild(it, "chr") }) ?: "∫"
        val cmd = when (chr) {
            "∑" -> "\\sum"
            "∏" -> "\\prod"
            "∬" -> "\\iint"
            "∮" -> "\\oint"
            else -> "\\int"
        }
        val sub = findChild(element, "sub")?.let { convertChildren(it, reasons, depth + 1) }.orEmpty().trim()
        val sup = findChild(element, "sup")?.let { convertChildren(it, reasons, depth + 1) }.orEmpty().trim()
        val body = findChild(element, "e")?.let { convertChildren(it, reasons, depth + 1) }.orEmpty().trim()
        if (sub.isNotEmpty() || sup.isNotEmpty()) {
            reasons.add("Tích phân/Tổng có cận dễ bị lệch vị trí khi xem trên điện thoại")
        }
        val sb = StringBuilder(cmd)
        if (sub.isNotEmpty()) sb.append("_{$sub}")
        if (sup.isNotEmpty()) sb.append("^{$sup}")
        if (body.isNotEmpty()) sb.append(" $body")
        return sb.toString()
    }

    private fun convertDelimiter(element: Element, reasons: MutableSet<String>, depth: Int): String {
        val dPr = findChild(element, "dPr")
        val begChr = getValAttr(dPr?.let { findChild(it, "begChr") }) ?: "("
        val endChr = getValAttr(dPr?.let { findChild(it, "endChr") }) ?: ")"
        val sepChr = getValAttr(dPr?.let { findChild(it, "sepChr") }) ?: "|"
        val entries = findChildren(element, "e")

        // Detect system of equations: { with eqArr or matrix inside and empty endChr
        if (begChr == "{" && endChr.isEmpty() && entries.size == 1) {
            val innerEqArr = findChild(entries[0], "eqArr")
            val innerMatrix = findChild(entries[0], "m")
            if (innerEqArr != null) {
                reasons.add("Hệ phương trình dấu ngoặc nhọn lớn thường bị mất ngoặc trên Word mobile")
                val rows = findChildren(innerEqArr, "e").map { convertChildren(it, reasons, depth + 1).trim() }
                return "\\begin{cases} ${rows.joinToString(" \\\\ ")} \\end{cases}"
            }
            if (innerMatrix != null) {
                reasons.add("Hệ phương trình dạng ma trận dễ vỡ cột trên màn hình nhỏ")
                val rows = findChildren(innerMatrix, "mr").map { mr ->
                    findChildren(mr, "e").joinToString(" & ") { convertChildren(it, reasons, depth + 1).trim() }
                }
                return "\\begin{cases} ${rows.joinToString(" \\\\ ")} \\end{cases}"
            }
        }

        // Detect matrix wrapped in parentheses/brackets
        if (entries.size == 1) {
            val innerMatrix = findChild(entries[0], "m")
            if (innerMatrix != null) {
                reasons.add("Ma trận dễ bị co giãn sai tỷ lệ hoặc tràn lề trên Word mobile")
                val env = when {
                    begChr == "(" && endChr == ")" -> "pmatrix"
                    begChr == "[" && endChr == "]" -> "bmatrix"
                    begChr == "|" && endChr == "|" -> "vmatrix"
                    else -> "pmatrix"
                }
                val rows = findChildren(innerMatrix, "mr").map { mr ->
                    findChildren(mr, "e").joinToString(" & ") { convertChildren(it, reasons, depth + 1).trim() }
                }
                return "\\begin{$env} ${rows.joinToString(" \\\\ ")} \\end{$env}"
            }
        }

        val inner = entries.joinToString(" $sepChr ") { convertChildren(it, reasons, depth + 1).trim() }
        val leftTok = formatLeftRightToken(begChr)
        val rightTok = formatLeftRightToken(endChr)
        return "\\left$leftTok $inner \\right$rightTok"
    }

    private fun formatLeftRightToken(chr: String): String = when (chr) {
        "" -> "."
        "{" -> "\\{"
        "}" -> "\\}"
        else -> chr
    }

    private fun convertMatrix(element: Element, reasons: MutableSet<String>, depth: Int): String {
        reasons.add("Ma trận nhiều cột cần cuộn ngang độc lập để không vỡ trang")
        val rows = findChildren(element, "mr").map { mr ->
            findChildren(mr, "e").joinToString(" & ") { convertChildren(it, reasons, depth + 1).trim() }
        }
        return "\\begin{pmatrix} ${rows.joinToString(" \\\\ ")} \\end{pmatrix}"
    }

    private fun convertEqArray(element: Element, reasons: MutableSet<String>, depth: Int): String {
        reasons.add("Phương trình nhiều dòng dễ bị dồn thành một dòng trên Word mobile")
        val rows = findChildren(element, "e").map { convertChildren(it, reasons, depth + 1).trim() }
        return "\\begin{aligned} ${rows.joinToString(" \\\\ ")} \\end{aligned}"
    }

    private fun convertAccent(element: Element, reasons: MutableSet<String>, depth: Int): String {
        val accPr = findChild(element, "accPr")
        val chr = getValAttr(accPr?.let { findChild(it, "chr") }) ?: "⃗"
        val base = findChild(element, "e")?.let { convertChildren(it, reasons, depth + 1) }.orEmpty().trim()
        return when (chr) {
            "→", "⃗", "\u20D7" -> if (base.length > 1) "\\overrightarrow{$base}" else "\\vec{$base}"
            "^", "̂", "\u0302" -> if (base.length > 1) "\\widehat{$base}" else "\\hat{$base}"
            "̄", "¯", "\u0304" -> "\\overline{$base}"
            "̃", "~", "\u0303" -> "\\tilde{$base}"
            else -> "\\vec{$base}"
        }
    }

    private fun wrapIfNeeded(base: String): String {
        val trimmed = base.trim()
        return if (trimmed.length <= 1 || trimmed.startsWith("\\")) trimmed else "{$trimmed}"
    }

    private fun extractPlainText(node: Node): String {
        if (node.nodeType == Node.TEXT_NODE) return node.nodeValue ?: ""
        val sb = StringBuilder()
        val children = node.childNodes
        for (i in 0 until children.length) {
            sb.append(extractPlainText(children.item(i)))
        }
        return sb.toString()
    }
}
