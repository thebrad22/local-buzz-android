package com.localbuzz.app.feature.buzz.thread

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.localbuzz.app.core.navigation.BuzzRoutes
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.BuzzRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * `BuzzRoutes.Thread` — a root message plus its direct replies (BUZZ.md
 * §8a). Deliberately a one-shot load, not a live listener: a reply thread
 * is a bounded, secondary view, not the primary real-time surface (that's
 * the main channel screen, `BuzzViewModel`).
 */
@HiltViewModel
class BuzzThreadViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val buzzRepository: BuzzRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val route = savedStateHandle.toRoute<BuzzRoutes.Thread>()

    private val _uiState = MutableStateFlow(BuzzThreadUiState(myUid = authRepository.currentUser()?.uid))
    val uiState: StateFlow<BuzzThreadUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun retry() = load()

    fun onReplyTextChanged(text: String) {
        _uiState.update { it.copy(replyText = text.take(com.localbuzz.app.domain.model.BuzzMessage.MAX_TEXT_LENGTH)) }
    }

    fun sendReply() {
        val current = _uiState.value
        val uid = current.myUid ?: return
        if (!current.canSend) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSending = true) }
            val result = buzzRepository.sendMessage(route.channelId, uid, current.replyText.trim(), null, route.messageId)
            when (result) {
                is DomainResult.Success -> {
                    _uiState.update { it.copy(isSending = false, replyText = "") }
                    load()
                }
                is DomainResult.Failure -> _uiState.update { it.copy(isSending = false, errorMessage = "Couldn't send your reply. Try again.") }
            }
        }
    }

    private fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val rootResult = buzzRepository.getMessage(route.channelId, route.messageId)
            val repliesResult = buzzRepository.getReplies(route.channelId, route.messageId)
            if (rootResult is DomainResult.Success && repliesResult is DomainResult.Success) {
                _uiState.update { it.copy(isLoading = false, rootMessage = rootResult.value, replies = repliesResult.value) }
            } else {
                _uiState.update { it.copy(isLoading = false, errorMessage = "Couldn't load this thread.") }
            }
        }
    }
}
