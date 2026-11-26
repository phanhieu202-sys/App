package com.example.ui.reader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.math.HandwritingRecognizer
import com.example.math.MathShorthandEngine
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalMathColors

private data class MathKeySpec(
    val label: String,
    val insertLatex: String,
    val cursorBackOffset: Int = 0,
    val isTemplate: Boolean = false,
)

private enum class MathKeyboardTab(val title: String) {
    BASIC("Cơ bản"),
    CALCULUS("Giải tích"),
    GEOMETRY("Hình học"),
    SETS_LOGIC("Tập hợp"),
    GREEK_MATRIX("Hy Lạp & MT"),
    HANDWRITING("Viết tay"),
}

private val basicKeys = listOf(
    MathKeySpec("a/b", "\\frac{}{}", cursorBackOffset = 3, isTemplate = true),
    MathKeySpec("xⁿ", "^{}", cursorBackOffset = 1, isTemplate = true),
    MathKeySpec("xₙ", "_{}", cursorBackOffset = 1, isTemplate = true),
    MathKeySpec("√x", "\\sqrt{}", cursorBackOffset = 1, isTemplate = true),
    MathKeySpec("ⁿ√x", "\\sqrt[n]{}", cursorBackOffset = 1, isTemplate = true),
    MathKeySpec("|x|", "\\left|  \\right|", cursorBackOffset = 8, isTemplate = true),
    MathKeySpec("( )", "\\left(  \\right)", cursorBackOffset = 8, isTemplate = true),
    MathKeySpec("x", "x"),
    MathKeySpec("y", "y"),
    MathKeySpec("=", " = "),
    MathKeySpec("+", " + "),
    MathKeySpec("−", " - "),
    MathKeySpec("×", " \\times "),
    MathKeySpec("÷", " \\div "),
    MathKeySpec("±", " \\pm "),
    MathKeySpec("≤", " \\le "),
    MathKeySpec("≥", " \\ge "),
    MathKeySpec("≠", " \\ne "),
    MathKeySpec("≈", " \\approx "),
    MathKeySpec("∞", "\\infty"),
)

private val calculusKeys = listOf(
    MathKeySpec("lim", "\\lim_{x \\to +\\infty} ", isTemplate = true),
    MathKeySpec("lim x₀", "\\lim_{x \\to x_0} ", isTemplate = true),
    MathKeySpec("dy/dx", "\\frac{dy}{dx}", isTemplate = true),
    MathKeySpec("f'(x)", "f'(x)"),
    MathKeySpec("∫ dx", "\\int f(x)\\,dx", isTemplate = true),
    MathKeySpec("∫ₐᵇ", "\\int_{a}^{b} f(x)\\,dx", isTemplate = true),
    MathKeySpec("∑", "\\sum_{i=1}^{n} ", isTemplate = true),
    MathKeySpec("∏", "\\prod_{i=1}^{n} ", isTemplate = true),
    MathKeySpec("logₐb", "\\log_{a} b", isTemplate = true),
    MathKeySpec("ln x", "\\ln x"),
    MathKeySpec("eˣ", "e^{x}"),
    MathKeySpec("sin", "\\sin "),
    MathKeySpec("cos", "\\cos "),
    MathKeySpec("tan", "\\tan "),
    MathKeySpec("cot", "\\cot "),
    MathKeySpec("dx", "\\,dx"),
)

private val geometryKeys = listOf(
    MathKeySpec("→AB", "\\overrightarrow{AB}", isTemplate = true),
    MathKeySpec("→a", "\\vec{a}", isTemplate = true),
    MathKeySpec("→a·→b", "\\vec{a} \\cdot \\vec{b}", isTemplate = true),
    MathKeySpec("|→u|", "\\left| \\vec{u} \\right|", isTemplate = true),
    MathKeySpec("∠ABC", "\\widehat{ABC}", isTemplate = true),
    MathKeySpec("∠", "\\angle "),
    MathKeySpec("△ABC", "\\triangle ABC", isTemplate = true),
    MathKeySpec("∥", " \\parallel "),
    MathKeySpec("⊥", " \\perp "),
    MathKeySpec("∼", " \\sim "),
    MathKeySpec("°", "^\\circ"),
    MathKeySpec("AB̄", "\\overline{AB}", isTemplate = true),
    MathKeySpec("A(x;y;z)", "A(x; y; z)", isTemplate = true),
    MathKeySpec("(P)", "(P)"),
    MathKeySpec("d⊂(P)", "d \\subset (P)", isTemplate = true),
    MathKeySpec("π", "\\pi"),
)

