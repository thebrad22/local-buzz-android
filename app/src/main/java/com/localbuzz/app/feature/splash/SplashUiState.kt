package com.localbuzz.app.feature.splash

import com.localbuzz.app.core.navigation.AppStartDestination

sealed interface SplashUiState {
    data object Loading : SplashUiState
    data class Ready(val destination: AppStartDestination) : SplashUiState
}
