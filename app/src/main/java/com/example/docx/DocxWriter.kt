package com.example.docx

import com.example.math.LatexToOmmlConverter
import com.example.model.DocBlock
import com.example.model.ImageRun
import com.example.model.MathRun
import com.example.model.ParagraphBlock
import com.example.model.ParsedDocxDocument
import com.example.model.TableBlock
import com.example.model.TextAlignment
import com.example.model.TextBoxBlock
import com.example.model.TextRun
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Writes an edited or newly created ParsedDocxDocument back into a valid .docx archive.
 * When a source .docx exists, preserves all untouched parts (styles, theme, numbering, media,
 * relationships, content types) byte-for-byte while replacing word/document.xml with updated
 * text and standard Office Math (<m:oMath> / <m:oMathPara>) nodes.
 */
object DocxWriter {

    fun writeDocx(
        document: ParsedDocxDocument,
        outputStream: OutputStream,
        sourceDocxFile: File? = null,
    ) {
        val existingEntries = linkedMapOf<String, ByteArray>()
        if (sourceDocxFile != null && sourceDocxFile.exists()) {
            ZipInputStream(FileInputStream(sourceDocxFile)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && !entry.name.contains("..")) {
                        val baos = ByteArrayOutputStream()
                        zis.copyTo(baos)
                        existingEntries[entry.name] = baos.toByteArray()
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }

        if (existingEntries.isEmpty()) {
            existingEntries["[Content_Types].xml"] = defaultContentTypes().toByteArray(Charsets.UTF_8)
            existingEntries["_rels/.rels"] = defaultRootRels().toByteArray(Charsets.UTF_8)
            existingEntries["word/_rels/document.xml.rels"] = defaultDocumentRels().toByteArray(Charsets.UTF_8)
            existingEntries["word/styles.xml"] = defaultStylesXml().toByteArray(Charsets.UTF_8)
        }

        val updatedDocumentXml = buildDocumentXml(document)
        existingEntries["word/document.xml"] = updatedDocumentXml.toByteArray(Charsets.UTF_8)

        ZipOutputStream(outputStream).use { zos ->
            for ((name, bytes) in existingEntries) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytes)
                zos.closeEntry()
            }
        }
    }

    fun buildDocumentXml(document: ParsedDocxDocument): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("\n")
        append(
            """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" """ +
                """xmlns:m="http://schemas.openxmlformats.org/officeDocument/2006/math" """ +
                """xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">"""
        )
        append("\n<w:body>\n")
        for (block in document.blocks) {
            append(serializeBlock(block))
        }
        append("""<w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1134" w:right="1134" w:bottom="1134" w:left="1134"/></w:sectPr>""")
        append("\n</w:body>\n</w:document>")
    }

    private fun serializeBlock(block: DocBlock): String = when (block) {
        is ParagraphBlock -> serializeParagraph(block)
        is TableBlock -> serializeTable(block)
        is TextBoxBlock -> serializeTextBox(block)
    }

    private fun serializeParagraph(p: ParagraphBlock): String = buildString {
        append("<w:p>")
        val hasProps = p.headingLevel > 0 || p.alignment != TextAlignment.LEFT
        if (hasProps) {
            append("<w:pPr>")
            if (p.headingLevel in 1..3) {
                append("""<w:pStyle w:val="Heading${p.headingLevel}"/>""")
            }
            val jc = when (p.alignment) {
                TextAlignment.CENTER -> "center"
                TextAlignment.RIGHT -> "right"
                TextAlignment.JUSTIFY -> "both"
                TextAlignment.LEFT -> null
            }
            if (jc != null) append("""<w:jc w:val="$jc"/>""")
            append("</w:pPr>")
        }

        if (!p.listPrefix.isNullOrBlank()) {
            append("""<w:r><w:rPr><w:b/></w:rPr><w:t xml:space="preserve">${escapeXml(p.listPrefix)} </w:t></w:r>""")
        }

        for (el in p.elements) {
            when (el) {
                is TextRun -> {
                    append("<w:r>")
                    if (el.isBold || el.isItalic || el.isUnderline) {
                        append("<w:rPr>")
                        if (el.isBold) append("<w:b/>")
                        if (el.isItalic) append("<w:i/>")
                        if (el.isUnderline) append("""<w:u w:val="single"/>""")
                        append("</w:rPr>")
                    }
                    val lines = el.text.split("\n")
                    lines.forEachIndexed { idx, line ->
                        if (idx > 0) append("<w:br/>")
                        append("""<w:t xml:space="preserve">${escapeXml(line)}</w:t>""")
                    }
                    append("</w:r>")
                }
                is MathRun -> {
                    append(LatexToOmmlConverter.toOmmlXml(el.latex, el.isDisplayBlock))
                }
                is ImageRun -> {
                    append("""<w:r><w:t xml:space="preserve">[${escapeXml(el.description)}]</w:t></w:r>""")
                }
            }
        }
        append("</w:p>\n")
    }

    private fun serializeTable(table: TableBlock): String = buildString {
        append("<w:tbl><w:tblPr><w:tblBorders>")
        append("""<w:top w:val="single" w:sz="6" w:color="334155"/>""")
        append("""<w:left w:val="single" w:sz="6" w:color="334155"/>""")
        append("""<w:bottom w:val="single" w:sz="6" w:color="334155"/>""")
        append("""<w:right w:val="single" w:sz="6" w:color="334155"/>""")
        append("""<w:insideH w:val="single" w:sz="4" w:color="94A3B8"/>""")
        append("""<w:insideV w:val="single" w:sz="4" w:color="94A3B8"/>""")
        append("</w:tblBorders></w:tblPr>")
        for (row in table.rows) {
            append("<w:tr>")
            for (cell in row.cells) {
                append("<w:tc>")
                for (p in cell.paragraphs) {
                    append(serializeParagraph(p))
                }
                append("</w:tc>")
            }
            append("</w:tr>")
        }
        append("</w:tbl>\n")
    }

    private fun serializeTextBox(tb: TextBoxBlock): String = buildString {
        append("""<w:p><w:r><w:pict><w:txbxContent>""")
        for (p in tb.paragraphs) {
            append(serializeParagraph(p))
        }
        append("""</w:txbxContent></w:pict></w:r></w:p>""")
        append("\n")
    }

    private fun escapeXml(input: String): String = input
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun defaultContentTypes(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
  <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
</Types>"""

    private fun defaultRootRels(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

    private fun defaultDocumentRels(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rIdStyles" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

    private fun defaultStylesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:style w:type="paragraph" w:default="1" w:styleId="Normal">
    <w:name w:val="Normal"/>
    <w:rPr><w:rFonts w:ascii="Times New Roman" w:hAnsi="Times New Roman"/><w:sz w:val="26"/></w:rPr>
  </w:style>
  <w:style w:type="paragraph" w:styleId="Heading1">
    <w:name w:val="heading 1"/>
    <w:rPr><w:b/><w:sz w:val="34"/></w:rPr>
  </w:style>
  <w:style w:type="paragraph" w:styleId="Heading2">
    <w:name w:val="heading 2"/>
    <w:rPr><w:b/><w:sz w:val="28"/></w:rPr>
  </w:style>
  <w:style w:type="paragraph" w:styleId="Heading3">
    <w:name w:val="heading 3"/>
    <w:rPr><w:b/><w:sz w:val="26"/></w:rPr>
  </w:style>
</w:styles>"""
}