private val setLogicKeys = listOf(
    MathKeySpec("∈", " \\in "),
    MathKeySpec("∉", " \\notin "),
    MathKeySpec("⊂", " \\subset "),
    MathKeySpec("⊆", " \\subseteq "),
    MathKeySpec("∪", " \\cup "),
    MathKeySpec("∩", " \\cap "),
    MathKeySpec("\\", " \\setminus "),
    MathKeySpec("∅", "\\emptyset"),
    MathKeySpec("∀", "\\forall "),
    MathKeySpec("∃", "\\exists "),
    MathKeySpec("⇒", " \\Rightarrow "),
    MathKeySpec("⇔", " \\Leftrightarrow "),
    MathKeySpec("ℕ", "\\mathbb{N}"),
    MathKeySpec("ℤ", "\\mathbb{Z}"),
    MathKeySpec("ℚ", "\\mathbb{Q}"),
    MathKeySpec("ℝ", "\\mathbb{R}"),
    MathKeySpec("ℂ", "\\mathbb{C}"),
    MathKeySpec("¬", "\\neg "),
    MathKeySpec("∧", " \\land "),
    MathKeySpec("∨", " \\lor "),
)

private val greekMatrixKeys = listOf(
    MathKeySpec("α", "\\alpha"),
    MathKeySpec("β", "\\beta"),
    MathKeySpec("γ", "\\gamma"),
    MathKeySpec("Δ", "\\Delta"),
    MathKeySpec("π", "\\pi"),
    MathKeySpec("φ", "\\varphi"),
    MathKeySpec("λ", "\\lambda"),
    MathKeySpec("θ", "\\theta"),
    MathKeySpec("ω", "\\omega"),
    MathKeySpec("Ω", "\\Omega"),
    MathKeySpec("Σ", "\\Sigma"),
    MathKeySpec("ε", "\\varepsilon"),
    MathKeySpec("Hệ 2 PT", "\\begin{cases} x + y = 3 \\\\ 2x - y = 0 \\end{cases}", isTemplate = true),
    MathKeySpec("Hệ 3 PT", "\\begin{cases} x + y + z = 6 \\\\ x - y = 1 \\\\ 2y + z = 5 \\end{cases}", isTemplate = true),
    MathKeySpec("MT 2×2", "\\begin{pmatrix} a & b \\\\ c & d \\end{pmatrix}", isTemplate = true),
    MathKeySpec("MT 3×3", "\\begin{pmatrix} 1 & 0 & 0 \\\\ 0 & 1 & 0 \\\\ 0 & 0 & 1 \\end{pmatrix}", isTemplate = true),
    MathKeySpec("Định thức", "\\begin{vmatrix} a & b \\\\ c & d \\end{vmatrix}", isTemplate = true),
    MathKeySpec("Nhiều dòng", "\\begin{aligned} y &= x^2 - 2x + 1 \\\\ &= (x - 1)^2 \\end{aligned}", isTemplate = true),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MathKeyboardSheet(
    initialLatex: String,
    initialDisplayBlock: Boolean,
    isEditingExisting: Boolean,
    onDismiss: () -> Unit,
    onApply: (latex: String, isDisplayBlock: Boolean) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val mathColors = LocalMathColors.current

    var fieldValue by remember(initialLatex) {
        mutableStateOf(TextFieldValue(text = initialLatex, selection = TextRange(initialLatex.length)))
    }
    var isDisplayBlock by remember(initialDisplayBlock) { mutableStateOf(initialDisplayBlock) }
    var selectedTabIndex by remember { mutableIntStateOf(0) }

    val suggestions = remember(fieldValue.text) {
        MathShorthandEngine.suggest(fieldValue.text)
    }

    fun insertAtCursor(snippet: String, cursorBackOffset: Int = 0) {
        val current = fieldValue.text
        val start = fieldValue.selection.min.coerceIn(0, current.length)
        val end = fieldValue.selection.max.coerceIn(0, current.length)
        val nextText = current.substring(0, start) + snippet + current.substring(end)
        val newCursor = (start + snippet.length - cursorBackOffset).coerceIn(0, nextText.length)
        fieldValue = TextFieldValue(text = nextText, selection = TextRange(newCursor))
    }

    fun backspaceAtCursor() {
        val current = fieldValue.text
        val start = fieldValue.selection.min.coerceIn(0, current.length)
        val end = fieldValue.selection.max.coerceIn(0, current.length)
        if (start != end) {
            val next = current.removeRange(start, end)
            fieldValue = TextFieldValue(next, TextRange(start))
        } else if (start > 0) {
            val next = current.removeRange(start - 1, start)
            fieldValue = TextFieldValue(next, TextRange(start - 1))
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(top = 12.dp, bottom = 12.dp)
        ) {
            // Header Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (isEditingExisting) stringResource(R.string.edit_formula) else stringResource(R.string.insert_formula),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Dòng riêng",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Switch(
                        checked = isDisplayBlock,
                        onCheckedChange = { isDisplayBlock = it },
                        modifier = Modifier.testTag("display_block_switch"),
                    )
                    if (isEditingExisting && onDelete != null) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.testTag("delete_formula_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = stringResource(R.string.delete),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_math_sheet_button"),
                    ) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cancel))
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Live Rendered Math Preview Box
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .heightIn(min = 68.dp, max = 124.dp),
                shape = RoundedCornerShape(14.dp),
                color = mathColors.formulaSurface,
                border = BorderStroke(1.dp, mathColors.formulaBorder),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (fieldValue.text.isBlank()) {
                        Text(
                            text = stringResource(R.string.formula_preview_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        MathFormulaView(
                            latex = fieldValue.text,
                            fontSize = 20.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            scrollable = true,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Editable LaTeX + Quick Shorthand TextField
            OutlinedTextField(
                value = fieldValue,
                onValueChange = { fieldValue = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("latex_input_field"),
                textStyle = TextStyle(
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                placeholder = {
                    Text(
                        text = stringResource(R.string.latex_input_placeholder),
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                trailingIcon = {
                    if (fieldValue.text.isNotEmpty()) {
                        IconButton(onClick = { backspaceAtCursor() }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Backspace,
                                contentDescription = "Xóa lùi",
                            )
                        }
                    }
                },
            )

            // Smart Shorthand Suggestions Strip (e.g. a/b -> \frac{a}{b})
            if (suggestions.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(suggestions) { sug ->
                        FilterChip(
                            selected = true,
                            onClick = {
                                val updated = MathShorthandEngine.applySuggestion(fieldValue.text, sug)
                                fieldValue = TextFieldValue(updated, TextRange(updated.length))
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.AutoFixHigh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            label = {
                                Text(
                                    text = "${sug.label}: ${sug.trigger} →",
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            },
                            modifier = Modifier.testTag("shorthand_chip_${sug.trigger}"),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 6 Dedicated Math Keyboard Tabs
            val tabs = MathKeyboardTab.entries
            ScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                edgePadding = 12.dp,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary,
            ) {
                tabs.forEachIndexed { idx, tab ->
                    Tab(
                        selected = selectedTabIndex == idx,
                        onClick = { selectedTabIndex = idx },
                        modifier = Modifier.testTag("math_tab_${tab.name.lowercase()}"),
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (tab == MathKeyboardTab.HANDWRITING) {
                                    Icon(
                                        imageVector = Icons.Default.Draw,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                }
                                Text(
                                    text = tab.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        },
                    )
                }
            }

            // Keyboard Body Surface
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(232.dp)
                    .background(mathColors.keyboardSurface)
                    .padding(horizontal = 10.dp, vertical = 10.dp)
            ) {
                val activeTab = tabs[selectedTabIndex]
                if (activeTab == MathKeyboardTab.HANDWRITING) {
                    HandwritingMathPad(
                        onInsertLatex = { latex -> insertAtCursor(latex) }
                    )
                } else {
                    val keys = when (activeTab) {
                        MathKeyboardTab.BASIC -> basicKeys
                        MathKeyboardTab.CALCULUS -> calculusKeys
                        MathKeyboardTab.GEOMETRY -> geometryKeys
                        MathKeyboardTab.SETS_LOGIC -> setLogicKeys
                        MathKeyboardTab.GREEK_MATRIX -> greekMatrixKeys
                        MathKeyboardTab.HANDWRITING -> emptyList()
                    }
                    val cols = if (activeTab == MathKeyboardTab.GREEK_MATRIX || activeTab == MathKeyboardTab.CALCULUS) 4 else 5
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(cols),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(keys) { key ->
                            MathKeyCap(
                                spec = key,
                                onClick = { insertAtCursor(key.insertLatex, key.cursorBackOffset) },
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Action Footer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = { fieldValue = TextFieldValue("") },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("clear_formula_button"),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Xóa hết")
                }
                Button(
                    onClick = {
                        val trimmed = fieldValue.text.trim()
                        if (trimmed.isNotEmpty()) {
                            onApply(trimmed, isDisplayBlock)
                        }
                    },
                    enabled = fieldValue.text.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("apply_formula_button"),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.apply_formula))
                }
            }
        }
    }
}

@Composable
private fun MathKeyCap(
    spec: MathKeySpec,
    onClick: () -> Unit,
) {
    val mathColors = LocalMathColors.current
    val bgColor = if (spec.isTemplate) mathColors.keyCapSpecial else mathColors.keyCap
    val textColor = if (spec.isTemplate) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Surface(
        modifier = Modifier
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag("math_key_${spec.label}"),
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        tonalElevation = 1.dp,
        shadowElevation = 1.dp,
        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 4.dp),
        ) {
            Text(
                text = spec.label,
                color = textColor,
                fontSize = if (spec.label.length > 5) 11.5.sp else 15.sp,
                fontWeight = if (spec.isTemplate) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun HandwritingMathPad(
    onInsertLatex: (String) -> Unit,
) {
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    var activeStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }

    val allStrokes = remember(strokes.size, activeStroke.size) {
        if (activeStroke.isNotEmpty()) strokes + listOf(activeStroke) else strokes.toList()
    }
    val candidates = remember(strokes.size) {
        HandwritingRecognizer.recognize(strokes.toList())
    }
    val inkColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)

    Column(modifier = Modifier.fillMaxSize()) {
        // Candidate recognition chips bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (candidates.isEmpty()) {
                Text(
                    text = "Vẽ ký hiệu toán bên dưới (vd: √, ∫, =, +, ×, ∞, π, Δ)…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                candidates.forEach { cand ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                onInsertLatex(cand.latex)
                                strokes.clear()
                                activeStroke = emptyList()
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = cand.display,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = cand.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                activeStroke = listOf(offset)
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                activeStroke = activeStroke + change.position
                            },
                            onDragEnd = {
                                if (activeStroke.size >= 2) {
                                    strokes.add(activeStroke)
                                }
                                activeStroke = emptyList()
                            },
                            onDragCancel = {
                                activeStroke = emptyList()
                            }
                        )
                    }
            ) {
                // Draw subtle notebook grid
                val step = 28.dp.toPx()
                var gx = step
                while (gx < size.width) {
                    drawLine(gridColor, Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 0.8f)
                    gx += step
                }
                var gy = step
                while (gy < size.height) {
                    drawLine(gridColor, Offset(0f, gy), Offset(size.width, gy), strokeWidth = 0.8f)
                    gy += step
                }

                // Draw strokes
                for (stroke in allStrokes) {
                    if (stroke.size >= 2) {
                        val path = Path().apply {
                            moveTo(stroke[0].x, stroke[0].y)
                            for (i in 1 until stroke.size) {
                                lineTo(stroke[i].x, stroke[i].y)
                            }
                        }
                        drawPath(
                            path = path,
                            color = inkColor,
                            style = Stroke(
                                width = 3.5.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                            )
                        )
                    }
                }
            }

            IconButton(
                onClick = {
                    strokes.clear()
                    activeStroke = emptyList()
                },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .testTag("clear_handwriting_button"),
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Xóa nét vẽ",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
