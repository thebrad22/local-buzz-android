package com.localbuzz.app.feature.account.export

import com.localbuzz.app.domain.model.DataExportRequest

data class DataExportUiState(
    val isLoading: Boolean = true,
    val isRequesting: Boolean = false,
    val pendingDeleteRequestId: String? = null,
    val requests: List<DataExportRequest> = emptyList(),
    val requestIdResolvingDownload: String? = null,
    val downloadUrlToOpen: String? = null,
    val errorMessage: String? = null,
) {
    val latestRequest: DataExportRequest? get() = requests.firstOrNull()
}

sealed interface DataExportUiAction {
    data object RequestExport : DataExportUiAction
    data class DownloadRequested(val requestId: String) : DataExportUiAction
    data object DownloadUrlOpened : DataExportUiAction
    data class DeleteRequested(val requestId: String) : DataExportUiAction
    data object DeleteConfirmed : DataExportUiAction
    data object DeleteDismissed : DataExportUiAction
    data object ErrorShown : DataExportUiAction
}
