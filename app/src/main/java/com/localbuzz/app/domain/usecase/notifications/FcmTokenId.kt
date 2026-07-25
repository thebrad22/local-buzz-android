package com.localbuzz.app.domain.usecase.notifications

import java.security.MessageDigest

/**
 * Derives a deterministic, stable `fcmTokens/{uid}/tokens/{tokenId}` document
 * ID from this device's locally-persisted UUID
 * ([com.localbuzz.app.data.datasource.notifications.DeviceIdentifierStore]).
 * Deterministic-per-install means a rotated FCM token updates the same
 * document (never a duplicate) and is scoped under `{uid}` so switching
 * accounts on one device naturally creates a separate doc per uid — see
 * `RegisterFcmTokenUseCase`'s doc comment and
 * `feature/notifications/INTEGRATION_REQUIREMENTS.md` for the full design
 * writeup, including the accepted "changes on reinstall" tradeoff.
 */
internal fun deriveFcmTokenId(deviceId: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(deviceId.toByteArray(Charsets.UTF_8))
    return digest.joinToString(separator = "") { byte -> "%02x".format(byte) }.take(32)
}
