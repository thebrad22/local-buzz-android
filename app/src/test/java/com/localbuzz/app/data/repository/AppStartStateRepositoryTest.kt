package com.localbuzz.app.data.repository

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.BuildConfig
import com.localbuzz.app.core.navigation.AppStartDestination
import kotlinx.coroutines.test.runTest
import org.junit.Test

class AppStartStateRepositoryTest {

    @Test
    fun `starts in Loading state before initialize is called`() {
        val repository = DefaultAppStartStateRepository()
        assertThat(repository.state.value).isEqualTo(AppStartState.Loading)
    }

    @Test
    fun `resolves to a destination once initialize completes`() = runTest {
        val repository = DefaultAppStartStateRepository()
        repository.initialize()

        assertThat(repository.state.value).isInstanceOf(AppStartState.Resolved::class.java)
    }

    @Test
    fun `debug override only applies when the debug menu is enabled for this build`() = runTest {
        val repository = DefaultAppStartStateRepository()
        repository.setDebugOverride(AppStartDestination.ONBOARDING)
        repository.initialize()

        val resolved = (repository.state.value as AppStartState.Resolved).destination
        val expected = if (BuildConfig.IS_DEBUG_MENU_ENABLED) {
            AppStartDestination.ONBOARDING
        } else {
            AppStartDestination.MAIN
        }
        assertThat(resolved).isEqualTo(expected)
    }
}
