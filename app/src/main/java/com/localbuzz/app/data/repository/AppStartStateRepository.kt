package com.localbuzz.app.data.repository

import com.localbuzz.app.core.navigation.AppStartDestination
import kotlinx.coroutines.flow.StateFlow

/**
 * Resolves where Splash should navigate. Chunk 1's `DefaultAppStartStateRepository`
 * (a build-config-driven placeholder) is replaced by [AuthAppStartStateRepository]
 * (real Firebase Auth + Firestore-driven resolution) — the *shape* of
 * Splash's state machine (loading -> resolved) is unchanged; only what
 * decides the destination is.
 */
interface AppStartStateRepository {
    val state: StateFlow<AppStartState>
    suspend fun initialize()

    /** No-ops outside debug builds; see [com.localbuzz.app.feature.debug.DebugInfoScreen]. */
    fun setDebugOverride(destination: AppStartDestination?)
}

sealed interface AppStartState {
    data object Loading : AppStartState
    data class Resolved(val destination: AppStartDestination) : AppStartState
}
