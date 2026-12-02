package com.example.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.ui.screens.ListSearchScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SeparateListsScreen
import com.example.ui.viewmodel.BackupRestoreViewModel
import com.example.ui.viewmodel.DataManagementViewModel
import com.example.ui.viewmodel.ImportViewModel
import com.example.ui.viewmodel.ListSearchViewModel
import com.example.ui.viewmodel.SearchViewModel
import com.example.ui.viewmodel.SeparateListsViewModel
import com.example.ui.viewmodel.ThemeViewModel

@Composable
fun SortingHelperNavHost(
    viewModelFactory: ViewModelProvider.Factory,
    navController: NavHostController = rememberNavController(),
    themeViewModel: ThemeViewModel = viewModel(factory = viewModelFactory)
) {
    val searchViewModel: SearchViewModel = viewModel(factory = viewModelFactory)
    val importViewModel: ImportViewModel = viewModel(factory = viewModelFactory)
    val dataManagementViewModel: DataManagementViewModel = viewModel(factory = viewModelFactory)
    val backupRestoreViewModel: BackupRestoreViewModel = viewModel(factory = viewModelFactory)
    val separateListsViewModel: SeparateListsViewModel = viewModel(factory = viewModelFactory)
    val listSearchViewModel: ListSearchViewModel = viewModel(factory = viewModelFactory)

    NavHost(
        navController = navController,
        startDestination = Route.Home
    ) {
        composable<Route.Home> {
            val searchState by searchViewModel.uiState.collectAsStateWithLifecycle()
            val separateListsState by separateListsViewModel.uiState.collectAsStateWithLifecycle()
            val isDarkMode by themeViewModel.isDarkMode.collectAsStateWithLifecycle()
            HomeScreen(
                searchUiState = searchState,
                sortingLists = separateListsState.lists,
                isDarkMode = isDarkMode,
                onToggleTheme = themeViewModel::toggleTheme,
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
                onOpenSortingListSearch = { list ->
                    listSearchViewModel.clearQuery()
                    navController.navigate(Route.ListSearch(listId = list.id)) {
                        launchSingleTop = true
                    }
                },
                onOpenImportScreen = {
                    importViewModel.resetToIdle()
                    importViewModel.setPreselectedTargetListId(null)
                    navController.navigate(Route.Import(targetListId = null)) {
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

        composable<Route.SeparateLists> {
            val listsState by separateListsViewModel.uiState.collectAsStateWithLifecycle()
            SeparateListsScreen(
                uiState = listsState,
                onOpenListSearch = { list ->
                    listSearchViewModel.clearQuery()
                    navController.navigate(Route.ListSearch(listId = list.id)) {
                        launchSingleTop = true
                    }
                },
                onRenameList = separateListsViewModel::renameList,
                onUpdateListData = { list ->
                    importViewModel.resetToIdle()
                    importViewModel.setPreselectedTargetListId(list.id)
                    navController.navigate(Route.Import(targetListId = list.id)) {
                        launchSingleTop = true
                    }
                },
                onDeleteList = { list -> separateListsViewModel.deleteList(list.id, list.name) },
                onImportNewList = {
                    importViewModel.resetToIdle()
                    importViewModel.setPreselectedTargetListId(null)
                    navController.navigate(Route.Import(targetListId = null)) {
                        launchSingleTop = true
                    }
                },
                onClearStatusMessage = separateListsViewModel::clearStatusMessage,
                onClearErrorMessage = separateListsViewModel::clearErrorMessage,
                onNavigateBack = {
                    if (navController.currentDestination?.hasRoute<Route.SeparateLists>() == true) {
                        navController.popBackStack()
                    }
                }
            )
        }

        composable<Route.ListSearch> { backStackEntry ->
            val args = backStackEntry.toRoute<Route.ListSearch>()
            LaunchedEffect(args.listId) {
                listSearchViewModel.selectList(args.listId)
            }
            val listInfo by listSearchViewModel.listInfo.collectAsStateWithLifecycle()
            val searchState by listSearchViewModel.uiState.collectAsStateWithLifecycle()
            ListSearchScreen(
                listName = listInfo?.name ?: "List Search",
                searchUiState = searchState,
                onQueryChange = listSearchViewModel::onQueryChanged,
                onSearchSubmit = listSearchViewModel::refreshSearch,
                onClearQuery = listSearchViewModel::clearQuery,
                onStartVoiceSearch = listSearchViewModel::startVoiceRecognition,
                onStopVoiceSearch = listSearchViewModel::stopVoiceRecognition,
                onDismissVoiceOverlay = listSearchViewModel::dismissVoiceOverlay,
                onMicPermissionDenied = listSearchViewModel::onMicPermissionDenied,
                onDismissMicMessage = listSearchViewModel::dismissMicPermissionMessage,
                onRenameList = { newName ->
                    separateListsViewModel.renameList(args.listId, newName)
                },
                onUpdateListData = {
                    importViewModel.resetToIdle()
                    importViewModel.setPreselectedTargetListId(args.listId)
                    navController.navigate(Route.Import(targetListId = args.listId)) {
                        launchSingleTop = true
                    }
                },
                onDeleteList = {
                    val name = listInfo?.name ?: "Sorting List"
                    separateListsViewModel.deleteList(args.listId, name)
                    listSearchViewModel.dismissVoiceOverlay()
                    listSearchViewModel.clearQuery()
                    if (navController.currentDestination?.hasRoute<Route.ListSearch>() == true) {
                        navController.popBackStack()
                    }
                },
                onNavigateBack = {
                    listSearchViewModel.dismissVoiceOverlay()
                    listSearchViewModel.clearQuery()
                    if (navController.currentDestination?.hasRoute<Route.ListSearch>() == true) {
                        navController.popBackStack()
                    }
                }
            )
        }

        composable<Route.Import> { backStackEntry ->
            val args = backStackEntry.toRoute<Route.Import>()
            LaunchedEffect(args.targetListId) {
                importViewModel.setPreselectedTargetListId(args.targetListId)
            }
            val uiState by importViewModel.uiState.collectAsStateWithLifecycle()
            val ocrMode by importViewModel.ocrLanguageMode.collectAsStateWithLifecycle()
            val availableLists by importViewModel.availableLists.collectAsStateWithLifecycle()
            val targetListName = args.targetListId?.let { id ->
                availableLists.firstOrNull { it.id == id }?.name
            }
            ImportScreen(
                uiState = uiState,
                ocrLanguageMode = ocrMode,
                targetListName = targetListName,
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
            val availableLists by importViewModel.availableLists.collectAsStateWithLifecycle()
            val existingCount by importViewModel.existingDbCount.collectAsStateWithLifecycle()
            ImportPreviewScreen(
                uiState = uiState,
                availableLists = availableLists,
                existingDbCount = existingCount,
                onSetTargetMode = importViewModel::setTargetMode,
                onNewListNameChange = importViewModel::setNewListName,
                onSelectExistingList = importViewModel::selectExistingList,
                onToggleNeedsReviewFilter = importViewModel::toggleNeedsReviewFilter,
                onUpdateDraft = importViewModel::updateDraft,
                onDeleteDraft = importViewModel::deleteDraft,
                onSaveAsNewList = importViewModel::saveAsNewList,
                onReplaceExistingData = importViewModel::replaceExistingData,
                onMergeWithExistingData = importViewModel::mergeWithExistingData,
                onDoneToHome = {
                    importViewModel.resetToIdle()
                    navController.popBackStack(Route.Home, inclusive = false)
                },
                onOpenSearch = { savedListId ->
                    importViewModel.resetToIdle()
                    if (savedListId != null) {
                        listSearchViewModel.clearQuery()
                        navController.navigate(Route.ListSearch(listId = savedListId)) {
                            popUpTo(Route.Home) { inclusive = false }
                        }
                    } else {
                        navController.navigate(Route.Search(startVoice = false)) {
                            popUpTo(Route.Home) { inclusive = false }
                        }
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
            val lists by backupRestoreViewModel.sortingLists.collectAsStateWithLifecycle()
            val uiState by backupRestoreViewModel.uiState.collectAsStateWithLifecycle()
            BackupRestoreScreen(
                recordCount = count,
                sortingLists = lists,
                uiState = uiState,
                onSelectExportList = backupRestoreViewModel::selectExportList,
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
