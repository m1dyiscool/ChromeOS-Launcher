package dev.magic.launcher.core.system

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow

class MediaListener : NotificationListenerService() {
    override fun onListenerConnected() = count()
    override fun onNotificationPosted(sbn: StatusBarNotification?) = count()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = count()
    override fun onListenerDisconnected() { badges.value = emptyMap() }

    private fun count() {
        badges.value = runCatching {
            activeNotifications.filter { !it.isOngoing && it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 }
                .groupingBy { it.packageName }.eachCount()
        }.getOrDefault(emptyMap())
    }

    companion object { val badges = MutableStateFlow<Map<String, Int>>(emptyMap()) }
}
