package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.PostalRepository
import com.example.domain.model.SortingList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SeparateListsUiState(
    val lists: List<SortingList> = emptyList(),
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class SeparateListsViewModel(
    private val repository: PostalRepository
) : ViewModel() {

    private val _statusMessage = MutableStateFlow<String?>(null)
    private val _errorMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<SeparateListsUiState> = combine(
        repository.sortingLists,
        _statusMessage,
        _errorMessage
    ) { lists, status, error ->
        SeparateListsUiState(
            lists = lists,
            statusMessage = status,
            errorMessage = error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SeparateListsUiState()
    )

    fun renameList(listId: Long, newName: String) {
        viewModelScope.launch {
            repository.renameSortingList(listId, newName).fold(
                onSuccess = {
                    _errorMessage.value = null
                    _statusMessage.value = "List renamed to \"${newName.trim()}\"."
                },
                onFailure = { error ->
                    _errorMessage.value = error.localizedMessage ?: "Unable to rename list."
                }
            )
        }
    }

    fun deleteList(listId: Long, listName: String) {
        viewModelScope.launch {
            repository.deleteSortingList(listId)
            _errorMessage.value = null
            _statusMessage.value = "Deleted \"$listName\"."
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun clearErrorMessage() {
        _errorMessage.value = null
    }
}
