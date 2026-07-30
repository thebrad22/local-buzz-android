package com.localbuzz.app.feature.debug

import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.BuildConfig
import com.localbuzz.app.core.billing.BillingConfigurationState
import com.localbuzz.app.core.billing.EntitlementRepository
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.core.firebase.FirebaseHealthCheckResult
import com.localbuzz.app.core.firebase.FirebaseHealthRepository
import com.localbuzz.app.core.navigation.AppStartDestination
import com.localbuzz.app.data.repository.AppStartStateRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject

/**
 * Debug-only diagnostics (never reachable from release navigation — see
 * [com.localbuzz.app.feature.account.AccountViewModel.uiState]'s
 * `isDebugMenuAvailable` gate). Never surfaces full keys/tokens, only
 * configured-or-not booleans.
 */
@HiltViewModel
class DebugInfoViewModel @Inject constructor(
    firebaseAvailability: FirebaseAvailability,
    entitlementRepository: EntitlementRepository,
    private val appStartStateRepository: AppStartStateRepository,
    private val firebaseHealthRepository: FirebaseHealthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        DebugInfoUiState(
            versionName = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE.toLong(),
            buildType = BuildConfig.BUILD_TYPE,
            applicationId = BuildConfig.APPLICATION_ID,
            androidSdkInt = Build.VERSION.SDK_INT,
            androidRelease = Build.VERSION.RELEASE,
            isGoogleServicesConfigured = firebaseAvailability.isConfigured,
            isFirebaseInitialized = firebaseAvailability.isInitialized(),
            isBillingConfigured = false,
            isLikelyEmulator = isProbablyEmulator(),
        ),
    )
    val uiState: StateFlow<DebugInfoUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            entitlementRepository.entitlementStatus.collect { status ->
                _uiState.update {
                    it.copy(isBillingConfigured = status.configurationState == BillingConfigurationState.CONFIGURED)
                }
            }
        }
    }

    fun onAction(action: DebugInfoUiAction) {
        when (action) {
            is DebugInfoUiAction.OverrideStartDestination -> {
                appStartStateRepository.setDebugOverride(action.destination)
                _uiState.update { it.copy(startDestinationOverride = action.destination) }
            }
            is DebugInfoUiAction.TestFirebaseConnection -> testFirebaseConnection()
        }
    }

    // Manual only — never polled/called automatically, per PROJECT_STATE.md.
    private fun testFirebaseConnection() {
        _uiState.update { it.copy(healthCheckResult = FirebaseHealthCheckResult.Loading) }
        viewModelScope.launch {
            val result = firebaseHealthRepository.checkHealth()
            _uiState.update { it.copy(healthCheckResult = result) }
        }
    }

    private fun isProbablyEmulator(): Boolean {
        return Build.FINGERPRINT.startsWith("generic") ||
            Build.FINGERPRINT.contains("emulator") ||
            Build.MODEL.contains("Emulator") ||
            Build.MODEL.contains("sdk_gphone") ||
            Build.HARDWARE.contains("goldfish") ||
            Build.HARDWARE.contains("ranchu") ||
            Build.PRODUCT.contains("sdk")
    }
}
