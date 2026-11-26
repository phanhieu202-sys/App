package com.example.ui.reader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.math.LatexParser
import com.example.model.AccentType
import com.example.model.MathNode
import com.example.ui.theme.NotoSerifMathFamily

/**
 * Native Jetpack Compose mathematical typesetter rendering LaTeX ASTs with publication-grade
 * typography (fractions, radicals, tall auto-scaling delimiters, matrices, systems of equations,
 * vectors, limits, integrals, Greek & logic symbols). 100% offline with zero WebView flicker.
 */
@Composable
fun MathFormulaView(
    latex: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 17.sp,
    color: Color = MaterialTheme.colorScheme.onSurface,
    scrollable: Boolean = false,
) {
    val ast = remember(latex) { LatexParser.parse(latex) }
    val contentModifier = if (scrollable) {
        modifier.horizontalScroll(rememberScrollState())
    } else {
        modifier
    }

    Box(
        modifier = contentModifier,
        contentAlignment = Alignment.CenterStart,
    ) {
        RenderMathNode(
            node = ast,
            fontSize = fontSize,
            color = color,
        )
    }
}

@Composable
private fun RenderMathNode(
    node: MathNode,
    fontSize: TextUnit,
    color: Color,
) {
    when (node) {
        is MathNode.Row -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start,
            ) {
                for (child in node.children) {
                    RenderMathNode(child, fontSize, color)
                }
            }
        }
        is MathNode.Identifier -> {
            Text(
                text = node.text,
                color = color,
                fontSize = fontSize,
                fontFamily = NotoSerifMathFamily,
                fontStyle = if (node.italic) FontStyle.Italic else FontStyle.Normal,
                lineHeight = fontSize * 1.15f,
            )
        }
        is MathNode.NumberNode -> {
            Text(
                text = node.text,
                color = color,
                fontSize = fontSize,
                fontFamily = NotoSerifMathFamily,
                lineHeight = fontSize * 1.15f,
            )
        }
        is MathNode.Operator -> {
            val padHorizontal = when (node.symbol) {
                "=", "+", "−", "±", "∓", "×", "÷", "≤", "≥", "≠", "≈", "≡",
                "→", "⇒", "⇐", "⇔", "∈", "∉", "⊂", "⊆", "∪", "∩", "∖", "⊥", "∥" -> 4.dp
                ",", ";" -> 2.dp
                else -> 1.dp
            }
            Text(
                text = node.symbol,
                color = color,
                fontSize = fontSize,
                fontFamily = NotoSerifMathFamily,
                lineHeight = fontSize * 1.15f,
                modifier = Modifier.padding(horizontal = padHorizontal),
            )
        }
        is MathNode.Text -> {
            Text(
                text = node.text,
                color = color,
                fontSize = fontSize,
                fontFamily = NotoSerifMathFamily,
                fontWeight = if (node.isBold) FontWeight.Bold else FontWeight.Normal,
                lineHeight = fontSize * 1.15f,
                modifier = Modifier.padding(horizontal = 1.dp),
            )
        }
        is MathNode.Space -> {
            Spacer(modifier = Modifier.width((fontSize.value * node.emWidth).dp))
        }
        is MathNode.Fraction -> {
            val childSize = (fontSize.value * 0.84f).coerceAtLeast(11f).sp
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(IntrinsicSize.Max)
                    .padding(horizontal = 3.dp),
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    RenderMathNode(node.numerator, childSize, color)
                }
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                ) {
                    drawLine(
                        color = color,
                        start = Offset(0f, size.height / 2f),
                        end = Offset(size.width, size.height / 2f),
                        strokeWidth = 1.25.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
                Box(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    RenderMathNode(node.denominator, childSize, color)
                }
            }
        }
        is MathNode.Sqrt -> {
            val indexSize = (fontSize.value * 0.62f).coerceAtLeast(9.5f).sp
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .height(IntrinsicSize.Min)
                    .padding(horizontal = 2.dp),
            ) {
                if (node.index != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Top)
                            .padding(top = 1.dp, end = 1.dp)
                    ) {
                        RenderMathNode(node.index, indexSize, color)
                    }
                }
                // Draw crisp radical checkmark on the left + top bar above radicand
                Row(
                    modifier = Modifier.height(IntrinsicSize.Min),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Canvas(
                        modifier = Modifier
                            .width(12.dp)
                            .fillMaxHeight()
                    ) {
                        val w = size.width
                        val h = size.height
                        val path = Path().apply {
                            moveTo(0f, h * 0.56f)
                            lineTo(w * 0.36f, h * 0.48f)
                            lineTo(w * 0.58f, h * 0.94f)
                            lineTo(w, 1.5.dp.toPx())
                        }
                        drawPath(
                            path = path,
                            color = color,
                            style = Stroke(
                                width = 1.35.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                            )
                        )
                    }
                    Column(modifier = Modifier.width(IntrinsicSize.Max)) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.5.dp)
                        ) {
                            drawLine(
                                color = color,
                                start = Offset(0f, 1.5.dp.toPx()),
                                end = Offset(size.width, 1.5.dp.toPx()),
                                strokeWidth = 1.25.dp.toPx(),
                                cap = StrokeCap.Square,
                            )
                        }
                        Box(modifier = Modifier.padding(start = 2.dp, end = 4.dp, top = 1.dp, bottom = 1.dp)) {
                            RenderMathNode(node.radicand, fontSize, color)
                        }
                    }
                }
            }
        }
        is MathNode.SubSup -> {
            val scriptSize = (fontSize.value * 0.68f).coerceAtLeast(10f).sp
            Row(verticalAlignment = Alignment.CenterVertically) {
                RenderMathNode(node.base, fontSize, color)
                Column(
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.Start,
                    modifier = Modifier.padding(start = 1.dp),
                ) {
                    if (node.sup != null) {
                        Box(modifier = Modifier.padding(bottom = if (node.sub != null) 2.dp else 7.dp)) {
                            RenderMathNode(node.sup, scriptSize, color)
                        }
                    }
                    if (node.sub != null) {
                        Box(modifier = Modifier.padding(top = if (node.sup != null) 1.dp else 7.dp)) {
                            RenderMathNode(node.sub, scriptSize, color)
                        }
                    }
                }
            }
        }
        is MathNode.BigOp -> {
            val limSize = (fontSize.value * 0.66f).coerceAtLeast(10f).sp
            if (node.isWordOperator) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 3.dp),
                ) {
                    if (node.upper != null) {
                        RenderMathNode(node.upper, limSize, color)
                    }
                    Text(
                        text = node.symbol,
                        color = color,
                        fontSize = fontSize,
                        fontFamily = NotoSerifMathFamily,
                        fontWeight = FontWeight.Medium,
                        lineHeight = fontSize * 1.05f,
                    )
                    if (node.lower != null) {
                        RenderMathNode(node.lower, limSize, color)
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 2.dp),
                ) {
                    Text(
                        text = node.symbol,
                        color = color,
                        fontSize = (fontSize.value * 1.65f).sp,
                        fontFamily = NotoSerifMathFamily,
                        lineHeight = (fontSize.value * 1.65f).sp,
                    )
                    if (node.upper != null || node.lower != null) {
                        Column(
                            verticalArrangement = Arrangement.SpaceBetween,
                            horizontalAlignment = Alignment.Start,
                            modifier = Modifier.padding(start = 2.dp),
                        ) {
                            if (node.upper != null) {
                                Box(modifier = Modifier.padding(bottom = 3.dp)) {
                                    RenderMathNode(node.upper, limSize, color)
                                }
                            }
                            if (node.lower != null) {
                                Box(modifier = Modifier.padding(top = 3.dp)) {
                                    RenderMathNode(node.lower, limSize, color)
                                }
                            }
                        }
                    }
                }
            }
        }
        is MathNode.Delimited -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.height(IntrinsicSize.Min),
            ) {
                if (node.left.isNotEmpty()) {
                    TallDelimiterView(symbol = node.left, color = color)
                }
                Box(modifier = Modifier.padding(horizontal = 2.dp, vertical = 1.dp)) {
                    RenderMathNode(node.content, fontSize, color)
                }
                if (node.right.isNotEmpty()) {
                    TallDelimiterView(symbol = node.right, color = color)
                }
            }
        }
        is MathNode.Accent -> {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(IntrinsicSize.Max)
                    .padding(horizontal = 1.dp),
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                ) {
                    val w = size.width
                    val midY = size.height * 0.55f
                    val stroke = 1.25.dp.toPx()
                    when (node.type) {
                        AccentType.VEC, AccentType.OVERARROW -> {
                            drawLine(color, Offset(1f, midY), Offset(w - 1f, midY), strokeWidth = stroke, cap = StrokeCap.Round)
                            drawLine(color, Offset(w - 4.5.dp.toPx(), midY - 2.5.dp.toPx()), Offset(w - 1f, midY), strokeWidth = stroke, cap = StrokeCap.Round)
                            drawLine(color, Offset(w - 4.5.dp.toPx(), midY + 2.5.dp.toPx()), Offset(w - 1f, midY), strokeWidth = stroke, cap = StrokeCap.Round)
                        }
                        AccentType.OVERLINE -> {
                            drawLine(color, Offset(1f, midY), Offset(w - 1f, midY), strokeWidth = stroke, cap = StrokeCap.Round)
                        }
                        AccentType.HAT, AccentType.WIDEHAT -> {
                            val path = Path().apply {
                                moveTo(1f, size.height - 1f)
                                lineTo(w / 2f, 1f)
                                lineTo(w - 1f, size.height - 1f)
                            }
                            drawPath(path, color, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                        AccentType.TILDE -> {
                            val path = Path().apply {
                                moveTo(1f, midY)
                                quadraticTo(w * 0.25f, 0f, w * 0.5f, midY)
                                quadraticTo(w * 0.75f, size.height, w - 1f, midY)
                            }
                            drawPath(path, color, style = Stroke(width = stroke, cap = StrokeCap.Round))
                        }
                    }
                }
                RenderMathNode(node.base, fontSize, color)
            }
        }
        is MathNode.Matrix -> {
            val cellSize = (fontSize.value * 0.94f).coerceAtLeast(12f).sp
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .height(IntrinsicSize.Min)
                    .padding(horizontal = 2.dp),
            ) {
                if (node.leftDelim.isNotEmpty()) {
                    TallDelimiterView(symbol = node.leftDelim, color = color, widthDp = 12)
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    horizontalAlignment = if (node.isCases || node.isAligned) Alignment.Start else Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    for (row in node.rows) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            for (cell in row) {
                                RenderMathNode(cell, cellSize, color)
                            }
                        }
                    }
                }
                if (node.rightDelim.isNotEmpty()) {
                    TallDelimiterView(symbol = node.rightDelim, color = color, widthDp = 12)
                }
            }
        }
    }
}

