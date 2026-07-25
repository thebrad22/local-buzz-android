package com.localbuzz.app.domain.usecase.notifications

import android.os.Build
import com.localbuzz.app.BuildConfig
import com.localbuzz.app.core.firebase.FcmDeviceTokenProvider
import com.localbuzz.app.data.datasource.notifications.DeviceIdentifierStore
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.FcmPlatform
import com.localbuzz.app.domain.repository.FcmTokenRepository
import javax.inject.Inject

/**
 * Registers (or re-registers, on token rotation) this device's current FCM
 * token under `fcmTokens/{uid}/tokens/{tokenId}`. [tokenId] is derived
 * deterministically from a locally-persisted device UUID
 * ([DeviceIdentifierStore]) via [deriveFcmTokenId] — the same tokenId is
 * reused across calls on the same install, so a rotated token *updates* the
 * existing document rather than creating a duplicate one
 * (`FcmTokenRepository.registerToken`'s `.set()` is idempotent by design).
 * This is a deliberate, documented tradeoff: reinstalling the app generates
 * a new device UUID, so the old token document becomes stale — acceptable
 * because the backend's `removeStaleFcmTokens` scheduled function (owned by
 * the Functions-side chunk) reaps stale tokens on its own schedule.
 *
 * [FcmDeviceTokenProvider.getCurrentToken] can return `null` — this app's
 * current binding, `PlaceholderFcmDeviceTokenProvider`
 * (`core/firebase/FcmDeviceTokenProvider.kt`, off-limits to this chunk),
 * always does today, since no real Firebase Messaging token retrieval is
 * wired up yet (see `feature/notifications/INTEGRATION_REQUIREMENTS.md` for
 * the exact replacement code). A `null` token resolves to
 * [DomainError.Unknown] rather than crashing or silently no-op'ing.
 */
class RegisterFcmTokenUseCase @Inject constructor(
    private val fcmDeviceTokenProvider: FcmDeviceTokenProvider,
    private val deviceIdentifierStore: DeviceIdentifierStore,
    private val fcmTokenRepository: FcmTokenRepository,
) {
    suspend operator fun invoke(uid: String): DomainResult<Unit> {
        val token = fcmDeviceTokenProvider.getCurrentToken()
            ?: return DomainResult.Failure(DomainError.Unknown("No FCM device token available yet"))

        val tokenId = deriveFcmTokenId(deviceIdentifierStore.getOrCreateDeviceId())
        val appVersion = BuildConfig.VERSION_NAME
        val deviceLabel = "${Build.MANUFACTURER} ${Build.MODEL}".trim()

        return fcmTokenRepository.registerToken(
            uid = uid,
            tokenId = tokenId,
            token = token,
            platform = FcmPlatform.ANDROID,
            appVersion = appVersion,
            deviceLabel = deviceLabel,
        )
    }
}
