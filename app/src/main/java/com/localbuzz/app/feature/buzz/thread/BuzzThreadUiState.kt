package com.localbuzz.app.feature.buzz.thread

import com.localbuzz.app.domain.model.BuzzMessage

data class BuzzThreadUiState(
    val isLoading: Boolean = true,
    val rootMessage: BuzzMessage? = null,
    val replies: List<BuzzMessage> = emptyList(),
    val replyText: String = "",
    val isSending: Boolean = false,
    val myUid: String? = null,
    val errorMessage: String? = null,
) {
    val canSend: Boolean
        get() = !isSending && replyText.isNotBlank() && replyText.length <= BuzzMessage.MAX_TEXT_LENGTH
}
