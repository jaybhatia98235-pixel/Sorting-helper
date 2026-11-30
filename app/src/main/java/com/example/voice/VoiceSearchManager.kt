package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class VoiceLanguageOption(val label: String, val languageTag: String?) {
    AUTO("Auto (English / Hindi)", null),
    ENGLISH_INDIA("English (India)", "en-IN"),
    HINDI_INDIA("हिन्दी (Hindi)", "hi-IN")
}

sealed interface VoiceSearchState {
    data object Idle : VoiceSearchState
    data class Listening(val partialText: String = "", val rmsDb: Float = 0f) : VoiceSearchState
    data class Error(val message: String, val canRetry: Boolean = true) : VoiceSearchState
}

class VoiceSearchManager(private val context: Context) {

    private var speechRecognizer: SpeechRecognizer? = null
    private var retriedWithoutOfflinePreference = false
    private var activeLanguage: VoiceLanguageOption = VoiceLanguageOption.AUTO
    private var onFinalResultCallback: ((String) -> Unit)? = null

    private val _state = MutableStateFlow<VoiceSearchState>(VoiceSearchState.Idle)
    val state: StateFlow<VoiceSearchState> = _state.asStateFlow()

    private val _selectedLanguage = MutableStateFlow(VoiceLanguageOption.AUTO)
    val selectedLanguage: StateFlow<VoiceLanguageOption> = _selectedLanguage.asStateFlow()

    fun setLanguage(option: VoiceLanguageOption) {
        _selectedLanguage.value = option
        activeLanguage = option
    }

    fun isRecognitionAvailable(): Boolean {
        return SpeechRecognizer.isRecognitionAvailable(context)
    }

    fun startListening(
        languageOption: VoiceLanguageOption = _selectedLanguage.value,
        onRecognizedText: (String) -> Unit
    ) {
        activeLanguage = languageOption
        onFinalResultCallback = onRecognizedText
        retriedWithoutOfflinePreference = false

        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            _state.value = VoiceSearchState.Error(
                message = "Speech recognition service is not available on this device. You can still type your search query.",
                canRetry = false
            )
            return
        }

        beginRecognition(preferOffline = true)
    }

    private fun beginRecognition(preferOffline: Boolean) {
        try {
            destroyRecognizer()
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
            speechRecognizer = recognizer

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _state.value = VoiceSearchState.Listening()
                }

                override fun onBeginningOfSpeech() = Unit

                override fun onRmsChanged(rmsdB: Float) {
                    val current = _state.value
                    if (current is VoiceSearchState.Listening) {
                        _state.value = current.copy(rmsDb = rmsdB)
                    }
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit

                override fun onError(error: Int) {
                    // If offline speech pack is missing/unavailable, gracefully retry with system speech service
                    val canFallbackOnline = preferOffline && !retriedWithoutOfflinePreference && (
                        error == SpeechRecognizer.ERROR_NETWORK ||
                            error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT ||
                            error == SpeechRecognizer.ERROR_SERVER ||
                            error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                            error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE
                        )
                    if (canFallbackOnline) {
                        retriedWithoutOfflinePreference = true
                        beginRecognition(preferOffline = false)
                        return
                    }

                    val errorMsg = when (error) {
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                            "Microphone permission is required for voice search."
                        SpeechRecognizer.ERROR_NO_MATCH ->
                            "Didn't catch that. Tap retry and speak clearly (e.g., Indore, 452001, or इंदौर)."
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                            "No speech detected. Tap retry to speak again."
                        SpeechRecognizer.ERROR_AUDIO ->
                            "Microphone audio error. Please check if another app is using the mic."
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                            "Offline voice pack isn't installed for this language and no network is available. Typed search remains ready."
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                            "Voice recognizer is busy. Please try again in a moment."
                        else ->
                            "Voice recognition failed. Please retry or type in the search bar."
                    }
                    _state.value = VoiceSearchState.Error(message = errorMsg, canRetry = true)
                }

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val best = matches?.firstOrNull { it.isNotBlank() }?.trim()
                    if (best.isNullOrEmpty()) {
                        _state.value = VoiceSearchState.Error("No text was recognized. Please try again.")
                    } else {
                        _state.value = VoiceSearchState.Idle
                        onFinalResultCallback?.invoke(best)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull { it.isNotBlank() }
                        .orEmpty()
                    if (partial.isNotEmpty()) {
                        val current = _state.value
                        if (current is VoiceSearchState.Listening) {
                            _state.value = current.copy(partialText = partial)
                        }
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)

                val langTag = activeLanguage.languageTag ?: Locale.getDefault().toLanguageTag()
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, langTag)

                if (preferOffline) {
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                }
            }

            _state.value = VoiceSearchState.Listening()
            recognizer.startListening(intent)
        } catch (e: Exception) {
            _state.value = VoiceSearchState.Error(
                message = "Could not start voice search: ${e.localizedMessage ?: "unavailable"}",
                canRetry = true
            )
        }
    }

    fun stopListening() {
        try {
            speechRecognizer?.stopListening()
        } catch (_: Exception) {
        }
    }

    fun cancelAndDismiss() {
        destroyRecognizer()
        _state.value = VoiceSearchState.Idle
    }

    fun clearError() {
        if (_state.value is VoiceSearchState.Error) {
            _state.value = VoiceSearchState.Idle
        }
    }

    fun destroyRecognizer() {
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
    }
}
