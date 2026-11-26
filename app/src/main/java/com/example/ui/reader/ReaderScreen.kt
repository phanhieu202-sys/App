package com.example.ui.reader

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SaveAs
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.DocBlock
import com.example.model.ImageRun
import com.example.model.InlineElement
import com.example.model.MathRun
import com.example.model.ParagraphBlock
import com.example.model.TableBlock
import com.example.model.TextAlignment
import com.example.model.TextBoxBlock
import com.example.model.TextRun
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalMathColors
import com.example.ui.theme.NotoSerifMathFamily
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    viewModel: ReaderViewModel,
    isDarkMode: Boolean,
    onToggleDarkMode: () -> Unit,
    onBack: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var overflowExpanded by remember { mutableStateOf(false) }

    val saveCopyLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        )
    ) { uri ->
        if (uri != null) viewModel.saveCopyToUri(uri)
    }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) viewModel.exportPdfToUri(uri)
    }

    LaunchedEffect(uiState.snackbarMessage) {
        uiState.snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("reader_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back_cd),
                        )
                    }
                },
                title = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = uiState.document?.title ?: "Đang mở tài liệu…",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (uiState.hasUnsavedChanges) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.tertiaryContainer,
                                ) {
                                    Text(
                                        text = stringResource(R.string.unsaved_changes_badge),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                    )
                                }
                            }
                        }
                        uiState.document?.let { doc ->
                            Text(
                                text = "${doc.fileName} • ${doc.countFormulas()} công thức",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                actions = {
                    // Compare Mode ("Xem gốc vs Xem chuẩn") toggle button
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (uiState.compareMode) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .heightIn(min = 36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { viewModel.toggleCompareMode() }
                            .testTag("compare_mode_toggle"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Compare,
                                contentDescription = stringResource(R.string.compare_mode_label),
                                tint = if (uiState.compareMode) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.compare_mode_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (uiState.compareMode) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }

                    Box {
                        IconButton(
                            onClick = { overflowExpanded = true },
                            modifier = Modifier.testTag("reader_overflow_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = stringResource(R.string.more_options_cd),
                            )
                        }
                        DropdownMenu(
                            expanded = overflowExpanded,
                            onDismissRequest = { overflowExpanded = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.save_overwrite)) },
                                leadingIcon = { Icon(Icons.Default.Save, contentDescription = null) },
                                onClick = {
                                    overflowExpanded = false
                                    viewModel.saveOverwrite()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.save_copy_docx)) },
                                leadingIcon = { Icon(Icons.Default.SaveAs, contentDescription = null) },
                                onClick = {
                                    overflowExpanded = false
                                    val base = uiState.document?.fileName?.removeSuffix(".docx") ?: "MathDocx"
                                    saveCopyLauncher.launch("${base}_ban_sao.docx")
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.share_docx)) },
                                leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                                onClick = {
                                    overflowExpanded = false
                                    viewModel.prepareDocxForShare { file ->
                                        shareFile(
                                            context,
                                            file,
                                            "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                                        )
                                    }
                                },
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Lưu PDF vào máy") },
                                leadingIcon = { Icon(Icons.Default.PictureAsPdf, contentDescription = null) },
                                onClick = {
                                    overflowExpanded = false
                                    val base = uiState.document?.fileName?.removeSuffix(".docx") ?: "MathDocx"
                                    savePdfLauncher.launch("$base.pdf")
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.share_pdf)) },
                                leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                                onClick = {
                                    overflowExpanded = false
                                    viewModel.preparePdfForShare { file ->
                                        shareFile(context, file, "application/pdf")
                                    }
                                },
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text(if (isDarkMode) "Chế độ Sáng (In ấn)" else "Chế độ Tối (Ban đêm)") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (isDarkMode) Icons.Default.LightMode else Icons.Default.DarkMode,
                                        contentDescription = null,
                                    )
                                },
                                onClick = {
                                    overflowExpanded = false
                                    onToggleDarkMode()
                                },
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            CompactEditorActionBar(
                hasUnsavedChanges = uiState.hasUnsavedChanges,
                isBusy = uiState.isSavingOrExporting,
                onInsertFormula = viewModel::openFormulaEditorForNewBlock,
                onAddParagraph = viewModel::openNewParagraphEditor,
                onSave = viewModel::saveOverwrite,
                onSharePdf = {
                    viewModel.preparePdfForShare { file ->
                        shareFile(context, file, "application/pdf")
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                uiState.isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                uiState.errorMessage != null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = uiState.errorMessage ?: "Đã xảy ra lỗi",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
                uiState.document != null -> {
                    val doc = uiState.document!!
                    Column(modifier = Modifier.fillMaxSize()) {
                        AnimatedVisibility(visible = uiState.compareMode) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Compare,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = "${stringResource(R.string.compare_mode_banner)} • ${doc.countWarningFormulas()} công thức phức tạp",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                        }

                        // Document Reading Canvas (~82-85% vertical viewport)
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("document_reader_list"),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            item {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .widthIn(max = 720.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    color = LocalMathColors.current.paperSheet,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    shadowElevation = 1.dp,
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 18.dp, vertical = 20.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Text(
                                            text = "Chạm vào bất kỳ công thức nào để sửa nhanh bằng Bàn phím Toán • Chạm đoạn văn để sửa chữ",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                        doc.blocks.forEach { block ->
                                            DocumentBlockView(
                                                block = block,
                                                mediaFiles = doc.mediaFiles,
                                                compareMode = uiState.compareMode,
                                                onTapFormula = viewModel::openFormulaEditorForExisting,
                                                onTapParagraph = viewModel::openParagraphEditor,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Active Math Keyboard Sheet
    val formulaTarget = uiState.activeFormulaTarget
    if (formulaTarget != null) {
        val (initLatex, initDisplay, isExisting) = when (formulaTarget) {
            is FormulaEditTarget.ExistingFormula -> Triple(formulaTarget.latex, formulaTarget.isDisplayBlock, true)
            is FormulaEditTarget.NewFormulaInParagraph -> Triple("", false, false)
            is FormulaEditTarget.NewDisplayFormulaBlock -> Triple("", true, false)
        }
        MathKeyboardSheet(
            initialLatex = initLatex,
            initialDisplayBlock = initDisplay,
            isEditingExisting = isExisting,
            onDismiss = viewModel::dismissFormulaEditor,
            onApply = viewModel::applyFormulaEdit,
            onDelete = if (isExisting) viewModel::deleteActiveFormula else null,
        )
    }

    // Active Paragraph Edit Sheet
    val paragraphTarget = uiState.activeParagraphTarget
    if (paragraphTarget != null) {
        val (initText, initHeading, isNew, pId) = when (paragraphTarget) {
            is ParagraphEditTarget.ExistingParagraph -> Quad(
                paragraphTarget.serializedText,
                paragraphTarget.headingLevel,
                false,
                paragraphTarget.paragraphId,
            )
            is ParagraphEditTarget.NewParagraph -> Quad("", 0, true, null)
        }
        ParagraphEditSheet(
            initialText = initText,
            initialHeadingLevel = initHeading,
            isNewParagraph = isNew,
            onDismiss = viewModel::dismissParagraphEditor,
            onSave = viewModel::saveParagraphEdit,
            onInsertFormulaIntoParagraph = pId?.let { id ->
                { viewModel.openFormulaEditorForParagraph(id) }
            },
        )
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
private fun CompactEditorActionBar(
    hasUnsavedChanges: Boolean,
    isBusy: Boolean,
    onInsertFormula: () -> Unit,
    onAddParagraph: () -> Unit,
    onSave: () -> Unit,
    onSharePdf: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BottomActionChip(
                icon = Icons.Default.Functions,
                label = "Công thức",
                emphasized = true,
                onClick = onInsertFormula,
                modifier = Modifier
                    .weight(1.15f)
                    .testTag("bottom_add_formula_button"),
            )
            BottomActionChip(
                icon = Icons.Default.EditNote,
                label = "Đoạn văn",
                emphasized = false,
                onClick = onAddParagraph,
                modifier = Modifier
                    .weight(1f)
                    .testTag("bottom_add_paragraph_button"),
            )
            BottomActionChip(
                icon = Icons.Default.Save,
                label = if (hasUnsavedChanges) "Lưu*" else "Lưu",
                emphasized = hasUnsavedChanges,
                enabled = !isBusy,
                onClick = onSave,
                modifier = Modifier
                    .weight(0.85f)
                    .testTag("bottom_save_docx_button"),
            )
            BottomActionChip(
                icon = Icons.Default.PictureAsPdf,
                label = "PDF",
                emphasized = false,
                enabled = !isBusy,
                onClick = onSharePdf,
                modifier = Modifier
                    .weight(0.8f)
                    .testTag("bottom_export_pdf_button"),
            )
        }
    }
}

@Composable
private fun BottomActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    emphasized: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (emphasized) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (emphasized) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface

    Surface(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = bg,
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 6.dp),
        ) {
            Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DocumentBlockView(
    block: DocBlock,
    mediaFiles: Map<String, ByteArray>,
    compareMode: Boolean,
    onTapFormula: (MathRun) -> Unit,
    onTapParagraph: (ParagraphBlock) -> Unit,
) {
    when (block) {
        is ParagraphBlock -> ParagraphBlockView(
            paragraph = block,
            mediaFiles = mediaFiles,
            compareMode = compareMode,
            onTapFormula = onTapFormula,
            onTapParagraph = { onTapParagraph(block) },
        )
        is TableBlock -> TableBlockView(
            table = block,
            mediaFiles = mediaFiles,
            compareMode = compareMode,
            onTapFormula = onTapFormula,
            onTapParagraph = onTapParagraph,
        )
        is TextBoxBlock -> TextBoxBlockView(
            textBox = block,
            mediaFiles = mediaFiles,
            compareMode = compareMode,
            onTapFormula = onTapFormula,
            onTapParagraph = onTapParagraph,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ParagraphBlockView(
    paragraph: ParagraphBlock,
    mediaFiles: Map<String, ByteArray>,
    compareMode: Boolean,
    onTapFormula: (MathRun) -> Unit,
    onTapParagraph: () -> Unit,
) {
    val baseFontSize = when (paragraph.headingLevel) {
        1 -> 20.sp
        2 -> 17.5.sp
        3 -> 16.sp
        else -> 16.sp
    }
    val horizontalAlign = when (paragraph.alignment) {
        TextAlignment.CENTER -> Alignment.CenterHorizontally
        TextAlignment.RIGHT -> Alignment.End
        else -> Alignment.Start
    }
    val flowArrange = when (paragraph.alignment) {
        TextAlignment.CENTER -> Arrangement.Center
        TextAlignment.RIGHT -> Arrangement.End
        else -> Arrangement.Start
    }

    // Split paragraph into sequential chunks so display math blocks sit cleanly on their own centered rows
    val inlineBuffer = mutableListOf<InlineElement>()
    val segments = mutableListOf<Any>()
    for (el in paragraph.elements) {
        if (el is MathRun && el.isDisplayBlock) {
            if (inlineBuffer.isNotEmpty()) {
                segments.add(inlineBuffer.toList())
                inlineBuffer.clear()
            }
            segments.add(el)
        } else if (el is ImageRun) {
            if (inlineBuffer.isNotEmpty()) {
                segments.add(inlineBuffer.toList())
                inlineBuffer.clear()
            }
            segments.add(el)
        } else {
            inlineBuffer.add(el)
        }
    }
    if (inlineBuffer.isNotEmpty()) segments.add(inlineBuffer.toList())

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onTapParagraph)
            .padding(vertical = 2.dp),
        horizontalAlignment = horizontalAlign,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        var prefixRendered = paragraph.listPrefix.isNullOrBlank()
        segments.forEach { seg ->
            when (seg) {
                is MathRun -> {
                    DisplayMathBlockCard(
                        mathRun = seg,
                        compareMode = compareMode,
                        onClick = { onTapFormula(seg) },
                    )
                }
                is ImageRun -> {
                    EmbeddedDocxImage(imageRun = seg, mediaFiles = mediaFiles)
                }
                is List<*> -> {
                    @Suppress("UNCHECKED_CAST")
                    val inlineList = seg as List<InlineElement>
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = flowArrange,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (!prefixRendered) {
                            Text(
                                text = "${paragraph.listPrefix} ",
                                fontFamily = NotoSerifMathFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = baseFontSize,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.align(Alignment.CenterVertically),
                            )
                            prefixRendered = true
                        }
                        inlineList.forEach { el ->
                            when (el) {
                                is TextRun -> {
                                    // Split words gently so FlowRow wraps naturally around inline formulas
                                    val words = remember(el.text) { el.text.split(Regex("(?<=\\s)")) }
                                    words.forEach { word ->
                                        if (word.isNotEmpty()) {
                                            Text(
                                                text = word,
                                                fontFamily = NotoSerifMathFamily,
                                                fontSize = baseFontSize,
                                                fontWeight = if (el.isBold || paragraph.headingLevel > 0) FontWeight.Bold else FontWeight.Normal,
                                                fontStyle = if (el.isItalic) FontStyle.Italic else FontStyle.Normal,
                                                textDecoration = if (el.isUnderline) TextDecoration.Underline else TextDecoration.None,
                                                color = if (paragraph.headingLevel == 1) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                                lineHeight = baseFontSize * 1.45f,
                                                modifier = Modifier.align(Alignment.CenterVertically),
                                            )
                                        }
                                    }
                                }
                                is MathRun -> {
                                    Box(modifier = Modifier.align(Alignment.CenterVertically)) {
                                        InlineMathPill(
                                            mathRun = el,
                                            compareMode = compareMode,
                                            onClick = { onTapFormula(el) },
                                        )
                                    }
                                }
                                else -> Unit
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineMathPill(
    mathRun: MathRun,
    compareMode: Boolean,
    onClick: () -> Unit,
) {
    val mathColors = LocalMathColors.current
    val showCompare = compareMode
    val surfaceColor = if (mathRun.hasComplexityWarning && compareMode) {
        mathColors.formulaWarnSurface
    } else {
        mathColors.formulaSurface
    }
    val borderColor = if (mathRun.hasComplexityWarning && compareMode) {
        mathColors.formulaWarnBorder
    } else {
        mathColors.formulaBorder
    }

    Surface(
        modifier = Modifier
            .padding(horizontal = 2.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .testTag("inline_math_${mathRun.id}"),
        shape = RoundedCornerShape(8.dp),
        color = surfaceColor,
        border = BorderStroke(0.8.dp, borderColor),
    ) {
        if (showCompare) {
            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                Text(
                    text = "Gốc: ${mathRun.originalRawSnippet.ifBlank { mathRun.latex }}",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                MathFormulaView(
                    latex = mathRun.latex,
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        } else {
            Box(modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)) {
                MathFormulaView(
                    latex = mathRun.latex,
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun DisplayMathBlockCard(
    mathRun: MathRun,
    compareMode: Boolean,
    onClick: () -> Unit,
) {
    val mathColors = LocalMathColors.current
    val isWarn = mathRun.hasComplexityWarning && compareMode

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("display_math_${mathRun.id}"),
        shape = RoundedCornerShape(12.dp),
        color = if (isWarn) mathColors.formulaWarnSurface else mathColors.formulaSurface,
        border = BorderStroke(1.dp, if (isWarn) mathColors.formulaWarnBorder else mathColors.formulaBorder),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            if (compareMode) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (mathRun.hasComplexityWarning) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    Text(
                        text = stringResource(R.string.original_word_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = mathRun.originalRawSnippet.ifBlank { mathRun.latex },
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                mathRun.warningReason?.let { reason ->
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                Text(
                    text = stringResource(R.string.rendered_standard_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
                Spacer(modifier = Modifier.height(6.dp))
            }

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                MathFormulaView(
                    latex = mathRun.latex,
                    fontSize = 19.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    scrollable = true,
                )
            }
        }
    }
}

@Composable
private fun TableBlockView(
    table: TableBlock,
    mediaFiles: Map<String, ByteArray>,
    compareMode: Boolean,
    onTapFormula: (MathRun) -> Unit,
    onTapParagraph: (ParagraphBlock) -> Unit,
) {
    val borderColor = MaterialTheme.colorScheme.outline
    val headerBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)

    // Horizontal scroll guarantees wide tables (like Bảng biến thiên) never break page layout
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
    ) {
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .border(1.dp, borderColor, RoundedCornerShape(10.dp))
        ) {
            table.rows.forEachIndexed { rIdx, row ->
                Row(
                    modifier = Modifier.background(
                        if (rIdx == 0) headerBg else MaterialTheme.colorScheme.surface
                    )
                ) {
                    row.cells.forEachIndexed { cIdx, cell ->
                        Box(
                            modifier = Modifier
                                .widthIn(min = 66.dp, max = 140.dp)
                                .border(0.5.dp, borderColor.copy(alpha = 0.55f))
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                cell.paragraphs.forEach { p ->
                                    ParagraphBlockView(
                                        paragraph = p,
                                        mediaFiles = mediaFiles,
                                        compareMode = compareMode,
                                        onTapFormula = onTapFormula,
                                        onTapParagraph = { onTapParagraph(p) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TextBoxBlockView(
    textBox: TextBoxBlock,
    mediaFiles: Map<String, ByteArray>,
    compareMode: Boolean,
    onTapFormula: (MathRun) -> Unit,
    onTapParagraph: (ParagraphBlock) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = textBox.title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
            textBox.paragraphs.forEach { p ->
                ParagraphBlockView(
                    paragraph = p,
                    mediaFiles = mediaFiles,
                    compareMode = compareMode,
                    onTapFormula = onTapFormula,
                    onTapParagraph = { onTapParagraph(p) },
                )
            }
        }
    }
}

@Composable
private fun EmbeddedDocxImage(
    imageRun: ImageRun,
    mediaFiles: Map<String, ByteArray>,
) {
    val bytes = mediaFiles[imageRun.mediaPath]
    val bitmap = remember(bytes) {
        bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = imageRun.description,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 240.dp)
                .clip(RoundedCornerShape(10.dp)),
        )
    }
}

private fun shareFile(context: Context, file: File, mimeType: String) {
    val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file,
    )
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Chia sẻ tài liệu qua Zalo / Messenger / Email"))
}
