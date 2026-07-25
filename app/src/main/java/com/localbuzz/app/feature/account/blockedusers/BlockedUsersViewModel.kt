package com.localbuzz.app.feature.account.blockedusers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.BlockRepository
import com.localbuzz.app.domain.repository.PublicProfileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class BlockedUsersViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val blockRepository: BlockRepository,
    private val publicProfileRepository: PublicProfileRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(BlockedUsersUiState())
    val uiState: StateFlow<BlockedUsersUiState> = _uiState.asStateFlow()

    private val uid: String? = authRepository.currentUser()?.uid

    init {
        val currentUid = uid
        if (currentUid == null) {
            _uiState.update { it.copy(isLoading = false, errorMessage = "Not signed in.") }
        } else {
            viewModelScope.launch {
                blockRepository.observeBlockedUsers(currentUid).collectLatest { result ->
                    when (result) {
                        is DomainResult.Success -> resolveBlockedUsers(result.value)
                        is DomainResult.Failure -> _uiState.update { it.copy(isLoading = false, errorMessage = "Couldn't load blocked users.") }
                    }
                }
            }
        }
    }

    private suspend fun resolveBlockedUsers(blocks: List<com.localbuzz.app.domain.model.Block>) {
        val resolved = coroutineScope {
            blocks.map { block ->
                async {
                    when (val profile = publicProfileRepository.getPublicProfile(block.blockedUid)) {
                        is DomainResult.Success -> BlockedUserUi(
                            blockedUid = block.blockedUid,
                            displayName = profile.value.displayName?.takeIf { it.isNotBlank() } ?: "LocalBuzz member",
                            photoUrl = profile.value.photoUrl,
                            approximateAreaLabel = profile.value.approximateAreaLabel,
                            blockedAt = block.createdAt,
                        )
                        is DomainResult.Failure -> BlockedUserUi(
                            blockedUid = block.blockedUid,
                            displayName = "Unavailable user",
                            photoUrl = null,
                            approximateAreaLabel = null,
                            blockedAt = block.createdAt,
                            isUnresolvable = true,
                        )
                    }
                }
            }.map { it.await() }
        }
        _uiState.update { it.copy(isLoading = false, blockedUsers = resolved, errorMessage = null) }
    }

    fun onAction(action: BlockedUsersUiAction) {
        when (action) {
            is BlockedUsersUiAction.UnblockRequested -> _uiState.update { it.copy(pendingUnblockUid = action.blockedUid) }
            BlockedUsersUiAction.UnblockDismissed -> _uiState.update { it.copy(pendingUnblockUid = null) }
            BlockedUsersUiAction.UnblockConfirmed -> unblock()
            BlockedUsersUiAction.ErrorShown -> _uiState.update { it.copy(errorMessage = null) }
        }
    }

    private fun unblock() {
        val currentUid = uid ?: return
        val target = _uiState.value.pendingUnblockUid ?: return
        _uiState.update { it.copy(pendingUnblockUid = null) }
        viewModelScope.launch {
            val result = blockRepository.unblockUser(currentUid, target)
            if (result is DomainResult.Failure) {
                _uiState.update { it.copy(errorMessage = "Couldn't unblock — try again.") }
            }
        }
    }
}
