package com.localbuzz.app.feature.splash

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.data.repository.AppStartState
import com.localbuzz.app.data.repository.AppStartStateRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SplashViewModel @Inject constructor(
    private val appStartStateRepository: AppStartStateRepository,
) : ViewModel() {

    val uiState: StateFlow<SplashUiState> = appStartStateRepository.state
        .map { state ->
            when (state) {
                is AppStartState.Loading -> SplashUiState.Loading
                is AppStartState.Resolved -> SplashUiState.Ready(state.destination)
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SplashUiState.Loading,
        )

    init {
        viewModelScope.launch {
            appStartStateRepository.initialize()
        }
    }
}
