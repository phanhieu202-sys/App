package com.example.math

import com.example.model.AccentType
import com.example.model.MathNode

/**
 * Serializes a LaTeX expression (via MathNode AST) back into valid Microsoft Word
 * Office Math Markup Language (<m:oMath> / <m:oMathPara>) XML so edited or newly created
 * formulas open natively and cleanly in desktop Word as well as MathDocx.
 */
object LatexToOmmlConverter {

    fun toOmmlXml(latex: String, isDisplayBlock: Boolean): String {
        val ast = LatexParser.parse(latex)
        val inner = serializeNode(ast)
        return if (isDisplayBlock) {
            "<m:oMathPara><m:oMath>$inner</m:oMath></m:oMathPara>"
        } else {
            "<m:oMath>$inner</m:oMath>"
        }
    }

    private fun serializeNode(node: MathNode): String = when (node) {
        is MathNode.Row -> node.children.joinToString("") { serializeNode(it) }
        is MathNode.Identifier -> mathRun(node.text, italic = node.italic)
        is MathNode.NumberNode -> mathRun(node.text, italic = false)
        is MathNode.Operator -> mathRun(node.symbol, italic = false)
        is MathNode.Text -> mathRun(node.text, italic = false)
        is MathNode.Space -> mathRun(" ", italic = false)
        is MathNode.Fraction -> buildString {
            append("<m:f><m:num>")
            append(serializeNode(node.numerator))
            append("</m:num><m:den>")
            append(serializeNode(node.denominator))
            append("</m:den></m:f>")
        }
        is MathNode.Sqrt -> buildString {
            append("<m:rad>")
            if (node.index == null) {
                append("<m:radPr><m:degHide m:val=\"1\"/></m:radPr><m:deg/>")
            } else {
                append("<m:deg>")
                append(serializeNode(node.index))
                append("</m:deg>")
            }
            append("<m:e>")
            append(serializeNode(node.radicand))
            append("</m:e></m:rad>")
        }
        is MathNode.SubSup -> when {
            node.sub != null && node.sup != null -> buildString {
                append("<m:sSubSup><m:e>")
                append(serializeNode(node.base))
                append("</m:e><m:sub>")
                append(serializeNode(node.sub))
                append("</m:sub><m:sup>")
                append(serializeNode(node.sup))
                append("</m:sup></m:sSubSup>")
            }
            node.sup != null -> buildString {
                append("<m:sSup><m:e>")
                append(serializeNode(node.base))
                append("</m:e><m:sup>")
                append(serializeNode(node.sup))
                append("</m:sup></m:sSup>")
            }
            node.sub != null -> buildString {
                append("<m:sSub><m:e>")
                append(serializeNode(node.base))
                append("</m:e><m:sub>")
                append(serializeNode(node.sub))
                append("</m:sub></m:sSub>")
            }
            else -> serializeNode(node.base)
        }
        is MathNode.BigOp -> {
            if (node.isWordOperator) {
                if (node.lower != null) {
                    "<m:limLow><m:e>${mathRun(node.symbol, italic = false)}</m:e><m:lim>${serializeNode(node.lower)}</m:lim></m:limLow>"
                } else {
                    mathRun(node.symbol, italic = false)
                }
            } else {
                val subHide = if (node.lower == null) "<m:subHide m:val=\"1\"/>" else ""
                val supHide = if (node.upper == null) "<m:supHide m:val=\"1\"/>" else ""
                buildString {
                    append("<m:nary><m:naryPr><m:chr m:val=\"${escapeXml(node.symbol)}\"/>$subHide$supHide</m:naryPr>")
                    append("<m:sub>")
                    if (node.lower != null) append(serializeNode(node.lower))
                    append("</m:sub><m:sup>")
                    if (node.upper != null) append(serializeNode(node.upper))
                    append("</m:sup><m:e/></m:nary>")
                }
            }
        }
        is MathNode.Delimited -> buildString {
            append("<m:d><m:dPr>")
            append("<m:begChr m:val=\"${escapeXml(node.left)}\"/>")
            append("<m:endChr m:val=\"${escapeXml(node.right)}\"/>")
            append("</m:dPr><m:e>")
            append(serializeNode(node.content))
            append("</m:e></m:d>")
        }
        is MathNode.Accent -> {
            val accChr = when (node.type) {
                AccentType.VEC, AccentType.OVERARROW -> "⃗"
                AccentType.OVERLINE -> "̄"
                AccentType.HAT, AccentType.WIDEHAT -> "̂"
                AccentType.TILDE -> "̃"
            }
            "<m:acc><m:accPr><m:chr m:val=\"$accChr\"/></m:accPr><m:e>${serializeNode(node.base)}</m:e></m:acc>"
        }
        is MathNode.Matrix -> {
            if (node.isCases) {
                val eqRows = node.rows.joinToString("") { row ->
                    val rowContent = row.joinToString("") { serializeNode(it) }
                    "<m:e>$rowContent</m:e>"
                }
                "<m:d><m:dPr><m:begChr m:val=\"{\"/><m:endChr m:val=\"\"/></m:dPr><m:e><m:eqArr>$eqRows</m:eqArr></m:e></m:d>"
            } else if (node.isAligned) {
                val eqRows = node.rows.joinToString("") { row ->
                    val rowContent = row.joinToString("") { serializeNode(it) }
                    "<m:e>$rowContent</m:e>"
                }
                "<m:eqArr>$eqRows</m:eqArr>"
            } else {
                val matrixRows = node.rows.joinToString("") { row ->
                    val cells = row.joinToString("") { cell -> "<m:e>${serializeNode(cell)}</m:e>" }
                    "<m:mr>$cells</m:mr>"
                }
                val matrixXml = "<m:m>$matrixRows</m:m>"
                if (node.leftDelim.isNotEmpty() || node.rightDelim.isNotEmpty()) {
                    "<m:d><m:dPr><m:begChr m:val=\"${escapeXml(node.leftDelim)}\"/><m:endChr m:val=\"${escapeXml(node.rightDelim)}\"/></m:dPr><m:e>$matrixXml</m:e></m:d>"
                } else {
                    matrixXml
                }
            }
        }
    }

    private fun mathRun(text: String, italic: Boolean): String {
        val styleProp = if (!italic) "<m:rPr><m:nor/></m:rPr>" else ""
        return "<m:r>$styleProp<m:t xml:space=\"preserve\">${escapeXml(text)}</m:t></m:r>"
    }

    private fun escapeXml(input: String): String = input
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
