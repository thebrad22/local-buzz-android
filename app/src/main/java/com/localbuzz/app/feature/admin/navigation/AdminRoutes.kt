package com.localbuzz.app.feature.admin.navigation

import kotlinx.serialization.Serializable

/**
 * Admin section routes. Plain `@Serializable` types (Navigation Compose
 * 2.8+ typed routes) — deliberately **not** implementing
 * `core.navigation.AppRoute` since that sealed interface's subtypes must
 * live in its own package/file (`core/navigation/AppRoutes.kt`), which
 * isn't in this chunk's owned file set. Works identically with
 * `NavHostController.navigate<T>()`/`composable<T>` either way — see
 * `feature/admin/INTEGRATION_REQUIREMENTS.md` for the follow-up move into
 * `AppRoutes.kt` a future integration pass should make for consistency.
 */
object AdminRoutes {
    @Serializable
    data object Dashboard

    @Serializable
    data object Verifications

    @Serializable
    data class VerificationDetail(val requestId: String)

    @Serializable
    data object Reports

    @Serializable
    data class ReportDetail(val reportId: String)

    @Serializable
    data object Moderation

    @Serializable
    data class ModerationDetail(val itemId: String)

    @Serializable
    data object Users

    @Serializable
    data class UserDetail(val uid: String)

    @Serializable
    data object Content

    @Serializable
    data object AuditLog

    @Serializable
    data object Metrics

    @Serializable
    data object Config
}
