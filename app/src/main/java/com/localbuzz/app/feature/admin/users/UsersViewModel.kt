package com.localbuzz.app.feature.admin.users

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.UserAccount
import com.localbuzz.app.domain.repository.AdminRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UsersUiState(
    val isLoading: Boolean = true,
    val suspendedUsers: List<UserAccount> = emptyList(),
    val lookupUid: String = "",
    val lookupResult: UserAccount? = null,
    val lookupError: String? = null,
    val errorMessage: String? = null,
)

/** Shows the currently suspended users (a bounded, realistically small
 * list) plus a UID lookup box — there is no "list all users" admin action
 * in this chunk (per the brief's "do not expose individual user behavior"
 * guidance, and because an unbounded full user directory isn't a
 * privacy-safe admin surface without dedicated search infrastructure this
 * chunk doesn't build). */
@HiltViewModel
class UsersViewModel @Inject constructor(
    private val adminRepository: AdminRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(UsersUiState())
    val uiState: StateFlow<UsersUiState> = _uiState

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val result = adminRepository.listSuspendedUsers()) {
                is DomainResult.Success -> _uiState.update { it.copy(isLoading = false, suspendedUsers = result.value) }
                is DomainResult.Failure -> _uiState.update { it.copy(isLoading = false, errorMessage = "Couldn't load suspended users.") }
            }
        }
    }

    fun onLookupUidChanged(value: String) {
        _uiState.update { it.copy(lookupUid = value, lookupError = null) }
    }

    fun lookupUser(onFound: (String) -> Unit) {
        val uid = _uiState.value.lookupUid.trim()
        if (uid.isEmpty()) return
        viewModelScope.launch {
            when (val result = adminRepository.getUser(uid)) {
                is DomainResult.Success -> onFound(uid)
                is DomainResult.Failure -> _uiState.update { it.copy(lookupError = "No user found with that UID.") }
            }
        }
    }
}
