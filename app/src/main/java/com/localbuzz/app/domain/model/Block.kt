package com.localbuzz.app.domain.model

import java.time.Instant

/** `blocks/{uid}/blockedUsers/{blockedUid}` — owner-only; not publicly readable (SECURITY.md). */
data class Block(
    val uid: String,
    val blockedUid: String,
    val schemaVersion: Int,
    val createdAt: Instant?,
)
