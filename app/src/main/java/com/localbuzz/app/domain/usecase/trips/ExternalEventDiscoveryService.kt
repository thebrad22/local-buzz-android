package com.localbuzz.app.domain.usecase.trips

import javax.inject.Inject

/**
 * Contract for a future Gemini-backed (or other provider) external-event
 * search. [NotConfiguredExternalEventDiscoveryService] is the only
 * implementation this chunk ships — it always reports
 * [ExternalEventDiscoveryStatus.NOT_CONFIGURED], never fabricates a
 * candidate. A future chunk implementing real discovery only needs to add a
 * new implementation and its own Hilt binding (outside Trips Core's file
 * ownership) — every call site here already depends on this interface, not
 * a concrete class directly... except this chunk's own ViewModel, which
 * constructor-injects [NotConfiguredExternalEventDiscoveryService] directly
 * rather than the interface, since adding a `@Binds` Hilt module is outside
 * `domain/usecase/trips/`'s ownership (`di/` isn't in this chunk's allowed
 * paths) — see `feature/trips/INTEGRATION_REQUIREMENTS.md`.
 */
interface ExternalEventDiscoveryService {
    suspend fun discover(request: ExternalEventDiscoveryRequest): ExternalEventDiscoveryResult
}

class NotConfiguredExternalEventDiscoveryService @Inject constructor() : ExternalEventDiscoveryService {
    override suspend fun discover(request: ExternalEventDiscoveryRequest): ExternalEventDiscoveryResult =
        ExternalEventDiscoveryResult(
            status = ExternalEventDiscoveryStatus.NOT_CONFIGURED,
            candidates = emptyList(),
            message = "External event search isn't set up yet. For now, you can add LocalBuzz's own events, or add items manually.",
        )
}
