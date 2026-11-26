package com.example.ui.reader

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.DocumentEntity
import com.example.data.DocumentRepository
import com.example.model.DocBlock
import com.example.model.InlineElement
import com.example.model.MathRun
import com.example.model.MathSourceFormat
import com.example.model.ParagraphBlock
import com.example.model.ParsedDocxDocument
import com.example.model.TableBlock
import com.example.model.TextAlignment
import com.example.model.TextBoxBlock
import com.example.model.TextRun
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

sealed interface FormulaEditTarget {
    data class ExistingFormula(val mathRunId: String, val latex: String, val isDisplayBlock: Boolean) : FormulaEditTarget
    data class NewFormulaInParagraph(val paragraphId: String) : FormulaEditTarget
    data object NewDisplayFormulaBlock : FormulaEditTarget
}

sealed interface ParagraphEditTarget {
    data class ExistingParagraph(val paragraphId: String, val serializedText: String, val headingLevel: Int) : ParagraphEditTarget
    data object NewParagraph : ParagraphEditTarget
}

data class ReaderUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val entity: DocumentEntity? = null,
    val document: ParsedDocxDocument? = null,
    val compareMode: Boolean = false,
    val hasUnsavedChanges: Boolean = false,
    val isSavingOrExporting: Boolean = false,
    val activeFormulaTarget: FormulaEditTarget? = null,
    val activeParagraphTarget: ParagraphEditTarget? = null,
    val snackbarMessage: String? = null,
)

