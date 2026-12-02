package com.example.di

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.data.importexport.BackupRestoreManager
import com.example.data.importexport.ExcelImportProcessor
import com.example.data.importexport.PdfImportProcessor
import com.example.data.local.SortingDatabase
import com.example.data.preferences.ThemePreferencesRepository
import com.example.data.repository.PostalRepository
import com.example.domain.search.UniversalSearchEngine
import com.example.ui.viewmodel.BackupRestoreViewModel
import com.example.ui.viewmodel.DataManagementViewModel
import com.example.ui.viewmodel.ImportViewModel
import com.example.ui.viewmodel.ListSearchViewModel
import com.example.ui.viewmodel.SearchViewModel
import com.example.ui.viewmodel.SeparateListsViewModel
import com.example.ui.viewmodel.ThemeViewModel
import com.example.voice.VoiceSearchManager

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: SortingDatabase by lazy {
        SortingDatabase.create(appContext)
    }

    val themePreferencesRepository: ThemePreferencesRepository by lazy {
        ThemePreferencesRepository(appContext)
    }

    val searchEngine: UniversalSearchEngine by lazy {
        UniversalSearchEngine(database.postalRecordDao())
    }

    val repository: PostalRepository by lazy {
        PostalRepository(database.postalRecordDao(), database.sortingListDao(), searchEngine)
    }

    val pdfImportProcessor: PdfImportProcessor by lazy {
        PdfImportProcessor(appContext)
    }

    val excelImportProcessor: ExcelImportProcessor by lazy {
        ExcelImportProcessor(appContext)
    }

    val backupRestoreManager: BackupRestoreManager by lazy {
        BackupRestoreManager(appContext)
    }

    fun createVoiceSearchManager(): VoiceSearchManager = VoiceSearchManager(appContext)

    val viewModelFactory: ViewModelProvider.Factory by lazy {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return when {
                    modelClass.isAssignableFrom(SearchViewModel::class.java) ->
                        SearchViewModel(repository, createVoiceSearchManager()) as T
                    modelClass.isAssignableFrom(ListSearchViewModel::class.java) ->
                        ListSearchViewModel(repository, createVoiceSearchManager()) as T
                    modelClass.isAssignableFrom(SeparateListsViewModel::class.java) ->
                        SeparateListsViewModel(repository) as T
                    modelClass.isAssignableFrom(ImportViewModel::class.java) ->
                        ImportViewModel(appContext, repository, pdfImportProcessor, excelProcessor = excelImportProcessor) as T
                    modelClass.isAssignableFrom(DataManagementViewModel::class.java) ->
                        DataManagementViewModel(repository) as T
                    modelClass.isAssignableFrom(BackupRestoreViewModel::class.java) ->
                        BackupRestoreViewModel(appContext, repository, backupRestoreManager) as T
                    modelClass.isAssignableFrom(ThemeViewModel::class.java) ->
                        ThemeViewModel(themePreferencesRepository) as T
                    else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
                }
            }
        }
    }
}
