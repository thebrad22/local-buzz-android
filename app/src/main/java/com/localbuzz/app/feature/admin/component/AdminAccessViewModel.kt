package com.localbuzz.app.feature.admin.component

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.domain.repository.AdminRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AdminAccessUiState(
    val isChecking: Boolean = true,
    val isAdmin: Boolean = false,
    val isModerator: Boolean = false,
)

/** Force-refreshes the ID token on every check — a claim change (grant or
 * revoke via `scripts/admin/assign-admin.ts`) must take effect the next
 * time this gate is checked, not only after a full re-login. */
@HiltViewModel
class AdminAccessViewModel @Inject constructor(
    private val adminRepository: AdminRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdminAccessUiState())
    val uiState: StateFlow<AdminAccessUiState> = _uiState

    fun checkAccess() {
        viewModelScope.launch {
            _uiState.update { it.copy(isChecking = true) }
            val isAdmin = adminRepository.isCurrentUserAdmin(forceRefresh = true)
            val isModerator = isAdmin || adminRepository.isCurrentUserModerator(forceRefresh = false)
            _uiState.update { AdminAccessUiState(isChecking = false, isAdmin = isAdmin, isModerator = isModerator) }
        }
    }
}