class ReaderViewModel(
    private val documentId: Long,
    private val repository: DocumentRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReaderUiState())
    val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

    private val inlineLatexRegex = Regex("""(\$\$(.+?)\$\$|\$([^$\n]+?)\$)""", setOf(RegexOption.DOT_MATCHES_ALL))

    init {
        loadDocument()
    }

    fun loadDocument() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val entity = repository.getDocumentEntity(documentId)
            if (entity == null) {
                _uiState.update { it.copy(isLoading = false, errorMessage = "Không tìm thấy tài liệu.") }
                return@launch
            }
            val parsedResult = repository.loadParsedDocument(entity)
            parsedResult.onSuccess { doc ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        entity = entity,
                        document = doc,
                        hasUnsavedChanges = false,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "Không thể đọc nội dung file .docx",
                    )
                }
            }
        }
    }

    fun toggleCompareMode() {
        _uiState.update { it.copy(compareMode = !it.compareMode) }
    }

    fun openFormulaEditorForExisting(mathRun: MathRun) {
        _uiState.update {
            it.copy(
                activeFormulaTarget = FormulaEditTarget.ExistingFormula(
                    mathRunId = mathRun.id,
                    latex = mathRun.latex,
                    isDisplayBlock = mathRun.isDisplayBlock,
                )
            )
        }
    }

    fun openFormulaEditorForNewBlock() {
        _uiState.update { it.copy(activeFormulaTarget = FormulaEditTarget.NewDisplayFormulaBlock) }
    }

    fun openFormulaEditorForParagraph(paragraphId: String) {
        _uiState.update {
            it.copy(
                activeParagraphTarget = null,
                activeFormulaTarget = FormulaEditTarget.NewFormulaInParagraph(paragraphId),
            )
        }
    }

    fun dismissFormulaEditor() {
        _uiState.update { it.copy(activeFormulaTarget = null) }
    }

    fun applyFormulaEdit(latex: String, isDisplayBlock: Boolean) {
        val currentDoc = _uiState.value.document ?: return
        val target = _uiState.value.activeFormulaTarget ?: return

        val updatedBlocks = when (target) {
            is FormulaEditTarget.ExistingFormula -> {
                currentDoc.blocks.map { block ->
                    updateFormulaInBlock(block, target.mathRunId) { old ->
                        old.copy(
                            latex = latex,
                            isDisplayBlock = isDisplayBlock,
                            sourceFormat = if (isDisplayBlock) MathSourceFormat.OMML_BLOCK else MathSourceFormat.OMML_INLINE,
                        )
                    }
                }
            }
            is FormulaEditTarget.NewFormulaInParagraph -> {
                val newRun = MathRun(
                    latex = latex,
                    isDisplayBlock = isDisplayBlock,
                    sourceFormat = if (isDisplayBlock) MathSourceFormat.OMML_BLOCK else MathSourceFormat.OMML_INLINE,
                    originalRawSnippet = latex,
                )
                currentDoc.blocks.map { block ->
                    appendElementToParagraphInBlock(block, target.paragraphId, newRun)
                }
            }
            is FormulaEditTarget.NewDisplayFormulaBlock -> {
                val newBlock = ParagraphBlock(
                    elements = listOf(
                        MathRun(
                            latex = latex,
                            isDisplayBlock = isDisplayBlock,
                            sourceFormat = if (isDisplayBlock) MathSourceFormat.OMML_BLOCK else MathSourceFormat.OMML_INLINE,
                            originalRawSnippet = latex,
                        )
                    ),
                    alignment = if (isDisplayBlock) TextAlignment.CENTER else TextAlignment.LEFT,
                )
                currentDoc.blocks + newBlock
            }
        }

        _uiState.update {
            it.copy(
                document = currentDoc.copy(blocks = updatedBlocks),
                activeFormulaTarget = null,
                hasUnsavedChanges = true,
                snackbarMessage = "Đã cập nhật công thức",
            )
        }
    }

    fun deleteActiveFormula() {
        val currentDoc = _uiState.value.document ?: return
        val target = _uiState.value.activeFormulaTarget as? FormulaEditTarget.ExistingFormula ?: return
        val updatedBlocks = currentDoc.blocks.mapNotNull { block ->
            removeFormulaFromBlock(block, target.mathRunId)
        }
        _uiState.update {
            it.copy(
                document = currentDoc.copy(blocks = updatedBlocks),
                activeFormulaTarget = null,
                hasUnsavedChanges = true,
                snackbarMessage = "Đã xóa công thức",
            )
        }
    }

    fun openParagraphEditor(paragraph: ParagraphBlock) {
        val serialized = serializeParagraphForEditing(paragraph)
        _uiState.update {
            it.copy(
                activeParagraphTarget = ParagraphEditTarget.ExistingParagraph(
                    paragraphId = paragraph.id,
                    serializedText = serialized,
                    headingLevel = paragraph.headingLevel,
                )
            )
        }
    }

    fun openNewParagraphEditor() {
        _uiState.update { it.copy(activeParagraphTarget = ParagraphEditTarget.NewParagraph) }
    }

    fun dismissParagraphEditor() {
        _uiState.update { it.copy(activeParagraphTarget = null) }
    }

    fun saveParagraphEdit(text: String, headingLevel: Int) {
        val currentDoc = _uiState.value.document ?: return
        val target = _uiState.value.activeParagraphTarget ?: return
        val parsedElements = parseInlineTextWithDollarLatex(text)

        val updatedBlocks = when (target) {
            is ParagraphEditTarget.ExistingParagraph -> {
                currentDoc.blocks.map { block ->
                    updateParagraphInBlock(block, target.paragraphId) { old ->
                        old.copy(
                            elements = parsedElements,
                            headingLevel = headingLevel,
                            alignment = if (headingLevel == 1) TextAlignment.CENTER else old.alignment,
                        )
                    }
                }
            }
            is ParagraphEditTarget.NewParagraph -> {
                currentDoc.blocks + ParagraphBlock(
                    elements = parsedElements,
                    headingLevel = headingLevel,
                    alignment = if (headingLevel == 1) TextAlignment.CENTER else TextAlignment.LEFT,
                )
            }
        }

        _uiState.update {
            it.copy(
                document = currentDoc.copy(blocks = updatedBlocks),
                activeParagraphTarget = null,
                hasUnsavedChanges = true,
                snackbarMessage = "Đã lưu đoạn văn",
            )
        }
    }

    fun saveOverwrite() {
        val entity = _uiState.value.entity ?: return
        val doc = _uiState.value.document ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingOrExporting = true) }
            val result = repository.saveOverwrite(entity, doc)
            _uiState.update { state ->
                result.fold(
                    onSuccess = {
                        state.copy(
                            isSavingOrExporting = false,
                            hasUnsavedChanges = false,
                            snackbarMessage = "Đã lưu chuẩn OMML vào ${entity.fileName}",
                        )
                    },
                    onFailure = { err ->
                        state.copy(
                            isSavingOrExporting = false,
                            snackbarMessage = "Lỗi lưu file: ${err.message}",
                        )
                    }
                )
            }
        }
    }

    fun saveCopyToUri(uri: Uri) {
        val entity = _uiState.value.entity ?: return
        val doc = _uiState.value.document ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingOrExporting = true) }
            val result = repository.saveCopyToUri(entity, doc, uri)
            _uiState.update { state ->
                result.fold(
                    onSuccess = {
                        state.copy(
                            isSavingOrExporting = false,
                            hasUnsavedChanges = false,
                            snackbarMessage = "Đã lưu bản sao .docx thành công!",
                        )
                    },
                    onFailure = { err ->
                        state.copy(
                            isSavingOrExporting = false,
                            snackbarMessage = "Lỗi lưu bản sao: ${err.message}",
                        )
                    }
                )
            }
        }
    }

    fun exportPdfToUri(uri: Uri) {
        val doc = _uiState.value.document ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingOrExporting = true) }
            val result = repository.exportPdfToUri(doc, uri)
            _uiState.update { state ->
                result.fold(
                    onSuccess = {
                        state.copy(
                            isSavingOrExporting = false,
                            snackbarMessage = "Đã xuất tệp PDF chuẩn A4 thành công!",
                        )
                    },
                    onFailure = { err ->
                        state.copy(
                            isSavingOrExporting = false,
                            snackbarMessage = "Lỗi xuất PDF: ${err.message}",
                        )
                    }
                )
            }
        }
    }

    fun preparePdfForShare(onReady: (File) -> Unit) {
        val doc = _uiState.value.document ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingOrExporting = true) }
            val result = repository.exportPdfToCache(doc)
            _uiState.update { it.copy(isSavingOrExporting = false) }
            result.onSuccess(onReady).onFailure { err ->
                _uiState.update { it.copy(snackbarMessage = "Không thể xuất PDF: ${err.message}") }
            }
        }
    }

    fun prepareDocxForShare(onReady: (File) -> Unit) {
        val entity = _uiState.value.entity ?: return
        val doc = _uiState.value.document ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingOrExporting = true) }
            val result = repository.exportDocxForShare(entity, doc)
            _uiState.update { it.copy(isSavingOrExporting = false) }
            result.onSuccess(onReady).onFailure { err ->
                _uiState.update { it.copy(snackbarMessage = "Không thể xuất .docx: ${err.message}") }
            }
        }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun serializeParagraphForEditing(p: ParagraphBlock): String = buildString {
        if (!p.listPrefix.isNullOrBlank()) append("${p.listPrefix} ")
        for (el in p.elements) {
            when (el) {
                is TextRun -> append(el.text)
                is MathRun -> {
                    if (el.isDisplayBlock) append("\$\$${el.latex}\$\$") else append("\$${el.latex}\$")
                }
                else -> Unit
            }
        }
    }

    private fun parseInlineTextWithDollarLatex(input: String): List<InlineElement> {
        val out = mutableListOf<InlineElement>()
        var cursor = 0
        for (m in inlineLatexRegex.findAll(input)) {
            if (m.range.first > cursor) {
                val before = input.substring(cursor, m.range.first)
                if (before.isNotEmpty()) out.add(TextRun(text = before))
            }
            val block = m.groupValues[2]
            val inline = m.groupValues[3]
            val isBlock = block.isNotEmpty()
            val latex = (if (isBlock) block else inline).trim()
            out.add(
                MathRun(
                    latex = latex,
                    isDisplayBlock = isBlock,
                    sourceFormat = if (isBlock) MathSourceFormat.OMML_BLOCK else MathSourceFormat.OMML_INLINE,
                    originalRawSnippet = m.value,
                )
            )
            cursor = m.range.last + 1
        }
        if (cursor < input.length) {
            val tail = input.substring(cursor)
            if (tail.isNotEmpty()) out.add(TextRun(text = tail))
        }
        return out
    }

    private fun updateFormulaInBlock(block: DocBlock, targetId: String, transform: (MathRun) -> MathRun): DocBlock =
        when (block) {
            is ParagraphBlock -> block.copy(
                elements = block.elements.map { el ->
                    if (el is MathRun && el.id == targetId) transform(el) else el
                }
            )
            is TableBlock -> block.copy(
                rows = block.rows.map { row ->
                    row.copy(
                        cells = row.cells.map { cell ->
                            cell.copy(
                                paragraphs = cell.paragraphs.map { p ->
                                    updateFormulaInBlock(p, targetId, transform) as ParagraphBlock
                                }
                            )
                        }
                    )
                }
            )
            is TextBoxBlock -> block.copy(
                paragraphs = block.paragraphs.map { p ->
                    updateFormulaInBlock(p, targetId, transform) as ParagraphBlock
                }
            )
        }

    private fun removeFormulaFromBlock(block: DocBlock, targetId: String): DocBlock? =
        when (block) {
            is ParagraphBlock -> {
                val filtered = block.elements.filterNot { it is MathRun && it.id == targetId }
                if (filtered.isEmpty() && block.listPrefix.isNullOrBlank()) null else block.copy(elements = filtered)
            }
            is TableBlock -> block.copy(
                rows = block.rows.map { row ->
                    row.copy(
                        cells = row.cells.map { cell ->
                            cell.copy(
                                paragraphs = cell.paragraphs.mapNotNull { p ->
                                    removeFormulaFromBlock(p, targetId) as? ParagraphBlock
                                }.ifEmpty { listOf(ParagraphBlock(elements = listOf(TextRun(text = "")))) }
                            )
                        }
                    )
                }
            )
            is TextBoxBlock -> block.copy(
                paragraphs = block.paragraphs.mapNotNull { p ->
                    removeFormulaFromBlock(p, targetId) as? ParagraphBlock
                }
            )
        }

    private fun appendElementToParagraphInBlock(block: DocBlock, paragraphId: String, el: InlineElement): DocBlock =
        when (block) {
            is ParagraphBlock -> if (block.id == paragraphId) block.copy(elements = block.elements + el) else block
            is TableBlock -> block.copy(
                rows = block.rows.map { row ->
                    row.copy(
                        cells = row.cells.map { cell ->
                            cell.copy(
                                paragraphs = cell.paragraphs.map { p ->
                                    appendElementToParagraphInBlock(p, paragraphId, el) as ParagraphBlock
                                }
                            )
                        }
                    )
                }
            )
            is TextBoxBlock -> block.copy(
                paragraphs = block.paragraphs.map { p ->
                    appendElementToParagraphInBlock(p, paragraphId, el) as ParagraphBlock
                }
            )
        }

    private fun updateParagraphInBlock(
        block: DocBlock,
        paragraphId: String,
        transform: (ParagraphBlock) -> ParagraphBlock,
    ): DocBlock = when (block) {
        is ParagraphBlock -> if (block.id == paragraphId) transform(block) else block
        is TableBlock -> block.copy(
            rows = block.rows.map { row ->
                row.copy(
                    cells = row.cells.map { cell ->
                        cell.copy(
                            paragraphs = cell.paragraphs.map { p ->
                                updateParagraphInBlock(p, paragraphId, transform) as ParagraphBlock
                            }
                        )
                    }
                )
            }
        )
        is TextBoxBlock -> block.copy(
            paragraphs = block.paragraphs.map { p ->
                updateParagraphInBlock(p, paragraphId, transform) as ParagraphBlock
            }
        )
    }

    class Factory(
        private val documentId: Long,
        private val repository: DocumentRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ReaderViewModel(documentId, repository) as T
        }
    }
}
