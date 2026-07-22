package com.localbuzz.app.core.firebase

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.BuildConfig
import org.junit.Test

class FirebaseEnvironmentTest {

    @Test
    fun `Android Emulator host is 10_0_2_2, never localhost`() {
        assertThat(FirebaseEnvironment.ANDROID_EMULATOR_HOST).isEqualTo("10.0.2.2")
        assertThat(FirebaseEnvironment.ANDROID_EMULATOR_HOST).isNotEqualTo("localhost")
    }

    @Test
    fun `emulator ports match firebase_json`() {
        assertThat(FirebaseEnvironment.AUTH_EMULATOR_PORT).isEqualTo(9099)
        assertThat(FirebaseEnvironment.FIRESTORE_EMULATOR_PORT).isEqualTo(8080)
        assertThat(FirebaseEnvironment.FUNCTIONS_EMULATOR_PORT).isEqualTo(5001)
        assertThat(FirebaseEnvironment.STORAGE_EMULATOR_PORT).isEqualTo(9199)
    }

    @Test
    fun `release builds can never use emulators, regardless of the local request`() {
        if (BuildConfig.BUILD_TYPE == "release") {
            assertThat(BuildConfig.IS_EMULATOR_MODE_AVAILABLE).isFalse()
            assertThat(FirebaseEnvironment.shouldUseEmulators).isFalse()
        }
    }

    @Test
    fun `shouldUseEmulators is exactly availability AND the local request`() {
        val expected = BuildConfig.IS_EMULATOR_MODE_AVAILABLE && BuildConfig.LOCALBUZZ_USE_FIREBASE_EMULATORS_REQUESTED
        assertThat(FirebaseEnvironment.shouldUseEmulators).isEqualTo(expected)
    }
}
