import Foundation

/// Trip-scoped, source-backed external event search
/// (`GEMINI_EVENT_DISCOVERY.md`) -- calls Gemini directly from the client,
/// never a direct call to any search/Gemini API from a screen (`APP_SPEC.md`
/// §6.5). `DomainError.quotaExceeded` is a first-class, expected outcome
/// here, not an edge case -- callers should render it as "you've reached
/// today's search limit," never a generic error banner.
///
/// Deliberately declared in `Data/Repository/` rather than
/// `Domain/Repository/` -- mirrors Android's own placement decision for
/// `ExternalEventDiscoveryRepository.kt` (see that file's doc comment): kept
/// together with its implementation rather than split across two
/// directories for a repository whose only real value is the
/// `Data`-layer plumbing (Gemini HTTP calls, Firestore quota/publish
/// writes) behind it.
protocol ExternalEventDiscoveryRepository {
    func searchEvents(request: EventDiscoverySearchRequest) async -> DomainResult<EventDiscoverySearchResult>

    /// Added in Chunk 10b (discovery UI) so the Setup screen can show
    /// today's remaining quota honestly *before* the user taps Search —
    /// `searchEvents` itself only ever surfaces quota as a side effect of
    /// actually running (or being blocked from running) a search.
    /// Read-only: never consumes a unit.
    func peekQuota() async -> DomainResult<EventDiscoveryQuotaState>
}
