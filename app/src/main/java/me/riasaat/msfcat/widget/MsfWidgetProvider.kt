package me.riasaat.msfcat.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import me.riasaat.msfcat.R

/**
 * Home-screen widget showing the live msfrpcd connection status + session/listener counts.
 * State is written to a small prefs blob by [pushUpdate]; the widget re-renders from it.
 * Tapping the widget opens the app.
 */
class MsfWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { id -> mgr.updateAppWidget(id, buildViews(context)) }
    }

    companion object {
        private const val PREFS = "msf_widget"

        /** Persist the latest status and refresh every placed widget instance. */
        fun pushUpdate(context: Context, connected: Boolean, host: String, port: Int, sessions: Int, listeners: Int) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().apply {
                putBoolean("connected", connected)
                putString("host", host)
                putInt("port", port)
                putInt("sessions", sessions)
                putInt("listeners", listeners)
                apply()
            }
            // pushUpdate is called from a background (poller) thread; some OEM launchers drop
            // widget updates issued off the main thread, so marshal it onto the main looper.
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                try {
                    val mgr = AppWidgetManager.getInstance(context)
                    val ids = mgr.getAppWidgetIds(ComponentName(context, MsfWidgetProvider::class.java))
                    val views = buildViews(context)
                    ids.forEach { mgr.updateAppWidget(it, views) }
                } catch (_: Exception) { /* widget update is best-effort */ }
            }
        }

        private fun buildViews(context: Context): RemoteViews {
            val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val connected = p.getBoolean("connected", false)
            val host = p.getString("host", "") ?: ""
            val port = p.getInt("port", 0)
            val sessions = p.getInt("sessions", 0)
            val listeners = p.getInt("listeners", 0)

            val views = RemoteViews(context.packageName, R.layout.widget_msf_status)
            if (connected) {
                views.setTextViewText(R.id.widget_status, "Connected Â· $host:$port")
                views.setTextColor(R.id.widget_status, 0xFF99E09B.toInt())
                views.setTextViewText(R.id.widget_counts, "$sessions session(s) Â· $listeners listener(s)")
            } else {
                views.setTextViewText(R.id.widget_status, "Disconnected")
                views.setTextColor(R.id.widget_status, 0xFFE57373.toInt())
                views.setTextViewText(R.id.widget_counts, "Tap to open")
            }

            val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
                ?.apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP }
                ?: Intent()
            val pi = PendingIntent.getActivity(
                context, 0, launch,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pi)
            return views
        }
    }
}

