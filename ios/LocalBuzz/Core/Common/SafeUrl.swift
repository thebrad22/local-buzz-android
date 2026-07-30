import Foundation

/// Validates a source/ticket/redemption/website URL before it's ever handed
/// to `ExternalIntents.launchWebsite` — only `http`/`https` are ever opened
/// (never `javascript:`, `file:`, `data:`, or a custom scheme). A malformed
/// URL or unsupported scheme is treated the same way as a missing one: the
/// calling action simply isn't offered. Mirrors Android's
/// `core.common.SafeUrl`.
enum SafeUrl {
    private static let approvedSchemes: Set<String> = ["http", "https"]

    static func isSafe(_ url: String?) -> Bool {
        guard let url, !url.isEmpty else { return false }
        let normalized = url.contains("://") ? url : "https://\(url)"
        guard let components = URLComponents(string: normalized),
              let scheme = components.scheme?.lowercased(),
              let host = components.host, !host.isEmpty else { return false }
        return approvedSchemes.contains(scheme)
    }

    /// Returns `url` normalized to include a scheme, or nil if unsafe/blank.
    static func sanitize(_ url: String?) -> String? {
        guard let url, !url.isEmpty else { return nil }
        let normalized = url.contains("://") ? url : "https://\(url)"
        return isSafe(normalized) ? normalized : nil
    }
}
