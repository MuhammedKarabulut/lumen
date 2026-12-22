package com.lumen.ai.core

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.core.content.ContextCompat

data class RamPermissionSnapshot(
    val killBackgroundGranted: Boolean,
    val notificationsGranted: Boolean,
    val ignoreBatteryOptimizations: Boolean,
    val usageStatsGranted: Boolean
)

object RamPermissions {

    fun inspect(context: Context): RamPermissionSnapshot = RamPermissionSnapshot(
        killBackgroundGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.KILL_BACKGROUND_PROCESSES
        ) == PackageManager.PERMISSION_GRANTED,
        notificationsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        },
        ignoreBatteryOptimizations = runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            pm.isIgnoringBatteryOptimizations(context.packageName)
        }.getOrDefault(false),
        usageStatsGranted = hasUsageStats(context)
    )

    private fun hasUsageStats(context: Context): Boolean = runCatching {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        mode == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    fun openBatteryOptimizationRequest(context: Context) {
        val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        launchFirstAvailable(context, direct, fallback, appDetailsIntent(context))
    }

    fun openUsageAccessSettings(context: Context) {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        launchFirstAvailable(context, intent, appDetailsIntent(context))
    }

    /**
     * Samsung Cihaz Bakımı (Device Care) veya Android Bellek/Depolama ayarlarını açar.
     * Android 14+ üzerinde diğer uygulamaların RAM'ini yalnızca sistem ekranı boşaltabilir.
     */
    fun openSystemMemoryCleaner(context: Context) {
        val pm = context.packageManager
        val samsungDeviceCare = pm.getLaunchIntentForPackage("com.samsung.android.lool")?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val samsungSm = pm.getLaunchIntentForPackage("com.samsung.android.sm_cn")?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val memorySettings = Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        launchFirstAvailable(
            context,
            samsungDeviceCare,
            samsungSm,
            memorySettings,
            appDetailsIntent(context)
        )
    }

    fun openAppDetails(context: Context) {
        launchFirstAvailable(context, appDetailsIntent(context))
    }

    private fun appDetailsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    private fun launchFirstAvailable(context: Context, vararg intents: Intent?) {
        for (intent in intents) {
            if (intent == null) continue
            val ok = runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (ok) return
        }
    }
}
