package com.lumen.ai.server

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.lumen.ai.MainActivity
import com.lumen.ai.R
import com.lumen.ai.core.AppGraph

/**
 * Yerel web sunucusunu uygulama arka plandayken de canlı tutan hafif servis.
 * Bildirim çubuğunda aynı ağdaki cihazlardan açılacak LAN adresini gösterir.
 */
class WebServerService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            AppGraph.webServer.stop()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        AppGraph.webServer.start(DEFAULT_PORT)
        val url = AppGraph.webServer.state.value.primaryUrl
        startForeground(NOTIFICATION_ID, buildNotification(url))
        return START_STICKY
    }

    override fun onDestroy() {
        AppGraph.webServer.stop()
        super.onDestroy()
    }

    private fun buildNotification(url: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val pending = PendingIntent.getActivity(
            this, 10, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Lumen Web Yayını açık")
            .setContentText("Aynı ağdan eriş: $url")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pending)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        const val DEFAULT_PORT = 8080
        const val ACTION_START = "com.lumen.ai.WEB_START"
        const val ACTION_STOP = "com.lumen.ai.WEB_STOP"
        const val CHANNEL_ID = "lumen_web_server"
        const val NOTIFICATION_ID = 43

        fun createChannel(context: Context) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Yerel Web Yayını",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Aynı Wi-Fi ağından Lumen sohbet sayfasına erişim."
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }

        fun start(context: Context) {
            val intent = Intent(context, WebServerService::class.java).setAction(ACTION_START)
            runCatching { context.startForegroundService(intent) }
                .onFailure { AppGraph.webServer.start(DEFAULT_PORT) }
        }

        fun stop(context: Context) {
            AppGraph.webServer.stop()
            val intent = Intent(context, WebServerService::class.java).setAction(ACTION_STOP)
            runCatching { context.stopService(intent) }
        }
    }
}
