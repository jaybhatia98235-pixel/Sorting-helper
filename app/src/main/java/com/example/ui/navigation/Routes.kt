package com.example.ui.navigation

import kotlinx.serialization.Serializable

sealed interface Route {
    @Serializable
    data object Home : Route

    @Serializable
    data class Search(val startVoice: Boolean = false) : Route

    @Serializable
    data class Import(val targetListId: Long? = null) : Route

    @Serializable
    data object ImportPreview : Route

    @Serializable
    data object SeparateLists : Route

    @Serializable
    data class ListSearch(val listId: Long) : Route

    @Serializable
    data object DataManagement : Route

    @Serializable
    data class EditRecord(val recordId: Long = -1L) : Route

    @Serializable
    data object BackupRestore : Route
}
