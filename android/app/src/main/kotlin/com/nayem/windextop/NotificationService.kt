package com.nayem.windextop

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/** Real notifications for the calendar/notification panel. */
class NotificationService : NotificationListenerService() {

    data class Item(
        val key: String,
        val pkg: String,
        val title: String,
        val text: String,
        val time: Long
    )

    override fun onListenerConnected() {
        instance = this
        refresh()
    }

    override fun onListenerDisconnected() {
        if (instance == this) instance = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) { refresh() }
    override fun onNotificationRemoved(sbn: StatusBarNotification?) { refresh() }

    private fun refresh() {
        try {
            val active = activeNotifications ?: emptyArray()
            items = active
                .filter { it.packageName != packageName }
                .sortedByDescending { it.postTime }
                .map { sbn ->
                    val extras = sbn.notification.extras
                    Item(
                        key = sbn.key,
                        pkg = sbn.packageName,
                        title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
                            ?: sbn.packageName,
                        text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: "",
                        time = sbn.postTime
                    )
                }
        } catch (_: Exception) {
            items = emptyList()
        }
        onChanged?.invoke()
    }

    companion object {
        @Volatile var items: List<Item> = emptyList()
            private set
        @Volatile var instance: NotificationService? = null
            private set
        var onChanged: (() -> Unit)? = null

        fun isEnabled(ctx: Context): Boolean {
            val flat = Settings.Secure.getString(
                ctx.contentResolver, "enabled_notification_listeners") ?: return false
            val mine = ComponentName(ctx, NotificationService::class.java).flattenToString()
            return flat.split(":").any { it.equals(mine, ignoreCase = true) }
        }

        fun openAccessSettings(ctx: Context) {
            try {
                ctx.startActivity(
                    android.content.Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {}
        }

        fun dismiss(key: String): Boolean = try {
            instance?.cancelNotification(key); instance != null
        } catch (_: Exception) { false }

        fun clearAll(): Boolean = try {
            instance?.cancelAllNotifications(); instance != null
        } catch (_: Exception) { false }

        fun openNotification(key: String): Boolean {
            val svc = instance ?: return false
            return try {
                val sbn = svc.activeNotifications?.firstOrNull { it.key == key } ?: return false
                val intent = sbn.notification.contentIntent ?: return false
                intent.send()
                true
            } catch (_: Exception) { false }
        }
    }
}
