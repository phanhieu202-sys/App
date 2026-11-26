package com.example.docx

import com.example.math.OmmlToLatexConverter
import com.example.model.DocBlock
import com.example.model.ImageRun
import com.example.model.InlineElement
import com.example.model.MathRun
import com.example.model.MathSourceFormat
import com.example.model.ParagraphBlock
import com.example.model.ParsedDocxDocument
import com.example.model.TableBlock
import com.example.model.TableCellData
import com.example.model.TableRowData
import com.example.model.TextAlignment
import com.example.model.TextBoxBlock
import com.example.model.TextRun
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Full-featured .docx (OOXML) parser that unpacks the ZIP archive in memory, parses
 * word/document.xml, word/styles.xml, word/numbering.xml, relationships, and media,
 * converts OMML (m:oMath / m:oMathPara) to LaTeX, extracts embedded LaTeX ($...$, $$...$$,
 * \(...\), \[...\]), and handles tables (w:tbl) and text boxes (w:txbxContent).
 */
object DocxParser {

    private const val MAX_ENTRY_BYTES = 16 * 1024 * 1024

    // Matches $$...$$, \[...\], $...$, \(...\)
    private val latexInlinePattern = Regex(
        """(\$\$(.+?)\$\$|\\\[(.+?)\\\]|\$([^$\n]+?)\$|\\\((.+?)\\\))""",
        setOf(RegexOption.DOT_MATCHES_ALL)
    )

