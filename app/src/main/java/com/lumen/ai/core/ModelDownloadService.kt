package com.lumen.ai.core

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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class ModelDownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val modelId = intent?.getStringExtra(EXTRA_MODEL_ID)
        val spec = ModelCatalog.byId(modelId)
        if (spec == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        startForeground(NOTIFICATION_ID, buildNotification(spec, 0, 0, true))

        job?.cancel()
        job = scope.launch {
            launch {
                AppGraph.models.download.collect { state ->
                    if (state != null && state.modelId == spec.id) {
                        when (state.status) {
                            DownloadStatus.RUNNING ->
                                notify(buildNotification(spec, state.bytes, state.total, true))
                            DownloadStatus.DONE -> {
                                notify(buildNotification(spec, state.total, state.total, false, done = true))
                                stopForeground(false)
                                stopSelf()
                            }
                            DownloadStatus.FAILED, DownloadStatus.CANCELLED -> {
                                stopForeground(true)
                                stopSelf()
                            }
                        }
                    }
                }
            }
            AppGraph.models.performDownload(spec)
        }
        return START_NOT_STICKY
    }

    private fun notify(notification: Notification) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, notification)
    }

    private fun buildNotification(
        spec: ModelSpec,
        bytes: Long,
        total: Long,
        ongoing: Boolean,
        done: Boolean = false
    ): Notification {
        val intent = Intent(this, MainActivity::class.java)
        val pending = PendingIntent.getActivity(
            this, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (done) "${spec.displayName} hazır" else "${spec.displayName} indiriliyor")
            .setContentText(
                if (done) "Artık tamamen çevrimdışı çalışabilirsin."
                else "${formatBytes(bytes)} / ${formatBytes(total)}"
            )
            .setOngoing(ongoing)
            .setOnlyAlertOnce(true)
            .setContentIntent(pending)
            .setPriority(NotificationCompat.PRIORITY_LOW)

        if (!done && total > 0) {
            builder.setProgress(1000, ((bytes * 1000) / total).toInt().coerceIn(0, 1000), false)
        }
        return builder.build()
    }

    private fun formatBytes(value: Long): String {
        val gb = value / 1_000_000_000.0
        return if (gb >= 1.0) String.format("%.1f GB", gb).replace('.', ',')
        else "${Math.round(value / 1_000_000.0)} MB"
    }

    override fun onDestroy() {
        job?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_MODEL_ID = "model_id"
        const val CHANNEL_ID = "model_download"
        const val NOTIFICATION_ID = 42

        fun createChannel(context: Context) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Model indirme",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Yapay zekâ modeli indirilirken gösterilir."
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }
}
