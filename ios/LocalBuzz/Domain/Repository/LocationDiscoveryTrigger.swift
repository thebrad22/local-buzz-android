import Foundation

/// Fire-and-forget trigger for weekly Gemini-backed event discovery at a
/// destination — mirrors Android's `data.datasource.eventdiscovery.LocationDiscoveryTrigger`,
/// which belongs to Chunk 10 (Gemini event discovery)/3c's domain, not yet
/// ported. Stubbed as a no-op here (same pattern `IOS_BUILD_PLAN.md`'s
/// Chunk 11 notes for its own forward dependency on Chunk 12: "stub against
/// a hardcoded false... tracked in the chunk log") so `ExploreViewModel`
/// compiles and behaves correctly (no discovery ever fires) until Chunk 10
/// lands and supplies a real implementation via `AppDependencies`.
protocol LocationDiscoveryTrigger {
    func maybeTriggerWeeklyDiscovery(destinationLabel: String, geo: GeoLocation) async
}

final class NoOpLocationDiscoveryTrigger: LocationDiscoveryTrigger {
    func maybeTriggerWeeklyDiscovery(destinationLabel: String, geo: GeoLocation) async {}
}
