package com.example.docx

import com.example.model.DocumentTag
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
import java.io.File
import java.io.FileOutputStream

data class SeededDocxInfo(
    val file: File,
    val title: String,
    val tag: DocumentTag,
    val formulaCount: Int,
)

/**
 * Generates authentic, standards-compliant .docx ZIP files containing real OMML (m:oMath,
 * m:oMathPara), tables (bảng biến thiên), text boxes (w:txbxContent), and raw LaTeX delimiters
 * so secondary-school Math teachers can explore, compare, edit, and export immediately.
 */
object SampleDocxGenerator {

    fun ensureStarterDocs(docsDir: File): List<SeededDocxInfo> {
        if (!docsDir.exists()) docsDir.mkdirs()

        val specs = listOf(
            Triple("De_Kiem_Tra_Giua_Ky_Toan_12.docx", DocumentTag.EXAM, buildGrade12ExamDoc()),
            Triple("Giao_An_Tich_Phan_Toan_12.docx", DocumentTag.LESSON, buildIntegralLessonDoc()),
            Triple("Loi_Giai_He_PT_Toan_10.docx", DocumentTag.SOLUTION, buildGrade10SolutionDoc()),
        )

        return specs.map { (fileName, tag, docModel) ->
            val file = File(docsDir, fileName)
            if (!file.exists()) {
                FileOutputStream(file).use { out ->
                    DocxWriter.writeDocx(docModel, out)
                }
            }
            SeededDocxInfo(
                file = file,
                title = docModel.title,
                tag = tag,
                formulaCount = docModel.countFormulas(),
            )
        }
    }

