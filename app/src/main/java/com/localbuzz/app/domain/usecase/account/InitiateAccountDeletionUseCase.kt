package com.localbuzz.app.domain.usecase.account

import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.BusinessDisposition
import com.localbuzz.app.domain.repository.AccountDeletionRepository
import javax.inject.Inject

/**
 * Enforces the deletion flow's two hard requirements before a request is
 * ever written — "do not silently orphan business content" and "require the
 * user to acknowledge subscription handling" (chunk spec) — rather than
 * relying on the UI alone to have gathered valid input. A missing
 * disposition for any owned business, or a missing subscription
 * acknowledgement, fails fast with a [DomainError.Validation] instead of
 * writing a half-complete request the backend would have to reject anyway.
 */
class InitiateAccountDeletionUseCase @Inject constructor(
    private val accountDeletionRepository: AccountDeletionRepository,
) {
    suspend operator fun invoke(
        uid: String,
        ownedBusinesses: List<Business>,
        businessDispositions: List<BusinessDisposition>,
        acknowledgedSubscriptionWarning: Boolean,
    ): DomainResult<String> {
        if (!acknowledgedSubscriptionWarning) {
            return DomainResult.Failure(DomainError.Validation("Acknowledge subscription handling before continuing."))
        }
        val dispositionedIds = businessDispositions.map { it.businessId }.toSet()
        val missing = ownedBusinesses.map { it.id }.filterNot { it in dispositionedIds }
        if (missing.isNotEmpty()) {
            return DomainResult.Failure(
                DomainError.Validation("Choose what happens to every business you own before continuing."),
            )
        }
        return accountDeletionRepository.requestDeletion(uid, businessDispositions, acknowledgedSubscriptionWarning)
    }
}
