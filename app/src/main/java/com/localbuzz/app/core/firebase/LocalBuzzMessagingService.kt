package com.localbuzz.app.core.firebase

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Registered in AndroidManifest.xml. Deliberately minimal this chunk: the
 * token is neither persisted nor uploaded (see [FcmDeviceTokenProvider] and
 * [com.localbuzz.app.domain.repository.FcmTokenRepository]), and incoming
 * messages are only logged via [NotificationRouter] — no notification
 * permission has been requested and no notification is shown.
 */
@AndroidEntryPoint
class LocalBuzzMessagingService : FirebaseMessagingService() {

    @Inject
    lateinit var notificationRouter: NotificationRouter

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        // Token persistence/upload is implemented in the notifications chunk.
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        notificationRouter.route(message)
    }
}
