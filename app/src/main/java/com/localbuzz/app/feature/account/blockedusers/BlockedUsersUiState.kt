package com.localbuzz.app.feature.account.blockedusers

import java.time.Instant

data class BlockedUserUi(
    val blockedUid: String,
    val displayName: String,
    val photoUrl: String?,
    val approximateAreaLabel: String?,
    val blockedAt: Instant?,
    /** True when the blocked account's public profile could no longer be
     * resolved (removed/deleted user) — chunk spec: "removed or deleted
     * users handled safely." Still shown (with a generic label) so Unblock
     * remains available; never a crash or a silently dropped row. */
    val isUnresolvable: Boolean = false,
)

data class BlockedUsersUiState(
    val isLoading: Boolean = true,
    val blockedUsers: List<BlockedUserUi> = emptyList(),
    val pendingUnblockUid: String? = null,
    val errorMessage: String? = null,
)

sealed interface BlockedUsersUiAction {
    data class UnblockRequested(val blockedUid: String) : BlockedUsersUiAction
    data object UnblockConfirmed : BlockedUsersUiAction
    data object UnblockDismissed : BlockedUsersUiAction
    data object ErrorShown : BlockedUsersUiAction
}
