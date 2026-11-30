package com.example.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.domain.model.BackupFormat
import com.example.ui.screens.BackupRestoreScreen
import com.example.ui.screens.DataManagementScreen
import com.example.ui.screens.EditRecordScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ImportPreviewScreen
import com.example.ui.screens.ImportScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.viewmodel.BackupRestoreViewModel
import com.example.ui.viewmodel.DataManagementViewModel
import com.example.ui.viewmodel.ImportViewModel
import com.example.ui.viewmodel.SearchViewModel

@Composable
fun SortingHelperNavHost(
    viewModelFactory: ViewModelProvider.Factory,
    navController: NavHostController = rememberNavController()
) {
    val searchViewModel: SearchViewModel = viewModel(factory = viewModelFactory)
    val importViewModel: ImportViewModel = viewModel(factory = viewModelFactory)
    val dataManagementViewModel: DataManagementViewModel = viewModel(factory = viewModelFactory)
    val backupRestoreViewModel: BackupRestoreViewModel = viewModel(factory = viewModelFactory)

    NavHost(
        navController = navController,
        startDestination = Route.Home
    ) {
        composable<Route.Home> {
            val searchState by searchViewModel.uiState.collectAsStateWithLifecycle()
            HomeScreen(
                searchUiState = searchState,
                onQueryChange = searchViewModel::onQueryChanged,
                onClearQuery = searchViewModel::clearQuery,
                onStartVoiceSearch = searchViewModel::startVoiceRecognition,
                onStopVoiceSearch = searchViewModel::stopVoiceRecognition,
                onDismissVoiceOverlay = searchViewModel::dismissVoiceOverlay,
                onMicPermissionDenied = searchViewModel::onMicPermissionDenied,
                onDismissMicMessage = searchViewModel::dismissMicPermissionMessage,
                onOpenSearchScreen = {
                    navController.navigate(Route.Search(startVoice = false)) {
                        launchSingleTop = true
                    }
                },
                onOpenImportScreen = {
                    importViewModel.resetToIdle()
                    navController.navigate(Route.Import) {
                        launchSingleTop = true
                    }
                },
                onOpenManageDataScreen = {
                    navController.navigate(Route.DataManagement) {
                        launchSingleTop = true
                    }
                },
                onOpenBackupRestoreScreen = {
                    navController.navigate(Route.BackupRestore) {
                        launchSingleTop = true
                    }
                },
                onAddRecordManually = {
                    navController.navigate(Route.EditRecord(recordId = -1L)) {
                        launchSingleTop = true
                    }
                }
            )
        }

        composable<Route.Search> { backStackEntry ->
            val args = backStackEntry.toRoute<Route.Search>()
            val searchState by searchViewModel.uiState.collectAsStateWithLifecycle()
            SearchScreen(
                searchUiState = searchState,
                startVoiceOnEntry = args.startVoice,
                onQueryChange = searchViewModel::onQueryChanged,
                onSearchSubmit = searchViewModel::refreshSearch,
                onClearQuery = searchViewModel::clearQuery,
                onStartVoiceSearch = searchViewModel::startVoiceRecognition,
                onStopVoiceSearch = searchViewModel::stopVoiceRecognition,
                onDismissVoiceOverlay = searchViewModel::dismissVoiceOverlay,
                onMicPermissionDenied = searchViewModel::onMicPermissionDenied,
                onDismissMicMessage = searchViewModel::dismissMicPermissionMessage,
                onNavigateBack = {
                    searchViewModel.dismissVoiceOverlay()
                    searchViewModel.clearQuery()
                    if (navController.currentDestination?.hasRoute<Route.Search>() == true) {
                        navController.popBackStack(Route.Home, inclusive = false)
                    }
                }
            )
        }

        composable<Route.Import> {
            val uiState by importViewModel.uiState.collectAsStateWithLifecycle()
            val ocrMode by importViewModel.ocrLanguageMode.collectAsStateWithLifecycle()
            ImportScreen(
                uiState = uiState,
                ocrLanguageMode = ocrMode,
                onSelectOcrLanguage = importViewModel::setOcrLanguageMode,
                onFileSelected = importViewModel::processSelectedFile,
                onCancelImport = importViewModel::cancelActiveImport,
                onDismissError = importViewModel::resetToIdle,
                onNavigateToPreview = {
                    navController.navigate(Route.ImportPreview) {
                        launchSingleTop = true
                    }
                },
                onNavigateBack = {
                    importViewModel.cancelActiveImport()
                    navController.popBackStack()
                }
            )
        }

        composable<Route.ImportPreview> {
            val uiState by importViewModel.uiState.collectAsStateWithLifecycle()
            val existingCount by importViewModel.existingDbCount.collectAsStateWithLifecycle()
            ImportPreviewScreen(
                uiState = uiState,
                existingDbCount = existingCount,
                onToggleNeedsReviewFilter = importViewModel::toggleNeedsReviewFilter,
                onUpdateDraft = importViewModel::updateDraft,
                onDeleteDraft = importViewModel::deleteDraft,
                onReplaceExistingData = importViewModel::replaceExistingData,
                onMergeWithExistingData = importViewModel::mergeWithExistingData,
                onDoneToHome = {
                    importViewModel.resetToIdle()
                    navController.popBackStack(Route.Home, inclusive = false)
                },
                onOpenSearch = {
                    importViewModel.resetToIdle()
                    navController.navigate(Route.Search(startVoice = false)) {
                        popUpTo(Route.Home) { inclusive = false }
                    }
                },
                onNavigateBack = {
                    importViewModel.resetToIdle()
                    navController.popBackStack()
                }
            )
        }

        composable<Route.DataManagement> {
            val uiState by dataManagementViewModel.uiState.collectAsStateWithLifecycle()
            DataManagementScreen(
                uiState = uiState,
                onFilterChange = dataManagementViewModel::onFilterChanged,
                onAddRecord = { navController.navigate(Route.EditRecord(recordId = -1L)) },
                onEditRecord = { id -> navController.navigate(Route.EditRecord(recordId = id)) },
                onConfirmDeleteRecord = dataManagementViewModel::deleteRecord,
                onClearStatusMessage = dataManagementViewModel::clearStatusMessage,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable<Route.EditRecord> { backStackEntry ->
            val args = backStackEntry.toRoute<Route.EditRecord>()
            val editState by dataManagementViewModel.editState.collectAsStateWithLifecycle()
            EditRecordScreen(
                recordId = args.recordId,
                editState = editState,
                onLoadRecord = dataManagementViewModel::loadRecordForEdit,
                onFieldsChange = dataManagementViewModel::updateEditFields,
                onSave = dataManagementViewModel::saveEditedRecord,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable<Route.BackupRestore> {
            val count by backupRestoreViewModel.recordCount.collectAsStateWithLifecycle()
            val uiState by backupRestoreViewModel.uiState.collectAsStateWithLifecycle()
            BackupRestoreScreen(
                recordCount = count,
                uiState = uiState,
                onExportJson = { uri -> backupRestoreViewModel.exportBackup(uri, BackupFormat.JSON) },
                onExportCsv = { uri -> backupRestoreViewModel.exportBackup(uri, BackupFormat.CSV) },
                onSelectRestoreFile = backupRestoreViewModel::inspectRestoreUri,
                onConfirmRestoreMerge = backupRestoreViewModel::confirmRestoreMerge,
                onConfirmRestoreReplace = backupRestoreViewModel::confirmRestoreReplace,
                onDismissRestorePreview = backupRestoreViewModel::dismissRestorePreview,
                onClearStatusMessage = backupRestoreViewModel::clearStatusMessage,
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }
}
