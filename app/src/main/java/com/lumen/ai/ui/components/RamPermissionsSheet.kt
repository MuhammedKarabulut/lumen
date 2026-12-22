package com.lumen.ai.ui.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lumen.ai.core.DeviceProfile
import com.lumen.ai.core.RamPermissions
import com.lumen.ai.engine.EngineState
import com.lumen.ai.ui.theme.LocalAccent
import com.lumen.ai.ui.theme.TextMuted
import com.lumen.ai.ui.theme.TextPrimary
import com.lumen.ai.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RamPermissionsSheet(
    device: DeviceProfile?,
    engineState: EngineState,
    ramStatus: String?,
    onCleanRam: () -> Unit,
    onRefreshDevice: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val accent = LocalAccent.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var perms by remember { mutableStateOf(RamPermissions.inspect(context)) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                perms = RamPermissions.inspect(context)
                onRefreshDevice()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        perms = RamPermissions.inspect(context)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0D1017),
        dragHandle = null
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            Box(
                Modifier
                    .padding(top = 10.dp, bottom = 14.dp)
                    .size(width = 44.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.18f))
                    .align(Alignment.CenterHorizontally)
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Memory, null, tint = accent.primary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("RAM Temizleme & İzinler", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
                    Text(
                        device?.let {
                            "Boşta ${DeviceProfile.formatGb(it.availRamGb)} / ${it.ramLabel}"
                        } ?: "Bellek ölçülüyor…",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Canlı RAM doluluk çubuğu
            if (device != null && device.totalRamGb > 0.1) {
                val usedRatio = ((device.totalRamGb - device.availRamGb) / device.totalRamGb)
                    .toFloat().coerceIn(0.05f, 1f)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.045f))
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                        .padding(14.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = when (engineState) {
                                is EngineState.Ready -> "Bellekte yüklü: ${engineState.modelName}"
                                is EngineState.Loading -> "Model yükleniyor: ${engineState.modelName}"
                                else -> "Aktif model bellekte değil"
                            },
                            color = TextPrimary,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "%${(usedRatio * 100).toInt()} dolu",
                            color = if (usedRatio > 0.8f) Color(0xFFFFB86B) else accent.secondary,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.09f))
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(usedRatio)
                                .height(6.dp)
                                .clip(CircleShape)
                                .background(Brush.horizontalGradient(listOf(accent.primary, accent.secondary)))
                        )
                    }
                    if (!ramStatus.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(ramStatus, color = accent.secondary, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            // Ana RAM temizle butonu
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.horizontalGradient(listOf(accent.primary, accent.secondary)))
                    .clickable { onCleanRam() }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Rounded.CleaningServices, null, tint = Color(0xFF0B0C14), modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    "RAM'i Şimdi Temizle",
                    color = Color(0xFF0B0C14),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(Modifier.height(18.dp))
            SectionLabel("Yetki ve İzinler")
            Spacer(Modifier.height(10.dp))

            PermissionRow(
                icon = Icons.Rounded.Shield,
                title = "Arka Plan Bellek Temizliği",
                subtitle = "Uygulamanın kendi arka plan süreçlerini ve model belleğini boşaltma yetkisi.",
                granted = perms.killBackgroundGranted,
                actionLabel = "Ayarlar",
                onAction = { RamPermissions.openAppDetails(context) }
            )
            Spacer(Modifier.height(8.dp))

            PermissionRow(
                icon = Icons.Rounded.BatteryChargingFull,
                title = "Pil Optimizasyonu İstisnası",
                subtitle = "Büyük yapay zekâ modelleri çalışırken sistemin Lumen'i kapatmasını önler.",
                granted = perms.ignoreBatteryOptimizations,
                actionLabel = "İzin Ver",
                onAction = { RamPermissions.openBatteryOptimizationRequest(context) }
            )
            Spacer(Modifier.height(8.dp))

            PermissionRow(
                icon = Icons.Rounded.Memory,
                title = "Kullanım ve Bellek Erişimi",
                subtitle = "Android sistem kullanım/bellek erişim yetkisi (isteğe bağlı).",
                granted = perms.usageStatsGranted,
                actionLabel = "İzin Aç",
                onAction = { RamPermissions.openUsageAccessSettings(context) }
            )
            Spacer(Modifier.height(8.dp))

            PermissionRow(
                icon = Icons.Rounded.Notifications,
                title = "Bildirim İzni",
                subtitle = "Büyük model indirme ilerlemesini arka planda göstermek için.",
                granted = perms.notificationsGranted,
                actionLabel = "İzin Ver",
                onAction = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        RamPermissions.openAppDetails(context)
                    }
                }
            )

            Spacer(Modifier.height(14.dp))
            // Samsung Cihaz Bakımı / Sistem RAM kısayolu
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.05f))
                    .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(16.dp))
                    .clickable { RamPermissions.openSystemMemoryCleaner(context) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Bolt, null, tint = accent.secondary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Sistem RAM Temizliği (Cihaz Bakımı)", color = TextPrimary, style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Android güvenlik gereği diğer uygulamaların RAM'ini yalnızca Cihaz Bakımı kapatabilir.",
                        color = TextMuted,
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 11.5.sp
                    )
                }
                Spacer(Modifier.width(8.dp))
                Icon(Icons.Rounded.OpenInNew, null, tint = TextSecondary, modifier = Modifier.size(16.dp))
            }

            Spacer(Modifier.height(22.dp))
        }
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    val accent = LocalAccent.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(Color.White.copy(alpha = 0.04f))
            .border(
                1.dp,
                if (granted) accent.secondary.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.08f),
                RoundedCornerShape(15.dp)
            )
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            null,
            tint = if (granted) accent.secondary else TextSecondary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = TextPrimary, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = TextMuted, style = MaterialTheme.typography.bodySmall, fontSize = 11.sp)
        }
        Spacer(Modifier.width(8.dp))
        if (granted) {
            Row(
                Modifier
                    .clip(CircleShape)
                    .background(accent.secondary.copy(alpha = 0.14f))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.CheckCircle, null, tint = accent.secondary, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
                Text("Verildi", color = accent.secondary, style = MaterialTheme.typography.labelSmall)
            }
        } else {
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(accent.primary.copy(alpha = 0.18f))
                    .border(1.dp, accent.primary.copy(alpha = 0.45f), CircleShape)
                    .clickable { onAction() }
                    .padding(horizontal = 11.dp, vertical = 6.dp)
            ) {
                Text(actionLabel, color = accent.primary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
