package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.PostalRepository
import com.example.domain.model.SearchQuerySummary
import com.example.voice.VoiceLanguageOption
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
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val isSearching: Boolean = false,
    val totalRecordsInDb: Int = 0,
    val summary: SearchQuerySummary? = null,
    val voiceState: VoiceSearchState = VoiceSearchState.Idle,
    val voiceLanguage: VoiceLanguageOption = VoiceLanguageOption.AUTO,
    val micPermissionMessage: String? = null
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SearchViewModel(
    private val repository: PostalRepository,
    private val voiceSearchManager: VoiceSearchManager
) : ViewModel() {

    private val _query = MutableStateFlow("")
    private val _isSearching = MutableStateFlow(false)
    private val _summary = MutableStateFlow<SearchQuerySummary?>(null)
    private val _micPermissionMessage = MutableStateFlow<String?>(null)
    private val _immediateTrigger = MutableStateFlow(0L)

    val totalRecordCount: StateFlow<Int> = repository.recordCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val searchCoreFlow = combine(
        _query,
        _isSearching,
        totalRecordCount,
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
        voiceSearchManager.selectedLanguage,
        _micPermissionMessage
    ) { core, voiceState, voiceLang, micMsg ->
        core.copy(
            voiceState = voiceState,
            voiceLanguage = voiceLang,
            micPermissionMessage = micMsg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SearchUiState()
    )

    init {
        // Debounced live search for typed input; refreshes when DB count changes too
        viewModelScope.launch {
            combine(
                _query.debounce(180L),
                totalRecordCount,
                _immediateTrigger
            ) { q, _, _ -> q }
                .distinctUntilChanged { old, new -> old == new && _summary.value != null }
                .mapLatest { q ->
                    if (q.isBlank()) {
                        _isSearching.value = false
                        null
                    } else {
                        _isSearching.value = true
                        val result = repository.search(q)
                        _isSearching.value = false
                        result
                    }
                }
                .collect { summary ->
                    _summary.value = summary
                }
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
        if (newQuery.isBlank()) {
            _summary.value = null
            return
        }
        viewModelScope.launch {
            _isSearching.value = true
            _summary.value = repository.search(newQuery)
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

    fun setVoiceLanguage(option: VoiceLanguageOption) {
        voiceSearchManager.setLanguage(option)
    }

    fun startVoiceRecognition() {
        _micPermissionMessage.value = null
        voiceSearchManager.startListening { recognizedText ->
            // Put recognized text directly into the Universal Search Bar and run same search engine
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
            "Microphone permission is disabled in system settings. Enable it to use Voice Search, or continue typing above."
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
