package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.preferences.ThemePreferencesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ThemeViewModel(
    private val themePreferencesRepository: ThemePreferencesRepository,
    initialDarkMode: Boolean = false
) : ViewModel() {

    private val _isDarkMode = MutableStateFlow(initialDarkMode)
    val isDarkMode: StateFlow<Boolean> = _isDarkMode.asStateFlow()

    init {
        viewModelScope.launch {
            themePreferencesRepository.isDarkMode.collect { persisted ->
                _isDarkMode.value = persisted
            }
        }
    }

    fun toggleTheme() {
        val next = !_isDarkMode.value
        _isDarkMode.value = next
        viewModelScope.launch {
            themePreferencesRepository.setDarkMode(next)
        }
    }

    fun setDarkMode(enabled: Boolean) {
        _isDarkMode.value = enabled
        viewModelScope.launch {
            themePreferencesRepository.setDarkMode(enabled)
        }
    }
}
