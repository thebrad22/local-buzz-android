package com.localbuzz.app.core.common

import java.net.URI

/**
 * Validates a source/ticket/redemption/website URL before it's ever handed
 * to [ExternalIntents.launchWebsite] — only `http`/`https` are ever opened
 * (`APP_SPEC.md`: never `javascript:`, `file:`, `content:`, `intent:`,
 * `data:`). A malformed URL or unsupported scheme is treated the same way
 * as a missing one: the calling action simply isn't offered. Built on plain
 * `java.net.URI` (not `android.net.Uri`) so this is unit-testable without
 * Robolectric.
 */
object SafeUrl {
    private val APPROVED_SCHEMES = setOf("http", "https")

    fun isSafe(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val normalized = if (url.contains("://")) url else "https://$url"
        val uri = runCatching { URI(normalized) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        return scheme in APPROVED_SCHEMES && !uri.host.isNullOrBlank()
    }

    /** Returns [url] normalized to include a scheme, or null if unsafe/blank. */
    fun sanitize(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val normalized = if (url.contains("://")) url else "https://$url"
        return if (isSafe(normalized)) normalized else null
    }
}