    private fun buildGrade12ExamDoc(): ParsedDocxDocument = ParsedDocxDocument(
        title = "ĐỀ KIỂM TRA GIỮA KỲ I — TOÁN 12",
        fileName = "De_Kiem_Tra_Giua_Ky_Toan_12.docx",
        blocks = listOf(
            ParagraphBlock(
                elements = listOf(TextRun(text = "ĐỀ KIỂM TRA GIỮA KỲ I — TOÁN 12", isBold = true)),
                alignment = TextAlignment.CENTER,
                headingLevel = 1,
            ),
            ParagraphBlock(
                elements = listOf(TextRun(text = "Thời gian làm bài: 90 phút (không kể thời gian phát đề)", isItalic = true)),
                alignment = TextAlignment.CENTER,
            ),
            ParagraphBlock(
                elements = listOf(
                    TextRun(text = "Câu 1 (2,0 điểm). ", isBold = true),
                    TextRun(text = "Tìm giá trị cực trị và xét tính đơn điệu của hàm số "),
                    MathRun(latex = "y = \\frac{x^2 - 2x + 3}{x - 1}", isDisplayBlock = false),
                    TextRun(text = " trên tập xác định "),
                    MathRun(latex = "D = \\mathbb{R} \\setminus \\{1\\}", isDisplayBlock = false),
                    TextRun(text = "."),
                ),
            ),
            ParagraphBlock(
                elements = listOf(
                    TextRun(text = "Bảng biến thiên tham khảo của đạo hàm ", isItalic = true),
                    MathRun(latex = "y' = \\frac{x^2 - 2x - 1}{(x-1)^2}", isDisplayBlock = false),
                    TextRun(text = ":", isItalic = true),
                ),
            ),
            TableBlock(
                rows = listOf(
                    TableRowData(
                        cells = listOf(
                            TableCellData(paragraphs = listOf(ParagraphBlock(elements = listOf(MathRun(latex = "x")), alignment = TextAlignment.CENTER)), isHeader = true),
                            TableCellData(paragraphs = listOf(ParagraphBlock(elements = listOf(MathRun(latex = "-\\infty")), alignment = TextAlignment.CENTER)), isHeader = true),
                            TableCellData(paragraphs = listOf(ParagraphBlock(elements = listOf(MathRun(latex = "1 - \\sqrt{2}")), alignment = TextAlignment.CENTER)), isHeader = true),
                            TableCellData(paragraphs = listOf(ParagraphBlock(elements = listOf(MathRun(latex = "1")), alignment = TextAlignment.CENTER)), isHeader = true),
                            TableCellData(paragraphs = listOf(ParagraphBlock(elements = listOf(MathRun(latex = "1 + \\sqrt{2}")), alignment = TextAlignment.CENTER)), isHeader = true),
                            TableCellData(paragraphs = listOf(ParagraphBlock(elements = listOf(MathRun(latex = "+\\infty")), alignment = TextAlignment.CENTER)), isHeader = true),
                        )
                    ),
                    TableRowData(
                        cells = listOf(
                            TableCellData(paragraphs = listOf(ParagraphBlock(elements = listOf(MathRun(latex = "y'")), alignment = TextAlignment.CENTER))),
                            TableCellData(paragraphs = listOf(ParagraphBlock(elements = listOf(TextRun(text = "+", isBold = true)), alignment = TextAlignment.CENTER))),
                            TableCellData(paragraphs = listOf(ParagraphBlock(elements = listOf(TextRun(text = "0")), alignment = TextAlignment.CENTER))),
                            TableCellData(paragraphs = listOf(ParagraphBlock(elements = listOf(TextRun(text = "‖", isBold = true)), alignment = TextAlignment.CENTER))),
                            TableCellData(paragraphs = listOf(ParagraphBlock(elements = listOf(TextRun(text = "0")), alignment = TextAlignment.CENTER))),
                            TableCellData(paragraphs = listOf(ParagraphBlock(elements = listOf(TextRun(text = "+", isBold = true)), alignment = TextAlignment.CENTER))),
                        )
                    ),
                )
            ),
            ParagraphBlock(
                elements = listOf(
                    TextRun(text = "Câu 2 (2,5 điểm). ", isBold = true),
                    TextRun(text = "Tính các giới hạn và tích phân sau:"),
                ),
            ),
            ParagraphBlock(
                elements = listOf(
                    MathRun(
                        latex = "L = \\lim_{x \\to +\\infty} \\left( \\sqrt{x^2 + 3x} - x \\right) \\quad \\text{và} \\quad I = \\int_{0}^{\\frac{\\pi}{2}} \\frac{\\sin x}{1 + \\cos x}\\,dx",
                        isDisplayBlock = true,
                        sourceFormat = MathSourceFormat.OMML_BLOCK,
                    )
                ),
                alignment = TextAlignment.CENTER,
            ),
            ParagraphBlock(
                elements = listOf(
                    TextRun(text = "Câu 3 (2,0 điểm). ", isBold = true),
                    TextRun(text = "Trong không gian "),
                    MathRun(latex = "Oxyz"),
                    TextRun(text = ", cho ba điểm "),
                    MathRun(latex = "A(1; -2; 3)"),
                    TextRun(text = ", "),
                    MathRun(latex = "B(2; 0; 1)"),
                    TextRun(text = " và "),
                    MathRun(latex = "C(0; 1; 4)"),
                    TextRun(text = ". Tính tích vô hướng "),
                    MathRun(latex = "\\overrightarrow{AB} \\cdot \\overrightarrow{AC}"),
                    TextRun(text = " và góc "),
                    MathRun(latex = "\\widehat{BAC}"),
                    TextRun(text = "."),
                ),
            ),
            TextBoxBlock(
                title = "Lưu ý chấm điểm (Hộp văn bản)",
                paragraphs = listOf(
                    ParagraphBlock(
                        elements = listOf(
                            TextRun(text = "Lưu ý: ", isBold = true),
                            TextRun(text = "Học sinh giải theo cách khác đúng bản chất vẫn đạt điểm tối đa. Điều kiện "),
                            MathRun(latex = "\\forall x \\in \\mathbb{R},\\; x \\ne 1"),
                            TextRun(text = " cần ghi rõ trước khi đạo hàm."),
                        )
                    )
                ),
            ),
        )
    )

