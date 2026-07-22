package com.localbuzz.app.feature.debug

import com.localbuzz.app.core.firebase.FirebaseHealthCheckResult
import com.localbuzz.app.core.navigation.AppStartDestination

data class DebugInfoUiState(
    val versionName: String = "",
    val versionCode: Long = 0,
    val buildType: String = "",
    val applicationId: String = "",
    val androidSdkInt: Int = 0,
    val androidRelease: String = "",
    val isGoogleServicesConfigured: Boolean = false,
    val isFirebaseInitialized: Boolean = false,
    val isBillingConfigured: Boolean = false,
    val isLikelyEmulator: Boolean = false,
    val startDestinationOverride: AppStartDestination? = null,
    val healthCheckResult: FirebaseHealthCheckResult? = null,
)

sealed interface DebugInfoUiAction {
    data class OverrideStartDestination(val destination: AppStartDestination?) : DebugInfoUiAction
    data object TestFirebaseConnection : DebugInfoUiAction
}
