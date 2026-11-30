package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.PostalRepository
import com.example.domain.model.PostalRecord
import com.example.domain.normalizer.PostalNormalizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DataManagementUiState(
    val records: List<PostalRecord> = emptyList(),
    val totalCount: Int = 0,
    val filterQuery: String = "",
    val statusMessage: String? = null
)

data class EditRecordUiState(
    val recordId: Long = -1L,
    val villageName: String = "",
    val deliveryPostOffice: String = "",
    val accountOffice: String = "",
    val district: String = "",
    val pinCode: String = "",
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val savedSuccessfully: Boolean = false
)

class DataManagementViewModel(
    private val repository: PostalRepository
) : ViewModel() {

    private val _filterQuery = MutableStateFlow("")
    private val _statusMessage = MutableStateFlow<String?>(null)

    private val _editState = MutableStateFlow(EditRecordUiState())
    val editState: StateFlow<EditRecordUiState> = _editState.asStateFlow()

    val uiState: StateFlow<DataManagementUiState> = combine(
        repository.allRecords,
        _filterQuery,
        _statusMessage
    ) { all, filter, status ->
        val trimmed = filter.trim().lowercase()
        val filtered = if (trimmed.isEmpty()) {
            all
        } else {
            all.filter { record ->
                record.villageName.lowercase().contains(trimmed) ||
                    record.deliveryPostOffice.lowercase().contains(trimmed) ||
                    record.accountOffice.lowercase().contains(trimmed) ||
                    record.district.lowercase().contains(trimmed) ||
                    record.pinCode.contains(trimmed)
            }
        }
        DataManagementUiState(
            records = filtered,
            totalCount = all.size,
            filterQuery = filter,
            statusMessage = status
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DataManagementUiState()
    )

    fun onFilterChanged(newFilter: String) {
        _filterQuery.value = newFilter
    }

    fun deleteRecord(record: PostalRecord) {
        viewModelScope.launch {
            repository.deleteRecord(record.id)
            _statusMessage.value = "Deleted \"${record.villageName.ifBlank { record.pinCode }}\"."
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun loadRecordForEdit(recordId: Long) {
        if (recordId <= 0L) {
            _editState.value = EditRecordUiState(recordId = -1L)
            return
        }
        viewModelScope.launch {
            _editState.value = EditRecordUiState(recordId = recordId, isLoading = true)
            val record = repository.getRecordById(recordId)
            if (record == null) {
                _editState.value = EditRecordUiState(
                    recordId = recordId,
                    isLoading = false,
                    errorMessage = "Record not found."
                )
            } else {
                _editState.value = EditRecordUiState(
                    recordId = record.id,
                    villageName = record.villageName,
                    deliveryPostOffice = record.deliveryPostOffice,
                    accountOffice = record.accountOffice,
                    district = record.district,
                    pinCode = record.pinCode,
                    isLoading = false
                )
            }
        }
    }

    fun updateEditFields(
        villageName: String? = null,
        deliveryPostOffice: String? = null,
        accountOffice: String? = null,
        district: String? = null,
        pinCode: String? = null
    ) {
        val current = _editState.value
        _editState.value = current.copy(
            villageName = villageName ?: current.villageName,
            deliveryPostOffice = deliveryPostOffice ?: current.deliveryPostOffice,
            accountOffice = accountOffice ?: current.accountOffice,
            district = district ?: current.district,
            pinCode = pinCode ?: current.pinCode,
            errorMessage = null
        )
    }

    fun saveEditedRecord() {
        val current = _editState.value
        val village = PostalNormalizer.cleanDisplayText(current.villageName)
        val deliveryPo = PostalNormalizer.cleanDisplayText(current.deliveryPostOffice)
        val accountOffice = PostalNormalizer.cleanDisplayText(current.accountOffice)
        val district = PostalNormalizer.cleanDisplayText(current.district)
        val pinCode = PostalNormalizer.normalizePinCode(current.pinCode)

        val validationError = when {
            village.isBlank() -> "Village Name is required."
            deliveryPo.isBlank() -> "Delivery Post Office is required."
            accountOffice.isBlank() -> "Account Office is required."
            district.isBlank() -> "District is required."
            pinCode.isBlank() -> "PIN Code is required."
            !PostalNormalizer.isValidPinCode(pinCode) -> "Please enter a valid 6-digit PIN Code (cannot start with 0)."
            else -> null
        }

        if (validationError != null) {
            _editState.value = current.copy(errorMessage = validationError)
            return
        }

        viewModelScope.launch {
            _editState.value = current.copy(isSaving = true, errorMessage = null)
            val record = PostalRecord(
                id = if (current.recordId > 0L) current.recordId else 0L,
                villageName = village,
                deliveryPostOffice = deliveryPo,
                accountOffice = accountOffice,
                district = district,
                pinCode = pinCode
            )
            repository.upsertRecord(record).fold(
                onSuccess = {
                    _statusMessage.value = if (current.recordId > 0L) "Record updated." else "Record added."
                    _editState.value = _editState.value.copy(isSaving = false, savedSuccessfully = true)
                },
                onFailure = { error ->
                    _editState.value = _editState.value.copy(
                        isSaving = false,
                        errorMessage = error.localizedMessage ?: "Failed to save record."
                    )
                }
            )
        }
    }
}
