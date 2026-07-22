package com.localbuzz.app.domain.model

import java.time.Instant

/**
 * `appConfig/{documentId}` — publicly readable only for explicitly safe
 * fields (e.g. category taxonomy); server-write only. Client-tunable
 * feature flags belong in Firebase Remote Config instead (see
 * `core/firebase/RemoteConfigDefaults.kt`) — this collection is for
 * structured configuration Remote Config doesn't fit well. [values] is
 * intentionally a generic bag rather than a fixed shape, since this chunk
 * doesn't yet define a concrete `appConfig` document — see `DATA_MODEL.md`.
 */
data class AppConfig(
    val id: String,
    val schemaVersion: Int,
    val values: Map<String, Any?>,
    val updatedAt: Instant?,
)
