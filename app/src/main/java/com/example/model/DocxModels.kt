package com.example.model

import java.util.UUID

enum class DocumentTag(val displayName: String) {
    EXAM("Đề kiểm tra"),
    LESSON("Giáo án"),
    SOLUTION("Lời giải chi tiết"),
    OTHER("Khác");

    companion object {
        fun fromName(name: String?): DocumentTag =
            entries.firstOrNull { it.name == name } ?: OTHER
    }
}

enum class TextAlignment {
    LEFT,
    CENTER,
    RIGHT,
    JUSTIFY
}

enum class MathSourceFormat {
    OMML_INLINE,
    OMML_BLOCK,
    LATEX_INLINE,
    LATEX_BLOCK
}

sealed interface InlineElement {
    val id: String
}

data class TextRun(
    override val id: String = UUID.randomUUID().toString(),
    val text: String,
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val isUnderline: Boolean = false,
    val fontSizeSp: Float? = null,
) : InlineElement

data class MathRun(
    override val id: String = UUID.randomUUID().toString(),
    val latex: String,
    val isDisplayBlock: Boolean = false,
    val sourceFormat: MathSourceFormat = MathSourceFormat.OMML_INLINE,
    val originalRawSnippet: String = "",
    val hasComplexityWarning: Boolean = false,
    val warningReason: String? = null,
) : InlineElement

data class ImageRun(
    override val id: String = UUID.randomUUID().toString(),
    val mediaPath: String,
    val widthDp: Int = 240,
    val heightDp: Int = 140,
    val description: String = "Hình minh họa",
) : InlineElement

sealed interface DocBlock {
    val id: String
}

data class ParagraphBlock(
    override val id: String = UUID.randomUUID().toString(),
    val elements: List<InlineElement>,
    val alignment: TextAlignment = TextAlignment.LEFT,
    val headingLevel: Int = 0, // 0 = normal, 1 = H1, 2 = H2, 3 = H3
    val listPrefix: String? = null, // e.g., "Câu 1.", "Bài 2.", "•"
    val spaceAfterDp: Float = 8f,
) : DocBlock

data class TableCellData(
    val id: String = UUID.randomUUID().toString(),
    val paragraphs: List<ParagraphBlock>,
    val isHeader: Boolean = false,
)

data class TableRowData(
    val id: String = UUID.randomUUID().toString(),
    val cells: List<TableCellData>,
)

data class TableBlock(
    override val id: String = UUID.randomUUID().toString(),
    val rows: List<TableRowData>,
    val caption: String? = null,
) : DocBlock

data class TextBoxBlock(
    override val id: String = UUID.randomUUID().toString(),
    val title: String = "Hộp văn bản",
    val paragraphs: List<ParagraphBlock>,
) : DocBlock

data class ParsedDocxDocument(
    val title: String,
    val fileName: String,
    val blocks: List<DocBlock>,
    val mediaFiles: Map<String, ByteArray> = emptyMap(),
    val rawDocumentXml: String = "",
    val warnings: List<String> = emptyList(),
) {
    fun countFormulas(): Int {
        var total = 0
        blocks.forEach { block ->
            when (block) {
                is ParagraphBlock -> total += block.elements.count { it is MathRun }
                is TableBlock -> block.rows.forEach { row ->
                    row.cells.forEach { cell ->
                        cell.paragraphs.forEach { p ->
                            total += p.elements.count { it is MathRun }
                        }
                    }
                }
                is TextBoxBlock -> block.paragraphs.forEach { p ->
                    total += p.elements.count { it is MathRun }
                }
            }
        }
        return total
    }

    fun countWarningFormulas(): Int {
        var total = 0
        blocks.forEach { block ->
            when (block) {
                is ParagraphBlock -> total += block.elements.count { it is MathRun && it.hasComplexityWarning }
                is TableBlock -> block.rows.forEach { row ->
                    row.cells.forEach { cell ->
                        cell.paragraphs.forEach { p ->
                            total += p.elements.count { it is MathRun && it.hasComplexityWarning }
                        }
                    }
                }
                is TextBoxBlock -> block.paragraphs.forEach { p ->
                    total += p.elements.count { it is MathRun && it.hasComplexityWarning }
                }
            }
        }
        return total
    }
}
