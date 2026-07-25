package com.localbuzz.app.feature.admin.config

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.core.config.AppConfigContract
import com.localbuzz.app.core.config.AppConfigRepository
import com.localbuzz.app.core.config.AppConfigSnapshot
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.repository.AdminRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ConfigUiState(
    val snapshot: AppConfigSnapshot? = null,
    val isSubmitting: Boolean = false,
    val resultMessage: String? = null,
    val errorMessage: String? = null,
)

/**
 * Displays the current effective Remote Config values (read locally, same
 * as any other client — this screen doesn't need its own callable for
 * that) and lets an admin toggle maintenance mode, the one config write
 * this chunk exposes a dedicated affordance for (`updateAppConfig`).
 * Editing every other key one-by-one isn't built here — that's better
 * suited to the Firebase Console's own Remote Config UI, which already
 * exists and is safer for arbitrary edits than a bespoke mobile form.
 */
@HiltViewModel
class ConfigViewModel @Inject constructor(
    private val appConfigRepository: AppConfigRepository,
    private val adminRepository: AdminRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ConfigUiState(snapshot = appConfigRepository.currentValues()))
    val uiState: StateFlow<ConfigUiState> = _uiState

    fun refresh() {
        viewModelScope.launch {
            appConfigRepository.refresh()
            _uiState.update { it.copy(snapshot = appConfigRepository.currentValues()) }
        }
    }

    fun setMaintenanceEnabled(enabled: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, resultMessage = null, errorMessage = null) }
            val result = adminRepository.updateAppConfig(mapOf(AppConfigContract.KEY_MAINTENANCE_ENABLED to enabled))
            when (result) {
                is DomainResult.Success -> _uiState.update {
                    it.copy(isSubmitting = false, resultMessage = "Maintenance mode ${if (enabled) "enabled" else "disabled"}.")
                }
                is DomainResult.Failure -> _uiState.update {
                    it.copy(isSubmitting = false, errorMessage = "Couldn't update configuration — it may not be deployed in this environment yet.")
                }
            }
        }
    }
}
