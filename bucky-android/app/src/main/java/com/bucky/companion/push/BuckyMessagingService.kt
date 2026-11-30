package com.bucky.companion.push

import com.bucky.companion.BuckyApp
import com.bucky.companion.data.AppLog
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/** A push from the server: data only, and the app's own code decides how loud to be. The same door as the inbox, so an alert that comes by both sounds once. */
class BuckyMessagingService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) {
        val app = application as BuckyApp
        val change = app.incoming.parsePush(message.data)
        AppLog.add("push", "received ${message.data["type"]}${if (change == null) " (already handled or unknown)" else ""}")
        if (change != null) app.handleIncoming(change)
    }

    override fun onNewToken(token: String) {
        (application as BuckyApp).registerPushToken(token)
    }
}
