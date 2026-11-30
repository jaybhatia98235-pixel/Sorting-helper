package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.PostalRepository
import com.example.domain.model.SearchQuerySummary
import com.example.domain.model.SortingList
import com.example.voice.VoiceSearchManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class ListSearchViewModel(
    private val repository: PostalRepository,
    private val voiceSearchManager: VoiceSearchManager
) : ViewModel() {

    private val _selectedListId = MutableStateFlow<Long?>(null)
    val listInfo: StateFlow<SortingList?> = combine(
        _selectedListId,
        repository.sortingLists
    ) { listId, lists ->
        if (listId == null) null else lists.firstOrNull { it.id == listId }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _query = MutableStateFlow("")
    private val _isSearching = MutableStateFlow(false)
    private val _summary = MutableStateFlow<SearchQuerySummary?>(null)
    private val _micPermissionMessage = MutableStateFlow<String?>(null)
    private val _immediateTrigger = MutableStateFlow(0L)

    private val listRecordCount: StateFlow<Int> = _selectedListId
        .flatMapLatest { listId ->
            if (listId == null) flowOf(0) else repository.observeRecordCountByList(listId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val searchCoreFlow = combine(
        _query,
        _isSearching,
        listRecordCount,
        _summary
    ) { query, isSearching, total, summary ->
        SearchUiState(
            query = query,
            isSearching = isSearching,
            totalRecordsInDb = total,
            summary = summary
        )
    }

    val uiState: StateFlow<SearchUiState> = combine(
        searchCoreFlow,
        voiceSearchManager.state,
        _micPermissionMessage
    ) { core, voiceState, micMsg ->
        core.copy(
            voiceState = voiceState,
            micPermissionMessage = micMsg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SearchUiState()
    )

    init {
        viewModelScope.launch {
            combine(
                _selectedListId,
                _query.debounce(180L),
                listRecordCount,
                _immediateTrigger
            ) { listId, q, _, _ -> listId to q }
                .distinctUntilChanged { old, new -> old == new && _summary.value != null }
                .mapLatest { (listId, q) ->
                    if (listId == null || q.isBlank()) {
                        _isSearching.value = false
                        null
                    } else {
                        _isSearching.value = true
                        val result = repository.search(q, listId = listId)
                        _isSearching.value = false
                        result
                    }
                }
                .collect { summary ->
                    _summary.value = summary
                }
        }
    }

    fun selectList(listId: Long) {
        if (_selectedListId.value != listId) {
            _selectedListId.value = listId
            _query.value = ""
            _summary.value = null
            _isSearching.value = false
            _micPermissionMessage.value = null
        }
    }

    fun onQueryChanged(newQuery: String) {
        _query.value = newQuery
        if (newQuery.isBlank()) {
            _summary.value = null
            _isSearching.value = false
        }
    }

    fun clearQuery() {
        _query.value = ""
        _summary.value = null
        _isSearching.value = false
    }

    fun runImmediateSearch(newQuery: String) {
        _query.value = newQuery
        val listId = _selectedListId.value
        if (listId == null || newQuery.isBlank()) {
            _summary.value = null
            return
        }
        viewModelScope.launch {
            _isSearching.value = true
            _summary.value = repository.search(newQuery, listId = listId)
            _isSearching.value = false
        }
    }

    fun refreshSearch() {
        val current = _query.value
        if (current.isNotBlank()) {
            _immediateTrigger.value = System.currentTimeMillis()
            runImmediateSearch(current)
        }
    }

    fun startVoiceRecognition() {
        _micPermissionMessage.value = null
        voiceSearchManager.startListening { recognizedText ->
            runImmediateSearch(recognizedText)
        }
    }

    fun stopVoiceRecognition() {
        voiceSearchManager.stopListening()
    }

    fun dismissVoiceOverlay() {
        voiceSearchManager.cancelAndDismiss()
    }

    fun onMicPermissionDenied(permanentlyDenied: Boolean) {
        _micPermissionMessage.value = if (permanentlyDenied) {
            "Microphone permission is disabled in system settings. Enable it to use Voice Search, or type in the search bar."
        } else {
            "Microphone permission is needed to use Voice Search. You can still type your query in the search bar."
        }
    }

    fun dismissMicPermissionMessage() {
        _micPermissionMessage.value = null
    }

    override fun onCleared() {
        super.onCleared()
        voiceSearchManager.destroyRecognizer()
    }
}
