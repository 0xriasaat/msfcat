package me.riasaat.msfcat.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

/**
 * Lightweight notification helper for the lab console: an ongoing "connection status"
 * notification while connected to msfrpcd, plus a one-shot alert when a new session opens.
 * Channels are created once; posting is best-effort (no-ops without POST_NOTIFICATIONS on 33+).
 */
object AppNotifications {

    private const val CHANNEL_STATUS = "msf_status"
    private const val CHANNEL_ALERTS = "msf_alerts"
    /** Foreground-service status notification id (the service owns this notification). */
    const val NOTIF_STATUS_ID = 1001
    private const val NOTIF_SESSION_BASE = 2000

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_STATUS, "Connection status", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Ongoing msfrpcd connection state"
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERTS, "Session alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Alerts when a new session opens"
            }
        )
    }

    private fun openAppIntent(context: Context): PendingIntent {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP }
            ?: Intent()
        return PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Build the ongoing status notification (used by the foreground ConnectionService). */
    fun buildStatusNotification(context: Context, host: String, port: Int, sessions: Int, listeners: Int): Notification =
        NotificationCompat.Builder(context, CHANNEL_STATUS)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle("Connected Â· $host:$port")
            .setContentText("$sessions session(s) Â· $listeners listener(s)")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent(context))
            .build()

    /** One-shot alert when a new session opens. */
    fun showNewSession(context: Context, sessionId: String, type: String, ip: String) {
        val notif = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle("New session #$sessionId")
            .setContentText("$type session opened on $ip")
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openAppIntent(context))
            .build()
        safeNotify(context, NOTIF_SESSION_BASE + (sessionId.toIntOrNull() ?: 0), notif)
    }

    private fun safeNotify(context: Context, id: Int, notification: Notification) {
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS not granted on API 33+; ignore.
        }
    }
}

