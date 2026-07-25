package com.localbuzz.app.feature.buzz.report

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localbuzz.app.core.designsystem.component.LocalBuzzTopBar
import com.localbuzz.app.feature.buzz.BuzzReportReasons
import com.localbuzz.app.feature.details.component.ReportContentSheet

@Composable
fun BuzzReportScreen(onNavigateBack: () -> Unit, viewModel: BuzzReportViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    Scaffold(topBar = { LocalBuzzTopBar(title = "Report message", onNavigateBack = onNavigateBack) }) { padding ->
        ReportContentSheet(
            state = uiState,
            onReasonSelected = viewModel::onReasonSelected,
            onDetailsChanged = viewModel::onDetailsChanged,
            onSubmit = viewModel::onSubmit,
            modifier = Modifier.padding(padding),
            reasons = BuzzReportReasons.ALL,
        )
    }
}