    fun parse(inputStream: InputStream, fileName: String): ParsedDocxDocument {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(inputStream).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val name = entry.name
                if (!entry.isDirectory && !name.contains("..")) {
                    entries[name] = readBoundedBytes(zis)
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val documentXmlBytes = entries["word/document.xml"]
            ?: throw IllegalArgumentException("Tệp .docx không hợp lệ (thiếu word/document.xml).")

        val rawXml = documentXmlBytes.toString(Charsets.UTF_8)
        val relsMap = entries["word/_rels/document.xml.rels"]?.let { parseRelationships(it) } ?: emptyMap()
        val styleHeadings = entries["word/styles.xml"]?.let { parseStyleHeadings(it) } ?: emptyMap()
        val numberingFormats = entries["word/numbering.xml"]?.let { parseNumberingFormats(it) } ?: emptyMap()

        val mediaFiles = entries.filterKeys { it.startsWith("word/media/") }
        val warnings = mutableListOf<String>()

        val xmlDoc = parseXml(documentXmlBytes)
        val body = findFirstDescendant(xmlDoc.documentElement, "body")
            ?: throw IllegalArgumentException("Không tìm thấy phần nội dung (w:body) trong file .docx.")

        val listCounters = mutableMapOf<String, Int>()
        val blocks = mutableListOf<DocBlock>()

        for (child in childElements(body)) {
            when (localName(child)) {
                "p" -> {
                    val extracted = parseParagraphAndTextBoxes(
                        pElement = child,
                        relsMap = relsMap,
                        styleHeadings = styleHeadings,
                        numberingFormats = numberingFormats,
                        listCounters = listCounters,
                    )
                    blocks.addAll(extracted)
                }
                "tbl" -> {
                    blocks.add(
                        parseTable(
                            tblElement = child,
                            relsMap = relsMap,
                            styleHeadings = styleHeadings,
                            numberingFormats = numberingFormats,
                            listCounters = listCounters,
                        )
                    )
                }
                "sdt" -> {
                    // Structured document tags (often used for cover titles/equation blocks)
                    val sdtContent = findFirstDescendant(child, "sdtContent")
                    if (sdtContent != null) {
                        for (inner in childElements(sdtContent)) {
                            if (localName(inner) == "p") {
                                blocks.addAll(
                                    parseParagraphAndTextBoxes(
                                        inner, relsMap, styleHeadings, numberingFormats, listCounters
                                    )
                                )
                            } else if (localName(inner) == "tbl") {
                                blocks.add(
                                    parseTable(
                                        inner, relsMap, styleHeadings, numberingFormats, listCounters
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        val cleanTitle = deriveDocumentTitle(blocks, fileName)
        return ParsedDocxDocument(
            title = cleanTitle,
            fileName = fileName,
            blocks = blocks.ifEmpty {
                listOf(
                    ParagraphBlock(
                        elements = listOf(TextRun(text = "Tài liệu trống. Nhấn nút Thêm công thức hoặc Sửa đoạn văn để bắt đầu."))
                    )
                )
            },
            mediaFiles = mediaFiles,
            rawDocumentXml = rawXml,
            warnings = warnings,
        )
    }

    private fun parseParagraphAndTextBoxes(
        pElement: Element,
        relsMap: Map<String, String>,
        styleHeadings: Map<String, Int>,
        numberingFormats: Map<String, String>,
        listCounters: MutableMap<String, Int>,
    ): List<DocBlock> {
        val resultBlocks = mutableListOf<DocBlock>()
        val textBoxBlocks = mutableListOf<TextBoxBlock>()

        val pPr = findChild(pElement, "pPr")
        val alignment = parseAlignment(pPr)
        val headingLevel = parseHeadingLevel(pPr, styleHeadings)
        val listPrefix = parseListPrefix(pPr, numberingFormats, listCounters)

        val rawElements = mutableListOf<InlineElement>()
        val children = childElements(pElement)
        for (child in children) {
            when (localName(child)) {
                "r" -> {
                    // Check for text boxes inside run (w:pict / mc:AlternateContent / w:drawing -> w:txbxContent)
                    val txbx = findFirstDescendant(child, "txbxContent")
                    if (txbx != null) {
                        val tbParagraphs = childElements(txbx)
                            .filter { localName(it) == "p" }
                            .flatMap {
                                parseParagraphAndTextBoxes(
                                    it, relsMap, styleHeadings, numberingFormats, mutableMapOf()
                                )
                            }
                            .filterIsInstance<ParagraphBlock>()
                        if (tbParagraphs.isNotEmpty()) {
                            textBoxBlocks.add(TextBoxBlock(paragraphs = tbParagraphs))
                        }
                        continue
                    }

                    // Check for embedded image (a:blip r:embed)
                    val blip = findFirstDescendant(child, "blip")
                    if (blip != null) {
                        val rId = getAttrByLocalName(blip, "embed")
                        val target = rId?.let { relsMap[it] }
                        if (target != null) {
                            val normalizedPath = if (target.startsWith("word/")) target else "word/${target.removePrefix("/")}"
                            rawElements.add(ImageRun(mediaPath = normalizedPath))
                        }
                        continue
                    }

                    val rPr = findChild(child, "rPr")
                    val isBold = rPr != null && hasEnabledToggle(rPr, "b")
                    val isItalic = rPr != null && hasEnabledToggle(rPr, "i")
                    val isUnderline = rPr != null && findChild(rPr, "u")?.let {
                        getAttrByLocalName(it, "val") != "none"
                    } == true

                    val textBuilder = StringBuilder()
                    for (rChild in childElements(child)) {
                        when (localName(rChild)) {
                            "t" -> textBuilder.append(rChild.textContent ?: "")
                            "tab" -> textBuilder.append("    ")
                            "br" -> textBuilder.append("\n")
                        }
                    }
                    val text = textBuilder.toString()
                    if (text.isNotEmpty()) {
                        rawElements.add(
                            TextRun(
                                text = text,
                                isBold = isBold,
                                isItalic = isItalic,
                                isUnderline = isUnderline,
                            )
                        )
                    }
                }
                "oMath" -> {
                    val conv = OmmlToLatexConverter.convert(child)
                    rawElements.add(
                        MathRun(
                            latex = conv.latex,
                            isDisplayBlock = false,
                            sourceFormat = MathSourceFormat.OMML_INLINE,
                            originalRawSnippet = conv.rawTextFallback,
                            hasComplexityWarning = conv.hasComplexityWarning,
                            warningReason = conv.warningReason,
                        )
                    )
                }
                "oMathPara" -> {
                    val oMath = findChild(child, "oMath") ?: child
                    val conv = OmmlToLatexConverter.convert(oMath)
                    rawElements.add(
                        MathRun(
                            latex = conv.latex,
                            isDisplayBlock = true,
                            sourceFormat = MathSourceFormat.OMML_BLOCK,
                            originalRawSnippet = conv.rawTextFallback,
                            hasComplexityWarning = conv.hasComplexityWarning,
                            warningReason = conv.warningReason,
                        )
                    )
                }
                "hyperlink" -> {
                    val text = child.textContent?.trim().orEmpty()
                    if (text.isNotEmpty()) {
                        rawElements.add(TextRun(text = text, isUnderline = true))
                    }
                }
            }
        }

        // Coalesce adjacent plain TextRuns with identical style so LaTeX delimiters split across Word runs parse cleanly!
        val mergedElements = coalesceAndExtractLatex(rawElements)

        if (mergedElements.isNotEmpty() || listPrefix != null) {
            resultBlocks.add(
                ParagraphBlock(
                    elements = mergedElements,
                    alignment = alignment,
                    headingLevel = headingLevel,
                    listPrefix = listPrefix,
                )
            )
        }
        resultBlocks.addAll(textBoxBlocks)
        return resultBlocks
    }

    private fun coalesceAndExtractLatex(elements: List<InlineElement>): List<InlineElement> {
        val coalesced = mutableListOf<InlineElement>()
        for (el in elements) {
            val prev = coalesced.lastOrNull()
            if (el is TextRun && prev is TextRun &&
                el.isBold == prev.isBold &&
                el.isItalic == prev.isItalic &&
                el.isUnderline == prev.isUnderline
            ) {
                coalesced[coalesced.lastIndex] = prev.copy(text = prev.text + el.text)
            } else {
                coalesced.add(el)
            }
        }

        val finalElements = mutableListOf<InlineElement>()
        for (el in coalesced) {
            if (el !is TextRun) {
                finalElements.add(el)
                continue
            }
            val text = el.text
            var cursor = 0
            val matches = latexInlinePattern.findAll(text).toList()
            if (matches.isEmpty()) {
                finalElements.add(el)
                continue
            }
            for (m in matches) {
                if (m.range.first > cursor) {
                    val before = text.substring(cursor, m.range.first)
                    if (before.isNotEmpty()) {
                        finalElements.add(el.copy(text = before))
                    }
                }
                val blockDollar = m.groupValues[2]
                val blockBracket = m.groupValues[3]
                val inlineDollar = m.groupValues[4]
                val inlineParen = m.groupValues[5]

                val isBlock = blockDollar.isNotEmpty() || blockBracket.isNotEmpty()
                val latexContent = when {
                    blockDollar.isNotEmpty() -> blockDollar
                    blockBracket.isNotEmpty() -> blockBracket
                    inlineDollar.isNotEmpty() -> inlineDollar
                    else -> inlineParen
                }.trim()

                finalElements.add(
                    MathRun(
                        latex = latexContent,
                        isDisplayBlock = isBlock,
                        sourceFormat = if (isBlock) MathSourceFormat.LATEX_BLOCK else MathSourceFormat.LATEX_INLINE,
                        originalRawSnippet = m.value,
                        hasComplexityWarning = true,
                        warningReason = "Chuỗi LaTeX thô trong Word không tự render nếu thiếu plugin",
                    )
                )
                cursor = m.range.last + 1
            }
            if (cursor < text.length) {
                val after = text.substring(cursor)
                if (after.isNotEmpty()) {
                    finalElements.add(el.copy(text = after))
                }
            }
        }
        return finalElements
    }

    private fun parseTable(
        tblElement: Element,
        relsMap: Map<String, String>,
        styleHeadings: Map<String, Int>,
        numberingFormats: Map<String, String>,
        listCounters: MutableMap<String, Int>,
    ): TableBlock {
        val rows = mutableListOf<TableRowData>()
        val trList = childElements(tblElement).filter { localName(it) == "tr" }
        trList.forEachIndexed { rowIdx, tr ->
            val cells = childElements(tr).filter { localName(it) == "tc" }.map { tc ->
                val cellParagraphs = childElements(tc)
                    .filter { localName(it) == "p" }
                    .flatMap {
                        parseParagraphAndTextBoxes(
                            it, relsMap, styleHeadings, numberingFormats, listCounters
                        )
                    }
                    .filterIsInstance<ParagraphBlock>()
                TableCellData(
                    paragraphs = cellParagraphs.ifEmpty {
                        listOf(ParagraphBlock(elements = listOf(TextRun(text = ""))))
                    },
                    isHeader = rowIdx == 0,
                )
            }
            if (cells.isNotEmpty()) {
                rows.add(TableRowData(cells = cells))
            }
        }
        return TableBlock(rows = rows)
    }

    private fun parseRelationships(xmlBytes: ByteArray): Map<String, String> {
        val map = mutableMapOf<String, String>()
        val doc = parseXml(xmlBytes)
        for (rel in childElements(doc.documentElement)) {
            if (localName(rel) == "Relationship") {
                val id = getAttrByLocalName(rel, "Id")
                val target = getAttrByLocalName(rel, "Target")
                if (id != null && target != null) {
                    map[id] = target
                }
            }
        }
        return map
    }

    private fun parseStyleHeadings(xmlBytes: ByteArray): Map<String, Int> {
        val map = mutableMapOf<String, Int>()
        val doc = parseXml(xmlBytes)
        for (style in childElements(doc.documentElement)) {
            if (localName(style) == "style") {
                val styleId = getAttrByLocalName(style, "styleId") ?: continue
                val nameVal = findChild(style, "name")?.let { getAttrByLocalName(it, "val") } ?: styleId
                val lower = nameVal.lowercase()
                when {
                    lower.contains("title") || lower == "heading 1" || lower == "heading1" -> map[styleId] = 1
                    lower == "heading 2" || lower == "heading2" -> map[styleId] = 2
                    lower == "heading 3" || lower == "heading3" -> map[styleId] = 3
                }
            }
        }
        return map
    }

    private fun parseNumberingFormats(xmlBytes: ByteArray): Map<String, String> {
        val abstractFmt = mutableMapOf<String, String>()
        val numIdToFmt = mutableMapOf<String, String>()
        val doc = parseXml(xmlBytes)
        for (child in childElements(doc.documentElement)) {
            when (localName(child)) {
                "abstractNum" -> {
                    val absId = getAttrByLocalName(child, "abstractNumId") ?: continue
                    val lvl0 = findChild(child, "lvl")
                    val numFmt = lvl0?.let { findChild(it, "numFmt") }?.let { getAttrByLocalName(it, "val") }
                    if (numFmt != null) abstractFmt[absId] = numFmt
                }
                "num" -> {
                    val numId = getAttrByLocalName(child, "numId") ?: continue
                    val absRef = findChild(child, "abstractNumId")?.let { getAttrByLocalName(it, "val") }
                    if (absRef != null && abstractFmt.containsKey(absRef)) {
                        numIdToFmt[numId] = abstractFmt[absRef]!!
                    }
                }
            }
        }
        return numIdToFmt
    }

    private fun parseAlignment(pPr: Element?): TextAlignment {
        val jc = pPr?.let { findChild(it, "jc") }?.let { getAttrByLocalName(it, "val") }
        return when (jc?.lowercase()) {
            "center" -> TextAlignment.CENTER
            "right", "end" -> TextAlignment.RIGHT
            "both", "distribute" -> TextAlignment.JUSTIFY
            else -> TextAlignment.LEFT
        }
    }

    private fun parseHeadingLevel(pPr: Element?, styleHeadings: Map<String, Int>): Int {
        val styleId = pPr?.let { findChild(it, "pStyle") }?.let { getAttrByLocalName(it, "val") } ?: return 0
        styleHeadings[styleId]?.let { return it }
        val lower = styleId.lowercase()
        return when {
            lower.contains("title") || lower.contains("heading1") || lower == "h1" -> 1
            lower.contains("heading2") || lower == "h2" -> 2
            lower.contains("heading3") || lower == "h3" -> 3
            else -> 0
        }
    }

    private fun parseListPrefix(
        pPr: Element?,
        numberingFormats: Map<String, String>,
        listCounters: MutableMap<String, Int>,
    ): String? {
        val numPr = pPr?.let { findChild(it, "numPr") } ?: return null
        val numId = findChild(numPr, "numId")?.let { getAttrByLocalName(it, "val") } ?: return null
        val fmt = numberingFormats[numId] ?: "decimal"
        return if (fmt == "bullet") {
            "•"
        } else {
            val next = (listCounters[numId] ?: 0) + 1
            listCounters[numId] = next
            "$next."
        }
    }

    private fun hasEnabledToggle(rPr: Element, tagName: String): Boolean {
        val child = findChild(rPr, tagName) ?: return false
        val v = getAttrByLocalName(child, "val")
        return v == null || (v != "0" && v.lowercase() != "false")
    }

    private fun deriveDocumentTitle(blocks: List<DocBlock>, fileName: String): String {
        val firstHeading = blocks.filterIsInstance<ParagraphBlock>()
            .firstOrNull { it.headingLevel == 1 }
            ?.elements
            ?.filterIsInstance<TextRun>()
            ?.joinToString("") { it.text }
            ?.trim()
        if (!firstHeading.isNullOrBlank()) return firstHeading.take(72)
        return fileName.removeSuffix(".docx").replace('_', ' ')
    }

    private fun parseXml(bytes: ByteArray): Document {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
        }
        return factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
    }

    private fun readBoundedBytes(input: InputStream): ByteArray {
        val baos = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            total += read
            if (total > MAX_ENTRY_BYTES) break
            baos.write(buf, 0, read)
        }
        return baos.toByteArray()
    }

    private fun localName(node: Node): String {
        val ln = node.localName
        if (!ln.isNullOrEmpty()) return ln
        val n = node.nodeName ?: return ""
        val idx = n.indexOf(':')
        return if (idx >= 0) n.substring(idx + 1) else n
    }

    private fun childElements(parent: Element): List<Element> {
        val list = mutableListOf<Element>()
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val item = children.item(i)
            if (item is Element) list.add(item)
        }
        return list
    }

    private fun findChild(parent: Element, local: String): Element? =
        childElements(parent).firstOrNull { localName(it) == local }

    private fun findFirstDescendant(root: Element, local: String): Element? {
        val children = root.childNodes
        for (i in 0 until children.length) {
            val item = children.item(i)
            if (item is Element) {
                if (localName(item) == local) return item
                val found = findFirstDescendant(item, local)
                if (found != null) return found
            }
        }
        return null
    }

    private fun getAttrByLocalName(element: Element, attrLocal: String): String? {
        val attrs = element.attributes ?: return null
        for (i in 0 until attrs.length) {
            val attr = attrs.item(i)
            if (localName(attr) == attrLocal) return attr.nodeValue
        }
        return null
    }
}
