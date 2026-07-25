package com.localbuzz.app.domain.repository

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.AccountDeletionRequest
import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.BusinessDisposition
import kotlinx.coroutines.flow.Flow

/**
 * Owner create/read of `accountDeletionRequests/{requestId}` plus the
 * "which businesses does this account own" lookup the deletion flow's
 * business-disposition step needs (no existing [com.localbuzz.app.domain.repository.BusinessRepository]
 * method queries by `ownerUid` — see `data/datasource/account/OwnedBusinessesDataSource.kt`).
 * Processing (`status` transitions, the full cleanup sequence) is server-only
 * — see `functions/src/functions/account/processAccountDeletion.ts`.
 */
interface AccountDeletionRepository {
    suspend fun getOwnedBusinesses(uid: String): DomainResult<List<Business>>

    suspend fun requestDeletion(
        uid: String,
        businessDispositions: List<BusinessDisposition>,
        acknowledgedSubscriptionWarning: Boolean,
    ): DomainResult<String>

    fun observeLatestDeletionRequest(uid: String): Flow<DomainResult<AccountDeletionRequest?>>

    /** Routed through the `cancelAccountDeletion` callable — `firestore.rules`
     * denies client `update` on this collection outright, and cancellation
     * before processing starts is exactly the kind of state transition that
     * needs server-side arbitration (a request already [AccountDeletionStatus.PROCESSING]
     * should not be cancellable). */
    suspend fun cancelDeletion(requestId: String): DomainResult<Unit>
}
