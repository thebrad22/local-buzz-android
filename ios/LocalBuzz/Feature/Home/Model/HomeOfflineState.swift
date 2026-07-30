import Foundation

/// Home's offline/stale-data indicator (`APP_SPEC.md`). Never claims data is
/// current when it's actually cached — see `HomeViewModel.applyBundle` for
/// exactly how each value is derived from a refresh's per-collection
/// `DomainResult`s and their `NearbyQueryPage.isFromCache` flags. Mirrors
/// Android's `feature.home.model.HomeOfflineState`.
enum HomeOfflineState {
    /// Last refresh succeeded, served from the live server.
    case onlineFresh

    /// A refresh is in flight while the screen still shows the previous
    /// (online, not-yet-stale) content.
    case onlineRefreshing

    /// Last refresh either failed to reach the server or was answered from
    /// Firestore's local cache — existing content is still shown.
    case offlineCached

    /// Last refresh failed and there is no cached content at all to fall
    /// back to.
    case offlineNoCache

    /// Online and successful, but the last successful refresh is older than
    /// the configurable stale threshold — content is shown but visibly
    /// marked as possibly out of date.
    case stale
}
