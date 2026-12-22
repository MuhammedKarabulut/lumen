package com.lumen.ai.core

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.StatFs
import java.io.File

data class DeviceProfile(
    val totalRamGb: Double,
    val availRamGb: Double,
    val cores: Int,
    val abi: String,
    val sdk: Int,
    val freeStorageGb: Double,
    val manufacturer: String,
    val model: String,
    /** /proc/cpuinfo Features satırından: int8 matris çarpımı (en büyük kazanç). */
    val hasI8mm: Boolean = false,
    val hasDotProd: Boolean = false,
    val hasBf16: Boolean = false,
    /** Kapasitesi yüksek ("büyük") çekirdek sayısı; heterojen cihazlarda decode için ideal üst sınır. */
    val perfCores: Int = 0
) {
    val isArm64: Boolean get() = abi.contains("arm64")

    /** Decode için önerilen iş parçacığı: büyük çekirdeklere hapsedilmiş gibi davranır. */
    val recommendedDecodeThreads: Int
        get() = when {
            perfCores > 0 -> perfCores.coerceIn(2, 6)
            else -> (cores - 2).coerceIn(2, 6)
        }

    /** Prefill için önerilen iş parçacığı: hesaplama sınırı var, tüm çekirdekler kullanılabilir. */
    val recommendedBatchThreads: Int
        get() = cores.coerceIn(2, 8)

    /** 0..100 arası, cihazın yerel model çalıştırma gücü. */
    val score: Int
        get() {
            val ramScore = ((totalRamGb - 2.0) / 10.0).coerceIn(0.0, 1.0) * 56.0
            val coreScore = ((cores - 2) / 6.0).coerceIn(0.0, 1.0) * 20.0
            val storageScore = (freeStorageGb / 12.0).coerceIn(0.0, 1.0) * 8.0
            val archScore = when {
                hasI8mm -> 10.0
                hasDotProd -> 8.0
                isArm64 -> 5.0
                else -> 0.0
            }
            val bf16Bonus = if (hasBf16) 6.0 else 0.0
            return (ramScore + coreScore + storageScore + archScore + bf16Bonus).toInt().coerceIn(1, 100)
        }

    val ramLabel: String get() = formatGb(totalRamGb)
    val freeStorageLabel: String get() = formatGb(freeStorageGb)

    /** Ayarlar ekranında gösterilecek kısa CPU özeti. */
    val cpuLabel: String get() = buildString {
        append("$cores çekirdek")
        if (hasI8mm) append(" · i8mm")
        if (hasDotProd) append(" · dotprod")
        if (hasBf16) append(" · bf16")
    }

    companion object {
        fun formatGb(value: Double): String {
            val rounded = Math.round(value * 10) / 10.0
            return if (rounded >= 10) "${rounded.toInt()} GB" else "${rounded.toString().replace('.', ',')} GB"
        }
    }
}

object DeviceProfiler {

    private fun cpuFeatures(): Set<String> = try {
        File("/proc/cpuinfo").useLines { lines ->
            lines.firstOrNull { it.startsWith("Features") }
                ?.removePrefix("Features")?.trim()
                ?.split(Regex("\\s+"))?.toSet()
                ?: emptySet()
        }
    } catch (_: Exception) {
        emptySet()
    }

    /** cpu_capacity >= 600 olan çekirdekler "büyük" sayılır (küçükler genelde 200-500). */
    private fun perfCoreCount(cores: Int): Int {
        var perf = 0
        for (i in 0 until cores) {
            val cap = try {
                File("/sys/devices/system/cpu/cpu$i/cpu_capacity").readText().trim().toIntOrNull() ?: 0
            } catch (_: Exception) {
                0
            }
            if (cap >= 600) perf++
        }
        return perf
    }

    fun scan(context: Context): DeviceProfile {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        val totalGb = mi.totalMem.toDouble() / (1024.0 * 1024.0 * 1024.0)
        val availGb = mi.availMem.toDouble() / (1024.0 * 1024.0 * 1024.0)
        val freeStorage = try {
            val stat = StatFs(context.filesDir.absolutePath)
            stat.availableBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
        } catch (_: Exception) {
            0.0
        }
        val cores = Runtime.getRuntime().availableProcessors()
        val features = cpuFeatures()
        return DeviceProfile(
            totalRamGb = totalGb,
            availRamGb = availGb,
            cores = cores,
            abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown",
            sdk = Build.VERSION.SDK_INT,
            freeStorageGb = freeStorage,
            manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercase() },
            model = Build.MODEL,
            hasI8mm = features.contains("i8mm"),
            hasDotProd = features.contains("asimddp"),
            hasBf16 = features.contains("bf16"),
            perfCores = perfCoreCount(cores)
        )
    }

    fun modelsDir(context: Context): File {
        val dir = File(context.filesDir, "models")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }
}
