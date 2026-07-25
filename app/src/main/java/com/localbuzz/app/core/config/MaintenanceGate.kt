package com.localbuzz.app.core.config

/** Pure decision logic for the app-level maintenance state
 * (`ANALYTICS_AND_CONFIG.md`'s "Maintenance mode" section) — kept
 * independent of any Compose/navigation code so it's directly unit
 * testable and reusable from both the UI gate and (documented in
 * `feature/admin/INTEGRATION_REQUIREMENTS.md`) any backend call site that
 * wants to respect maintenance state. */
object MaintenanceGate {
    /** Whether the maintenance-blocking screen should be shown. [isAdmin]
     * bypasses maintenance mode for a trusted admin, per the brief's
     * "Admin bypass only through trusted authorization" requirement —
     * never a client-only flag an ordinary user could flip. */
    fun shouldBlock(snapshot: AppConfigSnapshot, isAdmin: Boolean): Boolean =
        snapshot.maintenanceEnabled && !isAdmin

    fun message(snapshot: AppConfigSnapshot): String = snapshot.maintenanceMessage
}
