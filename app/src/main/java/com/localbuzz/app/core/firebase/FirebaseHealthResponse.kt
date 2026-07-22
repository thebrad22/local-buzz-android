package com.localbuzz.app.core.firebase

/** Mirrors the shape returned by the `healthCheck` callable Cloud Function
 * (see functions/src/functions/healthCheck.ts) — non-sensitive service
 * metadata only. */
data class FirebaseHealthResponse(
    val ok: Boolean,
    val service: String,
    val environment: String,
    val version: String,
    val serverTime: String,
)

/**
 * Parses a callable function's raw `result.data` (a `Map<String, Any?>` once
 * deserialized from JSON) into [FirebaseHealthResponse]. Returns `null` for
 * any missing/wrong-typed field instead of throwing — an unexpected shape is
 * a [FirebaseHealthCheckResult.BackendError], never a crash.
 */
fun parseHealthResponse(data: Any?): FirebaseHealthResponse? {
    val map = data as? Map<*, *> ?: return null
    val ok = map["ok"] as? Boolean ?: return null
    val service = map["service"] as? String ?: return null
    val environment = map["environment"] as? String ?: return null
    val version = map["version"] as? String ?: return null
    val serverTime = map["serverTime"] as? String ?: return null
    return FirebaseHealthResponse(
        ok = ok,
        service = service,
        environment = environment,
        version = version,
        serverTime = serverTime,
    )
}