    private fun buildIntegralLessonDoc(): ParsedDocxDocument = ParsedDocxDocument(
        title = "GIÁO ÁN: TÍCH PHÂN & ỨNG DỤNG",
        fileName = "Giao_An_Tich_Phan_Toan_12.docx",
        blocks = listOf(
            ParagraphBlock(
                elements = listOf(TextRun(text = "GIÁO ÁN: TÍCH PHÂN & ỨNG DỤNG", isBold = true)),
                alignment = TextAlignment.CENTER,
                headingLevel = 1,
            ),
            ParagraphBlock(
                elements = listOf(TextRun(text = "I. Định nghĩa và công thức Newton–Leibniz", isBold = true)),
                headingLevel = 2,
            ),
            ParagraphBlock(
                elements = listOf(
                    TextRun(text = "Cho hàm số "),
                    MathRun(latex = "f(x)"),
                    TextRun(text = " liên tục trên đoạn "),
                    MathRun(latex = "[a; b]"),
                    TextRun(text = ". Nếu "),
                    MathRun(latex = "F(x)"),
                    TextRun(text = " là một nguyên hàm của "),
                    MathRun(latex = "f(x)"),
                    TextRun(text = " thì tích phân xác định được tính bởi:"),
                ),
            ),
            ParagraphBlock(
                elements = listOf(
                    MathRun(
                        latex = "\\int_{a}^{b} f(x)\\,dx = F(b) - F(a)",
                        isDisplayBlock = true,
                        sourceFormat = MathSourceFormat.OMML_BLOCK,
                    )
                ),
                alignment = TextAlignment.CENTER,
            ),
            ParagraphBlock(
                elements = listOf(TextRun(text = "II. Công thức tích phân từng phần", isBold = true)),
                headingLevel = 2,
            ),
            ParagraphBlock(
                elements = listOf(
                    MathRun(
                        latex = "\\int_{a}^{b} u\\,dv = u\\cdot v \\Big|_{a}^{b} - \\int_{a}^{b} v\\,du",
                        isDisplayBlock = true,
                        sourceFormat = MathSourceFormat.OMML_BLOCK,
                    )
                ),
                alignment = TextAlignment.CENTER,
            ),
            ParagraphBlock(
                elements = listOf(
                    TextRun(text = "Ví dụ mẫu: ", isBold = true),
                    TextRun(text = "Tính diện tích hình phẳng giới hạn bởi đồ thị "),
                    MathRun(latex = "y = x^2 - 4x + 3"),
                    TextRun(text = " và trục hoành "),
                    MathRun(latex = "Ox"),
                    TextRun(text = ":"),
                ),
            ),
            ParagraphBlock(
                elements = listOf(
                    MathRun(
                        latex = "S = \\int_{1}^{3} \\left| x^2 - 4x + 3 \\right|\\,dx = \\frac{4}{3}",
                        isDisplayBlock = true,
                        sourceFormat = MathSourceFormat.OMML_BLOCK,
                    )
                ),
                alignment = TextAlignment.CENTER,
            ),
        )
    )

    private fun buildGrade10SolutionDoc(): ParsedDocxDocument = ParsedDocxDocument(
        title = "LỜI GIẢI CHI TIẾT: HỆ PHƯƠNG TRÌNH & MA TRẬN",
        fileName = "Loi_Giai_He_PT_Toan_10.docx",
        blocks = listOf(
            ParagraphBlock(
                elements = listOf(TextRun(text = "LỜI GIẢI CHI TIẾT: HỆ PHƯƠNG TRÌNH & MA TRẬN", isBold = true)),
                alignment = TextAlignment.CENTER,
                headingLevel = 1,
            ),
            ParagraphBlock(
                elements = listOf(
                    TextRun(text = "Bài 1. ", isBold = true),
                    TextRun(text = "Giải hệ phương trình bậc nhất hai ẩn và kiểm tra định thức hệ số:"),
                ),
            ),
            ParagraphBlock(
                elements = listOf(
                    MathRun(
                        latex = "\\begin{cases} 2x + 3y = 7 \\\\ 5x - y = 9 \\end{cases} \\Leftrightarrow \\begin{cases} x = 2 \\\\ y = 1 \\end{cases}",
                        isDisplayBlock = true,
                        sourceFormat = MathSourceFormat.OMML_BLOCK,
                    )
                ),
                alignment = TextAlignment.CENTER,
            ),
            ParagraphBlock(
                elements = listOf(
                    TextRun(text = "Ma trận hệ số và định thức ", isBold = true),
                    MathRun(latex = "D"),
                    TextRun(text = ":"),
                ),
            ),
            ParagraphBlock(
                elements = listOf(
                    MathRun(
                        latex = "A = \\begin{pmatrix} 2 & 3 \\\\ 5 & -1 \\end{pmatrix} \\Rightarrow D = \\begin{vmatrix} 2 & 3 \\\\ 5 & -1 \\end{vmatrix} = -17 \\ne 0",
                        isDisplayBlock = true,
                        sourceFormat = MathSourceFormat.OMML_BLOCK,
                    )
                ),
                alignment = TextAlignment.CENTER,
            ),
            ParagraphBlock(
                elements = listOf(
                    TextRun(text = "Bài 2 (Bất đẳng thức Cô-si). ", isBold = true),
                    TextRun(text = "Với mọi "),
                    MathRun(latex = "a, b \\in \\mathbb{R},\\; a > 0,\\; b > 0"),
                    TextRun(text = ", ta luôn có:"),
                ),
            ),
            ParagraphBlock(
                elements = listOf(
                    MathRun(
                        latex = "\\frac{a + b}{2} \\ge \\sqrt{ab} \\quad \\text{(dấu bằng xảy ra} \\Leftrightarrow a = b\\text{)}",
                        isDisplayBlock = true,
                        sourceFormat = MathSourceFormat.OMML_BLOCK,
                    )
                ),
                alignment = TextAlignment.CENTER,
            ),
        )
    )
}
