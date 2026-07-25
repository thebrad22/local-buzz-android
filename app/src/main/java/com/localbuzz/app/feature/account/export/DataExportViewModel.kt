package com.localbuzz.app.feature.account.export

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.DataExportRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DataExportViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val dataExportRepository: DataExportRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DataExportUiState())
    val uiState: StateFlow<DataExportUiState> = _uiState.asStateFlow()

    private val uid: String? = authRepository.currentUser()?.uid

    init {
        val currentUid = uid
        if (currentUid == null) {
            _uiState.update { it.copy(isLoading = false, errorMessage = "Not signed in.") }
        } else {
            viewModelScope.launch {
                dataExportRepository.observeExportRequests(currentUid).collectLatest { result ->
                    when (result) {
                        is DomainResult.Success -> _uiState.update { it.copy(isLoading = false, requests = result.value, errorMessage = null) }
                        is DomainResult.Failure -> _uiState.update { it.copy(isLoading = false, errorMessage = "Couldn't load your export history.") }
                    }
                }
            }
        }
    }

    fun onAction(action: DataExportUiAction) {
        when (action) {
            DataExportUiAction.RequestExport -> requestExport()
            is DataExportUiAction.DownloadRequested -> resolveDownloadUrl(action.requestId)
            DataExportUiAction.DownloadUrlOpened -> _uiState.update { it.copy(downloadUrlToOpen = null) }
            is DataExportUiAction.DeleteRequested -> _uiState.update { it.copy(pendingDeleteRequestId = action.requestId) }
            DataExportUiAction.DeleteDismissed -> _uiState.update { it.copy(pendingDeleteRequestId = null) }
            DataExportUiAction.DeleteConfirmed -> deleteExport()
            DataExportUiAction.ErrorShown -> _uiState.update { it.copy(errorMessage = null) }
        }
    }

    private fun resolveDownloadUrl(requestId: String) {
        _uiState.update { it.copy(requestIdResolvingDownload = requestId) }
        viewModelScope.launch {
            when (val result = dataExportRepository.getDownloadUrl(requestId)) {
                is DomainResult.Success -> _uiState.update { it.copy(requestIdResolvingDownload = null, downloadUrlToOpen = result.value) }
                is DomainResult.Failure -> _uiState.update { it.copy(requestIdResolvingDownload = null, errorMessage = "Couldn't generate a download link.") }
            }
        }
    }

    private fun requestExport() {
        val currentUid = uid ?: return
        _uiState.update { it.copy(isRequesting = true) }
        viewModelScope.launch {
            val result = dataExportRepository.requestExport(currentUid)
            _uiState.update {
                it.copy(
                    isRequesting = false,
                    errorMessage = if (result is DomainResult.Failure) "Couldn't request an export — try again." else null,
                )
            }
        }
    }

    private fun deleteExport() {
        val requestId = _uiState.value.pendingDeleteRequestId ?: return
        _uiState.update { it.copy(pendingDeleteRequestId = null) }
        viewModelScope.launch {
            val result = dataExportRepository.deleteExportRecord(requestId)
            if (result is DomainResult.Failure) {
                _uiState.update { it.copy(errorMessage = "Couldn't delete this export — try again.") }
            }
        }
    }
}
