package com.example

import com.example.docx.DocxParser
import com.example.docx.DocxWriter
import com.example.math.LatexParser
import com.example.math.LatexToOmmlConverter
import com.example.math.MathShorthandEngine
import com.example.model.MathNode
import com.example.model.MathRun
import com.example.model.ParagraphBlock
import com.example.model.ParsedDocxDocument
import com.example.model.TextRun
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class MathDocxEngineTest {

    @Test
    fun latexParserParsesFractionAndIntegral() {
        val fracAst = LatexParser.parse("\\frac{x^2 + 1}{x - 1}")
        assertTrue(fracAst is MathNode.Fraction)

        val intAst = LatexParser.parse("\\int_{0}^{1} x^2\\,dx")
        assertTrue(intAst is MathNode.Row)
        val children = (intAst as MathNode.Row).children
        assertTrue(children.first() is MathNode.BigOp)
    }

    @Test
    fun docxRoundTripPreservesParagraphsAndOmmlFormulas() {
        val original = ParsedDocxDocument(
            title = "Đề kiểm tra thử",
            fileName = "test_math.docx",
            blocks = listOf(
                ParagraphBlock(
                    elements = listOf(TextRun(text = "Đề kiểm tra thử", isBold = true)),
                    headingLevel = 1,
                ),
                ParagraphBlock(
                    elements = listOf(
                        TextRun(text = "Tính đạo hàm của "),
                        MathRun(latex = "y = \\frac{x^2 + 1}{x - 1}", isDisplayBlock = false),
                    )
                ),
                ParagraphBlock(
                    elements = listOf(
                        MathRun(
                            latex = "\\begin{cases} x + y = 3 \\\\ 2x - y = 0 \\end{cases}",
                            isDisplayBlock = true,
                        )
                    )
                ),
            ),
        )

        val baos = ByteArrayOutputStream()
        DocxWriter.writeDocx(original, baos)
        val reparsed = DocxParser.parse(ByteArrayInputStream(baos.toByteArray()), "test_math.docx")

        assertEquals(2, reparsed.countFormulas())
        val mathRuns = reparsed.blocks.filterIsInstance<ParagraphBlock>()
            .flatMap { it.elements }
            .filterIsInstance<MathRun>()
        assertTrue(mathRuns[0].latex.contains("\\frac"))
        assertTrue(mathRuns[1].latex.contains("\\begin{cases}"))
    }

    @Test
    fun shorthandSuggestsFractionAndIntegral() {
        val fracSug = MathShorthandEngine.suggest("y = a/b")
        assertTrue(fracSug.any { it.replacementLatex == "\\frac{a}{b}" })

        val intSug = MathShorthandEngine.suggest("I = int")
        assertTrue(intSug.any { it.replacementLatex.contains("\\int") })
    }

    @Test
    fun latexToOmmlProducesValidTags() {
        val omml = LatexToOmmlConverter.toOmmlXml("\\sqrt[3]{x^2 + 1}", isDisplayBlock = false)
        assertTrue(omml.contains("<m:oMath>"))
        assertTrue(omml.contains("<m:rad>"))
        assertTrue(omml.contains("<m:sSup>"))
    }
}
