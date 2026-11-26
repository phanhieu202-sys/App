package com.example.ui.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.DocumentEntity
import com.example.data.DocumentRepository
import com.example.model.DocumentTag
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LibraryUiState(
    val documents: List<DocumentEntity> = emptyList(),
    val selectedTag: DocumentTag? = null,
    val searchQuery: String = "",
    val isImporting: Boolean = false,
    val statusMessage: String? = null,
)

class LibraryViewModel(
    private val repository: DocumentRepository,
) : ViewModel() {

    private val _selectedTag = MutableStateFlow<DocumentTag?>(null)
    private val _searchQuery = MutableStateFlow("")
    private val _isImporting = MutableStateFlow(false)
    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val uiState: StateFlow<LibraryUiState> = combine(
        repository.allDocuments,
        _selectedTag,
        _searchQuery,
        _isImporting,
        _statusMessage,
    ) { docs, tag, query, importing, msg ->
        val q = query.trim().lowercase()
        val filtered = docs.filter { doc ->
            val matchesTag = tag == null || doc.tag == tag.name
            val matchesQuery = q.isEmpty() ||
                doc.title.lowercase().contains(q) ||
                doc.fileName.lowercase().contains(q)
            matchesTag && matchesQuery
        }
        LibraryUiState(
            documents = filtered,
            selectedTag = tag,
            searchQuery = query,
            isImporting = importing,
            statusMessage = msg,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LibraryUiState(),
    )

    init {
        viewModelScope.launch {
            repository.seedStarterDocumentsIfNeeded()
        }
    }

    fun selectTag(tag: DocumentTag?) {
        _selectedTag.value = tag
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun importDocx(uri: Uri, onImported: (Long) -> Unit) {
        viewModelScope.launch {
            _isImporting.value = true
            val result = repository.importFromUri(uri)
            _isImporting.value = false
            result.onSuccess { entity ->
                _statusMessage.value = "Đã mở ${entity.fileName} (${entity.formulaCount} công thức)"
                onImported(entity.id)
            }.onFailure { err ->
                _statusMessage.value = "Không thể mở tệp: ${err.message ?: "Định dạng không hỗ trợ"}"
            }
        }
    }

    fun createNewDocument(title: String, tag: DocumentTag, onCreated: (Long) -> Unit) {
        viewModelScope.launch {
            val result = repository.createBlankMathDocument(title, tag)
            result.onSuccess { entity ->
                onCreated(entity.id)
            }.onFailure { err ->
                _statusMessage.value = "Lỗi tạo tài liệu: ${err.message}"
            }
        }
    }

    fun updateTag(docId: Long, tag: DocumentTag) {
        viewModelScope.launch {
            repository.updateTag(docId, tag)
            _statusMessage.value = "Đã gắn nhãn: ${tag.displayName}"
        }
    }

    fun deleteDocument(entity: DocumentEntity) {
        viewModelScope.launch {
            repository.deleteDocument(entity)
            _statusMessage.value = "Đã xóa ${entity.fileName}"
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    class Factory(private val repository: DocumentRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LibraryViewModel(repository) as T
        }
    }
}
