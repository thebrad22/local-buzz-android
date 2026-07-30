import Foundation

/// Contract for a future Gemini-backed (or other provider) external-event
/// search, scoped to Trips Core. `NotConfiguredExternalEventDiscoveryService`
/// is the only implementation this chunk ships — it always reports
/// `.notConfigured`, never fabricates a candidate. Mirrors Android's
/// `ExternalEventDiscoveryService`/`NotConfiguredExternalEventDiscoveryService`.
protocol ExternalEventDiscoveryService {
    func discover(request: ExternalEventDiscoveryRequest) async -> ExternalEventDiscoveryResult
}

struct NotConfiguredExternalEventDiscoveryService: ExternalEventDiscoveryService {
    func discover(request: ExternalEventDiscoveryRequest) async -> ExternalEventDiscoveryResult {
        ExternalEventDiscoveryResult(
            status: .notConfigured,
            candidates: [],
            message: "External event search isn't set up yet. For now, you can add LocalBuzz's own events, or add items manually."
        )
    }
}
