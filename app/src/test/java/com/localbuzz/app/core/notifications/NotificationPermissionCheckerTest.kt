package com.localbuzz.app.core.notifications

import android.Manifest
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Robolectric-backed (needs real `checkSelfPermission`/`Build.VERSION.SDK_INT`
 * behavior, not the default Android stub jar — same reasoning as
 * `FirebaseAvailabilityTest`/`BuzzThreadViewModelTest`, see their doc
 * comments). `@Config(sdk = [34])` matches this codebase's existing pin for
 * the same Robolectric-`android-all`-jar-lag reason; one test overrides it to
 * `[32]` specifically to exercise the below-API-33 branch.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NotificationPermissionCheckerTest {

    private fun newChecker(): NotificationPermissionChecker =
        NotificationPermissionChecker(ApplicationProvider.getApplicationContext())

    private fun grantPermission() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun denyPermission() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    @Test
    fun `isGranted reflects the current OS permission state`() {
        denyPermission()
        assertThat(newChecker().isGranted()).isFalse()

        grantPermission()
        assertThat(newChecker().isGranted()).isTrue()
    }

    @Test
    @Config(sdk = [32])
    fun `isGranted is always true below API 33`() {
        denyPermission()
        assertThat(newChecker().isGranted()).isTrue()
    }

    @Test
    fun `hasRequestedBefore defaults to false and flips after markRequested`() {
        val checker = newChecker()
        assertThat(checker.hasRequestedBefore()).isFalse()

        checker.markRequested()

        assertThat(checker.hasRequestedBefore()).isTrue()
    }

    @Test
    fun `markRequested persists across separate checker instances on the same device`() {
        newChecker().markRequested()

        assertThat(newChecker().hasRequestedBefore()).isTrue()
    }

    @Test
    @Config(sdk = [32])
    fun `resolveState short-circuits to NOT_APPLICABLE below API 33`() {
        denyPermission()
        val checker = newChecker()

        assertThat(checker.resolveState(shouldShowRationale = true))
            .isEqualTo(NotificationPermissionState.NOT_APPLICABLE)
    }

    @Test
    fun `resolveState is GRANTED once the OS reports the permission granted`() {
        grantPermission()
        val checker = newChecker()

        assertThat(checker.resolveState(shouldShowRationale = false))
            .isEqualTo(NotificationPermissionState.GRANTED)
    }

    @Test
    fun `resolveState is NOT_REQUESTED before markRequested has ever been called`() {
        denyPermission()
        val checker = newChecker()

        assertThat(checker.resolveState(shouldShowRationale = false))
            .isEqualTo(NotificationPermissionState.NOT_REQUESTED)
    }

    @Test
    fun `resolveState is DENIED after a request when the OS still allows a rationale`() {
        denyPermission()
        val checker = newChecker()
        checker.markRequested()

        assertThat(checker.resolveState(shouldShowRationale = true))
            .isEqualTo(NotificationPermissionState.DENIED)
    }

    @Test
    fun `resolveState is PERMANENTLY_DENIED after a request once the OS stops offering a rationale`() {
        denyPermission()
        val checker = newChecker()
        checker.markRequested()

        assertThat(checker.resolveState(shouldShowRationale = false))
            .isEqualTo(NotificationPermissionState.PERMANENTLY_DENIED)
    }

    @Test
    fun `resolveState ignores shouldShowRationale once already granted`() {
        grantPermission()
        val checker = newChecker()

        assertThat(checker.resolveState(shouldShowRationale = true))
            .isEqualTo(NotificationPermissionState.GRANTED)
    }
}
