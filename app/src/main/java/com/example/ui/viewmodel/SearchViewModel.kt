package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.PostalRepository
import com.example.domain.model.SearchQuerySummary
import com.example.voice.VoiceSearchManager
import com.example.voice.VoiceSearchState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val isSearching: Boolean = false,
    val totalRecordsInDb: Int = 0,
    val summary: SearchQuerySummary? = null,
    val searchRevision: Long = 0L,
    val voiceState: VoiceSearchState = VoiceSearchState.Idle,
    val micPermissionMessage: String? = null
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SearchViewModel(
    private val repository: PostalRepository,
    private val voiceSearchManager: VoiceSearchManager
) : ViewModel() {

    private val _query = MutableStateFlow("")
    private val _immediateTrigger = MutableStateFlow(0L)

    val totalRecordCount: StateFlow<Int> = repository.recordCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            totalRecordCount.collect { total ->
                _uiState.update { it.copy(totalRecordsInDb = total) }
            }
        }

        viewModelScope.launch {
            voiceSearchManager.state.collect { voiceState ->
                _uiState.update { it.copy(voiceState = voiceState) }
            }
        }

        // Debounced live search for typed input; refreshes when DB count changes too
        viewModelScope.launch {
            combine(
                _query.debounce(180L),
                totalRecordCount,
                _immediateTrigger
            ) { q, _, _ -> q }
                .distinctUntilChanged { old, new -> old == new && _uiState.value.summary != null }
                .mapLatest { q ->
                    if (q.isBlank()) {
                        _uiState.update { it.copy(isSearching = false) }
                        null
                    } else {
                        _uiState.update { it.copy(isSearching = true) }
                        val result = repository.search(q)
                        _uiState.update { it.copy(isSearching = false) }
                        result
                    }
                }
                .collect { summary ->
                    _uiState.update { state ->
                        if (state.query.isBlank()) {
                            state.copy(summary = null, isSearching = false)
                        } else {
                            state.copy(
                                summary = summary,
                                searchRevision = state.searchRevision + 1L
                            )
                        }
                    }
                }
        }
    }

    fun onQueryChanged(newQuery: String) {
        _query.value = newQuery
        _uiState.update { state ->
            if (newQuery.isBlank()) {
                state.copy(query = newQuery, summary = null, isSearching = false)
            } else {
                state.copy(query = newQuery)
            }
        }
    }

    fun clearQuery() {
        _query.value = ""
        _uiState.update { it.copy(query = "", summary = null, isSearching = false) }
    }

    fun runImmediateSearch(newQuery: String) {
        _query.value = newQuery
        if (newQuery.isBlank()) {
            _uiState.update { it.copy(query = newQuery, summary = null, isSearching = false) }
            return
        }
        _uiState.update { it.copy(query = newQuery, isSearching = true) }
        viewModelScope.launch {
            val result = repository.search(newQuery)
            _uiState.update { state ->
                if (state.query == newQuery) {
                    state.copy(
                        summary = result,
                        isSearching = false,
                        searchRevision = state.searchRevision + 1L
                    )
                } else {
                    state.copy(isSearching = false)
                }
            }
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
        _uiState.update { it.copy(micPermissionMessage = null) }
        voiceSearchManager.startListening { recognizedText ->
            // Populate the Universal Search Bar with recognized text so users can review/edit and search via the existing engine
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
        val msg = if (permanentlyDenied) {
            "Microphone permission is disabled in system settings. Enable it to use Voice Search, or type in the search bar."
        } else {
            "Microphone permission is needed to use Voice Search. You can still type your query in the search bar."
        }
        _uiState.update { it.copy(micPermissionMessage = msg) }
    }

    fun dismissMicPermissionMessage() {
        _uiState.update { it.copy(micPermissionMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        voiceSearchManager.destroyRecognizer()
    }
}
