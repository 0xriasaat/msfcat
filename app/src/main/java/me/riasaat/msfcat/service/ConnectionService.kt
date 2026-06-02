package me.riasaat.msfcat.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import me.riasaat.msfcat.data.AppNotifications
import me.riasaat.msfcat.data.MsfRepository

/**
 * Foreground service that keeps the process (and thus the msfrpcd connection + polling) alive
 * while connected, and owns the ongoing status notification. Started/stopped by
 * [MsfRepository] on connect/disconnect via [start]/[stop]; [start] is also used to refresh the
 * notification with updated session/listener counts.
 */
class ConnectionService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }
        AppNotifications.ensureChannel(this)
        val cfg = MsfRepository.serverConfig.value
        val notif = AppNotifications.buildStatusNotification(
            this, cfg.host, cfg.port,
            MsfRepository.activeSessions.value.size,
            MsfRepository.listeners.value.size
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(AppNotifications.NOTIF_STATUS_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(AppNotifications.NOTIF_STATUS_ID, notif)
        }
        // Don't auto-restart if the OS kills us â€” the in-memory RPC session would be gone anyway.
        return START_NOT_STICKY
    }

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION") stopForeground(true)
        }
    }

    companion object {
        private const val ACTION_STOP = "me.riasaat.msfcat.service.STOP"

        /** Start the FGS (or refresh its notification if already running). */
        fun start(context: Context) {
            val intent = Intent(context, ConnectionService::class.java)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: Exception) {
                // e.g. background-start restrictions; the status simply won't be foreground.
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, ConnectionService::class.java).apply { action = ACTION_STOP }
            try { context.startService(intent) } catch (_: Exception) {}
        }
    }
}

