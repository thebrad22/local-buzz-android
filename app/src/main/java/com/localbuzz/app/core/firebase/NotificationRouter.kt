package com.localbuzz.app.core.firebase

import android.util.Log
import com.google.firebase.messaging.RemoteMessage

/**
 * Future home of "which screen/deep link does this FCM message open."
 * [DefaultNotificationRouter] only logs receipt for now — no notification is
 * ever displayed and no deep link is followed yet (that arrives with the
 * notifications chunk, APP_SPEC.md §15).
 */
interface NotificationRouter {
    fun route(message: RemoteMessage)
}

class DefaultNotificationRouter @javax.inject.Inject constructor() : NotificationRouter {
    override fun route(message: RemoteMessage) {
        Log.d(TAG, "Received FCM message ${message.messageId} (routing not implemented yet)")
    }

    private companion object {
        const val TAG = "NotificationRouter"
    }
}
