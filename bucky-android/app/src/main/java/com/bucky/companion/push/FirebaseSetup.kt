package com.bucky.companion.push

import com.bucky.companion.BuckyApp
import com.bucky.companion.data.AppLog
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging

/**
 * Push from the person's own Firebase project, set up when the app runs instead of when it is built: the three values of the project (API key, app id, project id) are typed into Settings, so
 * the app needs no google-services.json and nobody else's project. Without them there is no push and nothing breaks: the circle's alerts then arrive through the inbox (a long-lived request that
 * the listening service keeps open), which works without Google but only while that service is running.
 */
object FirebaseSetup {
    /** Push is running in this process (a token was asked for): the server's project is not set up a second time on every refresh. */
    @Volatile var started = false
        private set

    fun init(app: BuckyApp): Boolean {
        val s = app.settings
        if (!s.fcmConfigured) return false
        return try {
            if (FirebaseApp.getApps(app).isEmpty()) {
                val options = FirebaseOptions.Builder().setApiKey(s.fcmApiKey).setApplicationId(s.fcmAppId).setProjectId(s.fcmProjectId).apply { if (s.fcmSenderId.isNotEmpty()) setGcmSenderId(s.fcmSenderId) }.build()
                FirebaseApp.initializeApp(app, options)
            }
            FirebaseMessaging.getInstance().token
                .addOnSuccessListener { token -> app.registerPushToken(token); AppLog.add("push", "ready") }
                .addOnFailureListener { AppLog.add("push", "no token: ${it.message}") }
            started = true
            true
        } catch (e: Exception) {
            AppLog.add("push", "not started: ${e.message}")
            false
        }
    }
}
