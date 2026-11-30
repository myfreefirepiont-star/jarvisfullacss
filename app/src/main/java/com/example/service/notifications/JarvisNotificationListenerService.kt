package com.example.service.notifications

import android.app.Notification
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.data.local.JarvisDatabase
import com.example.data.local.NotificationRecordEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Real NotificationListenerService capturing notifications (only when user grants access)
 * and supporting confirmed replies via Android RemoteInput.
 */
class JarvisNotificationListenerService : NotificationListenerService() {

    private val scope = CoroutineScope(Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName == packageName) return
        val notif = sbn.notification ?: return
        val extras = notif.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return

        // Cache reply action if present
        notif.actions?.firstOrNull { act ->
            act.remoteInputs?.isNotEmpty() == true
        }?.let { replyAct ->
            replyActionCache[sbn.key] = replyAct
        }

        val appName = runCatching {
            val ai = packageManager.getApplicationInfo(sbn.packageName, 0)
            packageManager.getApplicationLabel(ai).toString()
        }.getOrDefault(sbn.packageName)

        val lower = "$title $text".lowercase()
        val isImportant = notif.priority >= Notification.PRIORITY_HIGH ||
            listOf("urgent", "otp", "bank", "call", "فوری", "بانک", "تایید", "تماس", "مهم").any { lower.contains(it) }

        scope.launch {
            JarvisDatabase.getInstance(applicationContext).notificationRecordDao().insert(
                NotificationRecordEntity(
                    packageName = sbn.packageName,
                    appName = appName,
                    title = title,
                    text = text,
                    isImportant = isImportant
                )
            )
        }
    }

    companion object {
        val replyActionCache = ConcurrentHashMap<String, Notification.Action>()

        fun isPermissionGranted(context: Context): Boolean {
            val enabled = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
            val flat = ComponentName(context, JarvisNotificationListenerService::class.java).flattenToString()
            return enabled.contains(flat)
        }

        fun sendReplyWithAction(context: Context, key: String, replyText: String): Boolean {
            val action = replyActionCache[key] ?: return false
            val inputs = action.remoteInputs ?: return false
            val intent = Intent()
            val bundle = Bundle()
            inputs.forEach { ri -> bundle.putCharSequence(ri.resultKey, replyText) }
            RemoteInput.addResultsToIntent(inputs, intent, bundle)
            return try {
                action.actionIntent.send(context, 0, intent)
                true
            } catch (_: Exception) {
                false
            }
        }
    }
}
