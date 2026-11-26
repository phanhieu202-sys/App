package com.example.docx

import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.math.LatexParser
import com.example.model.AccentType
import com.example.model.DocBlock
import com.example.model.ImageRun
import com.example.model.MathNode
import com.example.model.MathRun
import com.example.model.ParagraphBlock
import com.example.model.ParsedDocxDocument
import com.example.model.TableBlock
import com.example.model.TextAlignment
import com.example.model.TextBoxBlock
import com.example.model.TextRun
import java.io.OutputStream
import kotlin.math.max

/**
 * Exports a ParsedDocxDocument to crisp, print-ready A4 PDF pages (595x842 pt) with
 * native vector Canvas mathematical typesetting (fractions, radicals, tall brackets/braces,
 * integrals, limits, systems of equations, matrices, and tables).
 */
object PdfExporter {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_X = 48f
    private const val MARGIN_TOP = 54f
    private const val MARGIN_BOTTOM = 54f
    private const val CONTENT_WIDTH = PAGE_WIDTH - MARGIN_X * 2f

    private data class MeasuredBox(val width: Float, val height: Float, val baseline: Float)

    fun export(document: ParsedDocxDocument, outputStream: OutputStream) {
        val pdf = PdfDocument()
        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        var canvas = page.canvas
        var y = MARGIN_TOP

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(17, 24, 39)
            typeface = Typeface.SERIF
            textSize = 12.5f
        }
        val boldPaint = Paint(textPaint).apply {
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val italicPaint = Paint(textPaint).apply {
            typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
        }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(17, 24, 39)
            strokeWidth = 0.9f
            style = Paint.Style.STROKE
        }
        val subtleBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(148, 163, 184)
            strokeWidth = 0.8f
            style = Paint.Style.STROKE
        }
        val headerBgPaint = Paint().apply {
            color = Color.rgb(241, 245, 249)
            style = Paint.Style.FILL
        }
        val boxBgPaint = Paint().apply {
            color = Color.rgb(248, 250, 252)
            style = Paint.Style.FILL
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(100, 116, 139)
            typeface = Typeface.SANS_SERIF
            textSize = 9f
        }

        fun drawFooter(c: Canvas, num: Int) {
            c.drawText("MathDocx • ${document.fileName}", MARGIN_X, PAGE_HEIGHT - 24f, footerPaint)
            val pageLabel = "Trang $num"
            c.drawText(pageLabel, PAGE_WIDTH - MARGIN_X - footerPaint.measureText(pageLabel), PAGE_HEIGHT - 24f, footerPaint)
        }

        fun ensureSpace(neededHeight: Float) {
            if (y + neededHeight > PAGE_HEIGHT - MARGIN_BOTTOM) {
                drawFooter(canvas, pageNum)
                pdf.finishPage(page)
                pageNum++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                canvas = page.canvas
                y = MARGIN_TOP
            }
        }

        fun renderParagraph(p: ParagraphBlock, leftX: Float, maxWidth: Float, inContainer: Boolean = false) {
            val baseSize = when (p.headingLevel) {
                1 -> 17f
                2 -> 14.5f
                3 -> 13f
                else -> 12f
            }

            // Separate display math blocks vs inline flow
            var currentInline = mutableListOf<com.example.model.InlineElement>()
            val prefixText = p.listPrefix?.let { "$it " }.orEmpty()
            var prefixConsumed = prefixText.isEmpty()

            fun flushInline() {
                if (currentInline.isEmpty() && prefixConsumed) return
                var cursorX = leftX
                var lineMaxHeight = baseSize * 1.45f

                // Measure total width if centered
                val tokens = mutableListOf<Any>()
                if (!prefixConsumed) {
                    tokens.add(TextRun(text = prefixText, isBold = true))
                    prefixConsumed = true
                }
                for (el in currentInline) {
                    if (el is TextRun) {
                        val words = el.text.split(Regex("(?<=\\s)"))
                        for (w in words) {
                            if (w.isNotEmpty()) tokens.add(el.copy(text = w))
                        }
                    } else {
                        tokens.add(el)
                    }
                }

                // Group tokens into wrapped visual lines
                data class LineItem(val item: Any, val width: Float, val height: Float, val baseline: Float)
                val lines = mutableListOf<MutableList<LineItem>>()
                var curLine = mutableListOf<LineItem>()
                var curWidth = 0f

                for (tok in tokens) {
                    when (tok) {
                        is TextRun -> {
                            val pt = when {
                                p.headingLevel > 0 || tok.isBold -> Paint(boldPaint).apply { textSize = baseSize }
                                tok.isItalic -> Paint(italicPaint).apply { textSize = baseSize }
                                else -> Paint(textPaint).apply { textSize = baseSize }
                            }
                            val w = pt.measureText(tok.text)
                            val h = baseSize * 1.45f
                            if (curWidth + w > maxWidth && curLine.isNotEmpty()) {
                                lines.add(curLine)
                                curLine = mutableListOf()
                                curWidth = 0f
                            }
                            curLine.add(LineItem(tok, w, h, baseSize * 1.05f))
                            curWidth += w
                        }
                        is MathRun -> {
                            val ast = LatexParser.parse(tok.latex)
                            val box = measureMath(ast, baseSize, textPaint, italicPaint)
                            val paddedW = box.width + 6f
                            if (curWidth + paddedW > maxWidth && curLine.isNotEmpty()) {
                                lines.add(curLine)
                                curLine = mutableListOf()
                                curWidth = 0f
                            }
                            curLine.add(LineItem(ast, paddedW, box.height, box.baseline))
                            curWidth += paddedW
                        }
                        is ImageRun -> {
                            val bmpBytes = document.mediaFiles[tok.mediaPath]
                            if (bmpBytes != null) {
                                val bmp = BitmapFactory.decodeByteArray(bmpBytes, 0, bmpBytes.size)
                                if (bmp != null) {
                                    if (curLine.isNotEmpty()) {
                                        lines.add(curLine)
                                        curLine = mutableListOf()
                                        curWidth = 0f
                                    }
                                    val targetW = minOf(maxWidth, 240f)
                                    val targetH = targetW * (bmp.height.toFloat() / max(bmp.width, 1))
                                    if (!inContainer) ensureSpace(targetH + 8f)
                                    canvas.drawBitmap(bmp, null, RectF(leftX, y, leftX + targetW, y + targetH), null)
                                    y += targetH + 8f
                                }
                            }
                        }
                    }
                }
                if (curLine.isNotEmpty()) lines.add(curLine)

                for (line in lines) {
                    val maxBaseline = line.maxOfOrNull { it.baseline } ?: baseSize
                    val maxBelow = line.maxOfOrNull { it.height - it.baseline } ?: (baseSize * 0.4f)
                    lineMaxHeight = max(baseSize * 1.45f, maxBaseline + maxBelow + 3f)
                    if (!inContainer) ensureSpace(lineMaxHeight)

                    val totalLineW = line.sumOf { it.width.toDouble() }.toFloat()
                    cursorX = when (p.alignment) {
                        TextAlignment.CENTER -> leftX + max(0f, (maxWidth - totalLineW) / 2f)
                        TextAlignment.RIGHT -> leftX + max(0f, maxWidth - totalLineW)
                        else -> leftX
                    }

                    val baselineY = y + maxBaseline
                    for (item in line) {
                        when (val obj = item.item) {
                            is TextRun -> {
                                val pt = when {
                                    p.headingLevel > 0 || obj.isBold -> Paint(boldPaint).apply { textSize = baseSize }
                                    obj.isItalic -> Paint(italicPaint).apply { textSize = baseSize }
                                    else -> Paint(textPaint).apply { textSize = baseSize }
                                }
                                canvas.drawText(obj.text, cursorX, baselineY, pt)
                            }
                            is MathNode -> {
                                drawMath(canvas, obj, cursorX + 3f, baselineY, baseSize, textPaint, italicPaint, linePaint)
                            }
                        }
                        cursorX += item.width
                    }
                    y += lineMaxHeight
                }
                currentInline = mutableListOf()
            }

            for (el in p.elements) {
                if (el is MathRun && el.isDisplayBlock) {
                    flushInline()
                    val ast = LatexParser.parse(el.latex)
                    val displaySize = baseSize + 1.5f
                    val box = measureMath(ast, displaySize, textPaint, italicPaint)
                    val scale = if (box.width > maxWidth) maxWidth / box.width else 1f
                    val drawnH = box.height * scale + 12f
                    if (!inContainer) ensureSpace(drawnH)
                    val startX = leftX + max(0f, (maxWidth - box.width * scale) / 2f)
                    canvas.save()
                    canvas.translate(startX, y + 6f + box.baseline * scale)
                    canvas.scale(scale, scale)
                    drawMath(canvas, ast, 0f, 0f, displaySize, textPaint, italicPaint, linePaint)
                    canvas.restore()
                    y += drawnH
                } else {
                    currentInline.add(el)
                }
            }
            flushInline()
            y += if (p.headingLevel == 1) 10f else 6f
        }

        fun renderBlock(block: DocBlock) {
            when (block) {
                is ParagraphBlock -> renderParagraph(block, MARGIN_X, CONTENT_WIDTH)
                is TableBlock -> {
                    val colCount = block.rows.maxOfOrNull { it.cells.size } ?: return
                    val colW = CONTENT_WIDTH / colCount
                    for (row in block.rows) {
                        val estRowHeight = 32f
                        ensureSpace(estRowHeight + 12f)
                        val rowStartY = y
                        var maxCellBottom = rowStartY + 26f
                        row.cells.forEachIndexed { idx, cell ->
                            val cellX = MARGIN_X + idx * colW
                            if (cell.isHeader) {
                                canvas.drawRect(cellX, rowStartY, cellX + colW, rowStartY + 26f, headerBgPaint)
                            }
                            val savedY = y
                            y = rowStartY + 5f
                            for (cp in cell.paragraphs) {
                                renderParagraph(cp, cellX + 6f, colW - 12f, inContainer = true)
                            }
                            maxCellBottom = max(maxCellBottom, y + 4f)
                            y = savedY
                        }
                        // Draw cell borders
                        for (c in 0 until colCount) {
                            val cellX = MARGIN_X + c * colW
                            canvas.drawRect(cellX, rowStartY, cellX + colW, maxCellBottom, subtleBorderPaint)
                        }
                        y = maxCellBottom
                    }
                    y += 10f
                }
                is TextBoxBlock -> {
                    ensureSpace(48f)
                    val startY = y
                    y += 10f
                    for (p in block.paragraphs) {
                        renderParagraph(p, MARGIN_X + 14f, CONTENT_WIDTH - 28f, inContainer = true)
                    }
                    val endY = y + 4f
                    canvas.drawRoundRect(
                        RectF(MARGIN_X, startY, MARGIN_X + CONTENT_WIDTH, endY),
                        6f, 6f, subtleBorderPaint
                    )
                    y = endY + 8f
                }
            }
        }

        for (block in document.blocks) {
            renderBlock(block)
        }

        drawFooter(canvas, pageNum)
        pdf.finishPage(page)
        pdf.writeTo(outputStream)
        pdf.close()
    }

    private fun measureMath(node: MathNode, size: Float, normal: Paint, italic: Paint): MeasuredBox {
        val pNorm = Paint(normal).apply { textSize = size }
        val pItal = Paint(italic).apply { textSize = size }
        return when (node) {
            is MathNode.Row -> {
                if (node.children.isEmpty()) return MeasuredBox(0f, size, size * 0.8f)
                var w = 0f
                var maxAbove = size * 0.75f
                var maxBelow = size * 0.25f
                for (c in node.children) {
                    val m = measureMath(c, size, normal, italic)
                    w += m.width
                    maxAbove = max(maxAbove, m.baseline)
                    maxBelow = max(maxBelow, m.height - m.baseline)
                }
                MeasuredBox(w, maxAbove + maxBelow, maxAbove)
            }
            is MathNode.Identifier -> {
                val pt = if (node.italic) pItal else pNorm
                MeasuredBox(pt.measureText(node.text), size * 1.15f, size * 0.85f)
            }
            is MathNode.NumberNode -> MeasuredBox(pNorm.measureText(node.text), size * 1.15f, size * 0.85f)
            is MathNode.Operator -> {
                val pad = if (node.symbol in setOf("=", "+", "−", "≤", "≥", "≠", "→", "⇒", "⇔", "∈", "∉")) size * 0.35f else size * 0.08f
                MeasuredBox(pNorm.measureText(node.symbol) + pad * 2, size * 1.15f, size * 0.85f)
            }
            is MathNode.Text -> MeasuredBox(pNorm.measureText(node.text) + 2f, size * 1.15f, size * 0.85f)
            is MathNode.Space -> MeasuredBox(size * node.emWidth, size, size * 0.85f)
            is MathNode.Fraction -> {
                val subSize = size * 0.82f
                val num = measureMath(node.numerator, subSize, normal, italic)
                val den = measureMath(node.denominator, subSize, normal, italic)
                val w = max(num.width, den.width) + 8f
                val gap = size * 0.22f
                val above = num.height + gap + size * 0.32f
                val below = den.height + gap - size * 0.32f
                MeasuredBox(w, above + max(below, den.height), above)
            }
            is MathNode.Sqrt -> {
                val inner = measureMath(node.radicand, size, normal, italic)
                val idxW = node.index?.let { measureMath(it, size * 0.6f, normal, italic).width } ?: 0f
                val radW = size * 0.72f + idxW
                MeasuredBox(radW + inner.width + 4f, inner.height + 5f, inner.baseline + 4f)
            }
            is MathNode.SubSup -> {
                val base = measureMath(node.base, size, normal, italic)
                val scriptSize = size * 0.68f
                val sub = node.sub?.let { measureMath(it, scriptSize, normal, italic) }
                val sup = node.sup?.let { measureMath(it, scriptSize, normal, italic) }
                val scriptW = max(sub?.width ?: 0f, sup?.width ?: 0f)
                val above = max(base.baseline, (sup?.height ?: 0f) + size * 0.35f)
                val below = max(base.height - base.baseline, (sub?.height ?: 0f) * 0.85f + size * 0.15f)
                MeasuredBox(base.width + scriptW + 1.5f, above + below, above)
            }
            is MathNode.BigOp -> {
                val opSize = if (node.isWordOperator) size else size * 1.65f
                val pOp = Paint(normal).apply { textSize = opSize }
                val opW = pOp.measureText(node.symbol)
                val limSize = size * 0.65f
                val low = node.lower?.let { measureMath(it, limSize, normal, italic) }
                val upp = node.upper?.let { measureMath(it, limSize, normal, italic) }
                val w = maxOf(opW, low?.width ?: 0f, upp?.width ?: 0f) + 4f
                val above = (opSize * 0.65f) + (upp?.height ?: 0f)
                val below = (opSize * 0.38f) + (low?.height ?: 0f)
                MeasuredBox(w, above + below, above)
            }
            is MathNode.Delimited -> {
                val inner = measureMath(node.content, size, normal, italic)
                val dW = (if (node.left.isNotEmpty()) size * 0.45f else 0f) +
                    (if (node.right.isNotEmpty()) size * 0.45f else 0f)
                MeasuredBox(inner.width + dW + 4f, inner.height + 4f, inner.baseline + 2f)
            }
            is MathNode.Accent -> {
                val inner = measureMath(node.base, size, normal, italic)
                MeasuredBox(inner.width + 2f, inner.height + size * 0.35f, inner.baseline + size * 0.35f)
            }
            is MathNode.Matrix -> {
                val colCount = node.rows.maxOfOrNull { it.size } ?: 0
                val colWidths = FloatArray(colCount)
                val rowHeights = FloatArray(node.rows.size)
                node.rows.forEachIndexed { r, row ->
                    var rH = size * 1.2f
                    row.forEachIndexed { c, cell ->
                        val m = measureMath(cell, size * 0.92f, normal, italic)
                        colWidths[c] = max(colWidths[c], m.width)
                        rH = max(rH, m.height + 4f)
                    }
                    rowHeights[r] = rH
                }
                val totalW = colWidths.sum() + max(0, colCount - 1) * 12f +
                    (if (node.leftDelim.isNotEmpty()) 12f else 0f) +
                    (if (node.rightDelim.isNotEmpty()) 12f else 0f)
                val totalH = rowHeights.sum() + max(0, node.rows.size - 1) * 4f
                MeasuredBox(totalW, totalH, totalH / 2f + size * 0.3f)
            }
        }
    }

    private fun drawMath(
        canvas: Canvas,
        node: MathNode,
        x: Float,
        baselineY: Float,
        size: Float,
        normal: Paint,
        italic: Paint,
        linePaint: Paint,
    ) {
        val pNorm = Paint(normal).apply { textSize = size }
        val pItal = Paint(italic).apply { textSize = size }
        when (node) {
            is MathNode.Row -> {
                var cx = x
                for (child in node.children) {
                    val m = measureMath(child, size, normal, italic)
                    drawMath(canvas, child, cx, baselineY, size, normal, italic, linePaint)
                    cx += m.width
                }
            }
            is MathNode.Identifier -> canvas.drawText(node.text, x, baselineY, if (node.italic) pItal else pNorm)
            is MathNode.NumberNode -> canvas.drawText(node.text, x, baselineY, pNorm)
            is MathNode.Operator -> {
                val pad = if (node.symbol in setOf("=", "+", "−", "≤", "≥", "≠", "→", "⇒", "⇔", "∈", "∉")) size * 0.35f else size * 0.08f
                canvas.drawText(node.symbol, x + pad, baselineY, pNorm)
            }
            is MathNode.Text -> canvas.drawText(node.text, x + 1f, baselineY, pNorm)
            is MathNode.Space -> Unit
            is MathNode.Fraction -> {
                val subSize = size * 0.82f
                val numM = measureMath(node.numerator, subSize, normal, italic)
                val denM = measureMath(node.denominator, subSize, normal, italic)
                val totalW = max(numM.width, denM.width) + 8f
                val barY = baselineY - size * 0.32f
                canvas.drawLine(x + 2f, barY, x + totalW - 2f, barY, linePaint)
                val numX = x + (totalW - numM.width) / 2f
                val numBaseY = barY - 3f - (numM.height - numM.baseline)
                drawMath(canvas, node.numerator, numX, numBaseY, subSize, normal, italic, linePaint)
                val denX = x + (totalW - denM.width) / 2f
                val denBaseY = barY + 3f + denM.baseline
                drawMath(canvas, node.denominator, denX, denBaseY, subSize, normal, italic, linePaint)
            }
            is MathNode.Sqrt -> {
                val innerM = measureMath(node.radicand, size, normal, italic)
                val idxW = node.index?.let { measureMath(it, size * 0.6f, normal, italic).width } ?: 0f
                val radStartX = x + idxW
                val radW = size * 0.72f
                val topY = baselineY - innerM.baseline - 2f
                val botY = baselineY + (innerM.height - innerM.baseline)
                if (node.index != null) {
                    drawMath(canvas, node.index, x, topY + size * 0.55f, size * 0.6f, normal, italic, linePaint)
                }
                val path = Path().apply {
                    moveTo(radStartX + 1f, topY + (botY - topY) * 0.55f)
                    lineTo(radStartX + radW * 0.42f, botY - 1f)
                    lineTo(radStartX + radW, topY)
                    lineTo(radStartX + radW + innerM.width + 3f, topY)
                }
                canvas.drawPath(path, linePaint)
                drawMath(canvas, node.radicand, radStartX + radW + 1f, baselineY, size, normal, italic, linePaint)
            }
            is MathNode.SubSup -> {
                val baseM = measureMath(node.base, size, normal, italic)
                drawMath(canvas, node.base, x, baselineY, size, normal, italic, linePaint)
                val scriptSize = size * 0.68f
                val sx = x + baseM.width + 1f
                node.sup?.let {
                    drawMath(canvas, it, sx, baselineY - size * 0.42f, scriptSize, normal, italic, linePaint)
                }
                node.sub?.let {
                    drawMath(canvas, it, sx, baselineY + size * 0.28f, scriptSize, normal, italic, linePaint)
                }
            }
            is MathNode.BigOp -> {
                val opSize = if (node.isWordOperator) size else size * 1.65f
                val pOp = Paint(normal).apply { textSize = opSize }
                val opW = pOp.measureText(node.symbol)
                val limSize = size * 0.65f
                val lowM = node.lower?.let { measureMath(it, limSize, normal, italic) }
                val uppM = node.upper?.let { measureMath(it, limSize, normal, italic) }
                val totalW = maxOf(opW, lowM?.width ?: 0f, uppM?.width ?: 0f) + 4f
                val opX = x + (totalW - opW) / 2f
                val opBaseY = if (node.isWordOperator) baselineY else baselineY + size * 0.16f
                canvas.drawText(node.symbol, opX, opBaseY, pOp)
                if (node.upper != null && uppM != null) {
                    val ux = x + (totalW - uppM.width) / 2f
                    drawMath(canvas, node.upper, ux, opBaseY - opSize * 0.78f, limSize, normal, italic, linePaint)
                }
                if (node.lower != null && lowM != null) {
                    val lx = x + (totalW - lowM.width) / 2f
                    drawMath(canvas, node.lower, lx, opBaseY + lowM.baseline + 2f, limSize, normal, italic, linePaint)
                }
            }
            is MathNode.Delimited -> {
                val innerM = measureMath(node.content, size, normal, italic)
                val topY = baselineY - innerM.baseline
                val botY = baselineY + (innerM.height - innerM.baseline)
                var cx = x
                if (node.left.isNotEmpty()) {
                    drawTallDelimiter(canvas, node.left, cx, topY, botY, size * 0.45f, linePaint)
                    cx += size * 0.45f + 2f
                }
                drawMath(canvas, node.content, cx, baselineY, size, normal, italic, linePaint)
                cx += innerM.width + 2f
                if (node.right.isNotEmpty()) {
                    drawTallDelimiter(canvas, node.right, cx, topY, botY, size * 0.45f, linePaint)
                }
            }
            is MathNode.Accent -> {
                val innerM = measureMath(node.base, size, normal, italic)
                drawMath(canvas, node.base, x + 1f, baselineY, size, normal, italic, linePaint)
                val topY = baselineY - innerM.baseline - 2.5f
                when (node.type) {
                    AccentType.VEC, AccentType.OVERARROW -> {
                        canvas.drawLine(x + 1f, topY, x + innerM.width, topY, linePaint)
                        canvas.drawLine(x + innerM.width - 3f, topY - 2.2f, x + innerM.width, topY, linePaint)
                        canvas.drawLine(x + innerM.width - 3f, topY + 2.2f, x + innerM.width, topY, linePaint)
                    }
                    AccentType.OVERLINE -> {
                        canvas.drawLine(x + 1f, topY, x + innerM.width, topY, linePaint)
                    }
                    AccentType.HAT, AccentType.WIDEHAT -> {
                        val mid = x + innerM.width / 2f
                        canvas.drawLine(x + 1f, topY + 2f, mid, topY - 2f, linePaint)
                        canvas.drawLine(mid, topY - 2f, x + innerM.width, topY + 2f, linePaint)
                    }
                    AccentType.TILDE -> {
                        canvas.drawLine(x + 1f, topY, x + innerM.width, topY, linePaint)
                    }
                }
            }
            is MathNode.Matrix -> {
                val m = measureMath(node, size, normal, italic)
                val topY = baselineY - m.baseline
                val botY = topY + m.height
                var cx = x
                if (node.leftDelim.isNotEmpty()) {
                    drawTallDelimiter(canvas, node.leftDelim, cx, topY, botY, 10f, linePaint)
                    cx += 12f
                }
                val colCount = node.rows.maxOfOrNull { it.size } ?: 0
                val colWidths = FloatArray(colCount)
                val rowHeights = FloatArray(node.rows.size)
                node.rows.forEachIndexed { r, row ->
                    var rH = size * 1.2f
                    row.forEachIndexed { c, cell ->
                        val cm = measureMath(cell, size * 0.92f, normal, italic)
                        colWidths[c] = max(colWidths[c], cm.width)
                        rH = max(rH, cm.height + 4f)
                    }
                    rowHeights[r] = rH
                }
                var ry = topY
                node.rows.forEachIndexed { r, row ->
                    var cellX = cx
                    row.forEachIndexed { c, cell ->
                        val cm = measureMath(cell, size * 0.92f, normal, italic)
                        drawMath(canvas, cell, cellX, ry + cm.baseline + 2f, size * 0.92f, normal, italic, linePaint)
                        cellX += colWidths[c] + 12f
                    }
                    ry += rowHeights[r] + 4f
                }
                if (node.rightDelim.isNotEmpty()) {
                    val rightX = x + m.width - 10f
                    drawTallDelimiter(canvas, node.rightDelim, rightX, topY, botY, 10f, linePaint)
                }
            }
        }
    }

    private fun drawTallDelimiter(
        canvas: Canvas,
        delim: String,
        x: Float,
        topY: Float,
        botY: Float,
        w: Float,
        paint: Paint,
    ) {
        val midY = (topY + botY) / 2f
        val path = Path()
        when (delim) {
            "(" -> {
                path.moveTo(x + w * 0.85f, topY)
                path.quadTo(x, midY, x + w * 0.85f, botY)
            }
            ")" -> {
                path.moveTo(x + w * 0.15f, topY)
                path.quadTo(x + w, midY, x + w * 0.15f, botY)
            }
            "[" -> {
                path.moveTo(x + w * 0.85f, topY)
                path.lineTo(x + w * 0.25f, topY)
                path.lineTo(x + w * 0.25f, botY)
                path.lineTo(x + w * 0.85f, botY)
            }
            "]" -> {
                path.moveTo(x + w * 0.15f, topY)
                path.lineTo(x + w * 0.75f, topY)
                path.lineTo(x + w * 0.75f, botY)
                path.lineTo(x + w * 0.15f, botY)
            }
            "{" -> {
                path.moveTo(x + w * 0.9f, topY)
                path.quadTo(x + w * 0.45f, topY, x + w * 0.45f, topY + (botY - topY) * 0.25f)
                path.lineTo(x + w * 0.45f, midY - 3f)
                path.lineTo(x + w * 0.1f, midY)
                path.lineTo(x + w * 0.45f, midY + 3f)
                path.lineTo(x + w * 0.45f, botY - (botY - topY) * 0.25f)
                path.quadTo(x + w * 0.45f, botY, x + w * 0.9f, botY)
            }
            "}" -> {
                path.moveTo(x + w * 0.1f, topY)
                path.quadTo(x + w * 0.55f, topY, x + w * 0.55f, topY + (botY - topY) * 0.25f)
                path.lineTo(x + w * 0.55f, midY - 3f)
                path.lineTo(x + w * 0.9f, midY)
                path.lineTo(x + w * 0.55f, midY + 3f)
                path.lineTo(x + w * 0.55f, botY - (botY - topY) * 0.25f)
                path.quadTo(x + w * 0.55f, botY, x + w * 0.1f, botY)
            }
            "|" -> {
                path.moveTo(x + w * 0.5f, topY)
                path.lineTo(x + w * 0.5f, botY)
            }
            "‖" -> {
                path.moveTo(x + w * 0.32f, topY)
                path.lineTo(x + w * 0.32f, botY)
                path.moveTo(x + w * 0.68f, topY)
                path.lineTo(x + w * 0.68f, botY)
            }
        }
        canvas.drawPath(path, paint)
    }
}
