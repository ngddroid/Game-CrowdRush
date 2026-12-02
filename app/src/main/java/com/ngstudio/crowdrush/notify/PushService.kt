package com.ngstudio.crowdrush.notify

import android.util.Log
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.ngstudio.crowdrush.BuildConfig
import com.ngstudio.crowdrush.app.CrowdRushApp
import com.ngstudio.crowdrush.telemetry.Telemetry

/**
 * Firebase Cloud Messaging. Campaigns from the Firebase console target the [TOPIC_ALL] topic (or single test
 * devices by token). While the app is in the background, messages with a `notification` payload are shown by
 * the system (icon/channel from the manifest meta-data); in the foreground, and for data-only messages with
 * `title`/`body` keys, this service posts them itself.
 */
class PushService : FirebaseMessagingService() {
    override fun onMessageReceived(msg: RemoteMessage) {
        val app = applicationContext as? CrowdRushApp
        if (app != null && !app.services.profile.value.settings.notifications) return
        val title = msg.notification?.title ?: msg.data["title"] ?: return
        val body = msg.notification?.body ?: msg.data["body"] ?: ""
        Telemetry.event("push_received", "kind", msg.data["kind"] ?: "news")
        Notifier.show(this, PUSH_ID_BASE + (msg.messageId?.hashCode() ?: 0).mod(1000), Notifier.CH_NEWS, title, body, "push")
    }

    override fun onNewToken(token: String) {
        // debug builds print the token so a test message can be sent to this device from the console
        if (BuildConfig.DEBUG) Log.i(TAG, "FCM token: $token")
    }

    companion object {
        const val TAG = "RushPush"
        const val TOPIC_ALL = "all"
        private const val PUSH_ID_BASE = 2000

        /** Follows the in-game Notifications setting: unsubscribed players get no topic campaigns. */
        fun syncTopic(enabled: Boolean) {
            try {
                val fm = FirebaseMessaging.getInstance()
                if (enabled) fm.subscribeToTopic(TOPIC_ALL) else fm.unsubscribeFromTopic(TOPIC_ALL)
                if (BuildConfig.DEBUG) fm.token.addOnSuccessListener { Log.i(TAG, "FCM token: $it") }
            } catch (t: Throwable) {
                Log.w(TAG, "FCM unavailable", t)
            }
        }
    }
}
