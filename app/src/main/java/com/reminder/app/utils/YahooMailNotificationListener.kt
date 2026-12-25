package com.reminder.app.utils

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Option 1: listens to Yahoo Mail app notifications. No Yahoo account login or
 * password is used. When a notification mentions the configured sender, the
 * alert sound plays immediately.
 */
class YahooMailNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        EmailAlertManager.onListenerConnected(applicationContext)
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        EmailAlertManager.onListenerDisconnected(applicationContext)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val posted = sbn ?: return
        try {
            EmailAlertManager.handleYahooNotification(applicationContext, posted)
        } catch (e: Exception) {
            android.util.Log.e("YahooMailListener", "Could not process notification: ${e.message}", e)
        }
    }
}