@Composable
private fun TallDelimiterView(
    symbol: String,
    color: Color,
    widthDp: Int = 9,
) {
    Canvas(
        modifier = Modifier
            .width(widthDp.dp)
            .fillMaxHeight()
            .padding(vertical = 1.dp)
    ) {
        val w = size.width
        val h = size.height
        val midY = h / 2f
        val stroke = Stroke(width = 1.35.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val path = Path()

        when (symbol) {
            "(" -> {
                path.moveTo(w * 0.85f, 1f)
                path.quadraticTo(w * 0.05f, midY, w * 0.85f, h - 1f)
            }
            ")" -> {
                path.moveTo(w * 0.15f, 1f)
                path.quadraticTo(w * 0.95f, midY, w * 0.15f, h - 1f)
            }
            "[" -> {
                path.moveTo(w * 0.85f, 1f)
                path.lineTo(w * 0.25f, 1f)
                path.lineTo(w * 0.25f, h - 1f)
                path.lineTo(w * 0.85f, h - 1f)
            }
            "]" -> {
                path.moveTo(w * 0.15f, 1f)
                path.lineTo(w * 0.75f, 1f)
                path.lineTo(w * 0.75f, h - 1f)
                path.lineTo(w * 0.15f, h - 1f)
            }
            "{" -> {
                path.moveTo(w * 0.88f, 1f)
                path.quadraticTo(w * 0.46f, 1f, w * 0.46f, h * 0.24f)
                path.lineTo(w * 0.46f, midY - 3.dp.toPx())
                path.lineTo(w * 0.10f, midY)
                path.lineTo(w * 0.46f, midY + 3.dp.toPx())
                path.lineTo(w * 0.46f, h * 0.76f)
                path.quadraticTo(w * 0.46f, h - 1f, w * 0.88f, h - 1f)
            }
            "}" -> {
                path.moveTo(w * 0.12f, 1f)
                path.quadraticTo(w * 0.54f, 1f, w * 0.54f, h * 0.24f)
                path.lineTo(w * 0.54f, midY - 3.dp.toPx())
                path.lineTo(w * 0.90f, midY)
                path.lineTo(w * 0.54f, midY + 3.dp.toPx())
                path.lineTo(w * 0.54f, h * 0.76f)
                path.quadraticTo(w * 0.54f, h - 1f, w * 0.12f, h - 1f)
            }
            "|" -> {
                path.moveTo(w * 0.5f, 1f)
                path.lineTo(w * 0.5f, h - 1f)
            }
            "‖" -> {
                path.moveTo(w * 0.30f, 1f)
                path.lineTo(w * 0.30f, h - 1f)
                path.moveTo(w * 0.70f, 1f)
                path.lineTo(w * 0.70f, h - 1f)
            }
            "⟨" -> {
                path.moveTo(w * 0.85f, 1f)
                path.lineTo(w * 0.15f, midY)
                path.lineTo(w * 0.85f, h - 1f)
            }
            "⟩" -> {
                path.moveTo(w * 0.15f, 1f)
                path.lineTo(w * 0.85f, midY)
                path.lineTo(w * 0.15f, h - 1f)
            }
        }
        drawPath(path = path, color = color, style = stroke)
    }
}
