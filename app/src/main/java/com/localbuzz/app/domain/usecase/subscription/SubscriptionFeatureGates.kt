package com.localbuzz.app.domain.usecase.subscription

import com.localbuzz.app.core.billing.revenuecat.RevenueCatEntitlementState
import com.localbuzz.app.core.billing.revenuecat.isProUnlocked
import com.localbuzz.app.core.billing.revenuecat.isResolving
import com.localbuzz.app.data.repository.RevenueCatEntitlementRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * Three states rather than a boolean — "loading must not briefly reveal
 * protected content" (chunk spec) means a gate has to be able to say "I
 * don't know yet" distinctly from "locked", so a caller can keep showing a
 * loading placeholder instead of defaulting to either extreme while
 * RevenueCat's first `CustomerInfo` fetch is still in flight.
 */
sealed interface GateState {
    data object Loading : GateState
    data object Locked : GateState
    data object Unlocked : GateState
}

private fun RevenueCatEntitlementState.toGateState(): GateState = when {
    isResolving -> GateState.Loading
    isProUnlocked -> GateState.Unlocked
    else -> GateState.Locked
}

/**
 * The one place every Pro-gated feature reads its unlock state from —
 * "do not scatter independent isPro flags across features" (chunk spec).
 * Depends on the concrete [RevenueCatEntitlementRepository] rather than the
 * thin `core.billing.EntitlementRepository` interface because gates need
 * [GateState.Loading], which the thin interface's boolean `isProActive`
 * cannot express.
 *
 * Not wired into `feature/buzz/`, `feature/explore/`, or a Gemini quota UI
 * yet — those packages are out of this chunk's file ownership. See
 * `feature/subscription/INTEGRATION_REQUIREMENTS.md` for the exact call
 * site each gate is meant for.
 */
class SubscriptionFeatureGates @Inject constructor(
    entitlementRepository: RevenueCatEntitlementRepository,
) {
    private val proGate: Flow<GateState> = entitlementRepository.state.map { it.toGateState() }

    /** The Buzz — posting/joining. Read access may remain partially open per
     * APP_SPEC.md §4.3; that split is `feature/buzz`'s own call, this gate
     * only answers "is Pro unlocked". */
    val buzzAccess: Flow<GateState> = proGate

    /** [GateState.Unlocked] here means ads should be **hidden** — an
     * ad-free experience is what Pro unlocks, not what it gates access to. */
    val adFree: Flow<GateState> = proGate

    val premiumExploreFilters: Flow<GateState> = proGate

    val supporterBadge: Flow<GateState> = proGate

    /** Gemini search/optimization quota *limits* are enforced server-side
     * (`aiUsageQuotas`, APP_SPEC.md §6.5) — this only drives which tier of
     * quota UI copy to show (e.g. "3/3 today" vs "20/20 today"), never the
     * actual enforcement. The backend billing chunk's `EntitlementService`
     * is the trusted check; this is UI-only and must never be treated as
     * authorization. */
    val geminiQuotaTier: Flow<GeminiQuotaTier> = entitlementRepository.state.map {
        when {
            it.isResolving -> GeminiQuotaTier.Loading
            it.isProUnlocked -> GeminiQuotaTier.Pro
            else -> GeminiQuotaTier.Free
        }
    }
}

sealed interface GeminiQuotaTier {
    data object Loading : GeminiQuotaTier
    data object Free : GeminiQuotaTier
    data object Pro : GeminiQuotaTier
}
