package com.lumen.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumen.ai.AppUiState
import com.lumen.ai.AppViewModel
import com.lumen.ai.BuildConfig
import com.lumen.ai.core.ModelCatalog
import com.lumen.ai.ui.components.GlassCard
import com.lumen.ai.ui.components.LumenOrb
import com.lumen.ai.ui.components.RamPermissionsSheet
import com.lumen.ai.ui.components.SectionLabel
import com.lumen.ai.ui.components.WebServerSheet
import com.lumen.ai.ui.theme.Accents
import com.lumen.ai.ui.theme.Danger
import com.lumen.ai.ui.theme.LocalAccent
import com.lumen.ai.ui.theme.TextMuted
import com.lumen.ai.ui.theme.TextPrimary
import com.lumen.ai.ui.theme.TextSecondary

private data class ToneItem(val id: String, val label: String)

private val toneItems = listOf(
    ToneItem("samimi", "Samimi"),
    ToneItem("dengeli", "Dengeli"),
    ToneItem("profesyonel", "Profesyonel"),
    ToneItem("yaratici", "Yaratıcı")
)

@Composable
fun SettingsScreen(state: AppUiState, vm: AppViewModel, onOpenModels: () -> Unit) {
    val accent = LocalAccent.current
    var editProfile by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var showRamSheet by remember { mutableStateOf(false) }
    var showWebSheet by remember { mutableStateOf(false) }

    val spec = state.activeSpec
    val defaultCtx = spec?.defaultCtx ?: 2048
    val currentCtx = state.prefs.ctxOverride.takeIf { it > 0 } ?: defaultCtx
    val currentThreads = state.threadsFor(state.device)

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(18.dp))
        Text("Ayarlar", style = MaterialTheme.typography.headlineLarge, color = TextPrimary)
        Spacer(Modifier.height(6.dp))
        Text(
            "Asistanını kendine göre şekillendir. Her şey bu cihazda saklanır.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )

        Spacer(Modifier.height(20.dp))
        GlassCard(onClick = { editProfile = true }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LumenOrb(size = 52.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(state.prefs.greetingName, color = TextPrimary, style = MaterialTheme.typography.titleLarge)
                    Text(
                        "${state.prefs.safeAssistantName} · ${toneItems.firstOrNull { it.id == state.prefs.tone }?.label ?: "Samimi"}",
                        color = TextMuted,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Icon(Icons.Rounded.Edit, null, tint = TextSecondary, modifier = Modifier.size(18.dp))
            }
        }

        Spacer(Modifier.height(12.dp))
        GlassCard(
            onClick = onOpenModels,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Memory, null, tint = accent.secondary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Aktif model", color = TextMuted, style = MaterialTheme.typography.labelSmall)
                    Text(
                        spec?.displayName ?: "Henüz seçilmedi",
                        color = TextPrimary,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Text(
                    spec?.sizeLabel ?: "Seç",
                    color = accent.primary,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }

        Spacer(Modifier.height(22.dp))
        SectionLabel("Kişilik")
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            toneItems.take(2).forEach { item ->
                TonePill(item.label, state.prefs.tone == item.id, Modifier.weight(1f)) { vm.setTone(item.id) }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            toneItems.drop(2).forEach { item ->
                TonePill(item.label, state.prefs.tone == item.id, Modifier.weight(1f)) { vm.setTone(item.id) }
            }
        }

        Spacer(Modifier.height(22.dp))
        SectionLabel("Görünüm")
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Accents.forEach { a ->
                val selected = a.id == state.prefs.accentId
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(a.primary, a.secondary)))
                            .then(
                                if (selected) Modifier.border(2.dp, Color.White.copy(alpha = 0.9f), CircleShape)
                                else Modifier
                            )
                            .clickable { vm.setAccent(a.id) }
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        a.label,
                        color = if (selected) TextPrimary else TextMuted,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 8.5.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        SectionLabel("Motor")
        Spacer(Modifier.height(10.dp))
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Memory, null, tint = accent.primary, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(9.dp))
                Text("Bağlam penceresi", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.weight(1f))
                Text("$currentCtx token", color = accent.secondary, style = MaterialTheme.typography.labelLarge)
            }
            Text(
                "Modelin aynı anda hatırlayabileceği metin miktarı. Yüksek değer daha fazla RAM kullanır.",
                color = TextMuted,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(4.dp))
            Slider(
                value = currentCtx.toFloat(),
                onValueChange = { vm.setCtx((it / 512).toInt() * 512) },
                valueRange = 1024f..4096f,
                steps = 5,
                colors = SliderDefaults.colors(
                    thumbColor = accent.primary,
                    activeTrackColor = accent.primary,
                    inactiveTrackColor = Color.White.copy(alpha = 0.12f)
                )
            )

            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Bolt, null, tint = accent.secondary, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(9.dp))
                Text("İş parçacığı", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.weight(1f))
                Text("$currentThreads çekirdek", color = accent.secondary, style = MaterialTheme.typography.labelLarge)
            }
            Text(
                "Daha fazla çekirdek daha hızlı yanıt demek; pil tüketimini artırır.",
                color = TextMuted,
                style = MaterialTheme.typography.bodySmall
            )
            Slider(
                value = currentThreads.toFloat(),
                onValueChange = { vm.setThreads(it.toInt().coerceIn(2, 8)) },
                valueRange = 2f..8f,
                steps = 5,
                colors = SliderDefaults.colors(
                    thumbColor = accent.secondary,
                    activeTrackColor = accent.secondary,
                    inactiveTrackColor = Color.White.copy(alpha = 0.12f)
                )
            )
        }

        Spacer(Modifier.height(24.dp))
        SectionLabel("Hız modu")
        Spacer(Modifier.height(10.dp))
        GlassCard {
            SpeedToggle(
                title = "KV önbelleği Q8",
                subtitle = "Sohbet belleğini yarı RAM ile tutar; model ağırlıklarına daha çok sayfa önbelleği kalır.",
                checked = state.prefs.kvQuant,
                accent = accent.primary
            ) { vm.setKvQuant(it) }
            Spacer(Modifier.height(14.dp))
            SpeedToggle(
                title = "Flash Attention",
                subtitle = "Dikkat hesabını blok blok yapar; özellikle uzun sohbetlerde istem işleme hızlanır.",
                checked = state.prefs.flashAttn,
                accent = accent.primary
            ) { vm.setFlashAttn(it) }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Memory, null, tint = accent.secondary, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(9.dp))
                Column {
                    Text(
                        state.device?.let { "${it.manufacturer} ${it.model} · ${it.cpuLabel}" } ?: "Cihaz algılanamadı",
                        color = TextPrimary,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "Önerilen: ${state.threadsFor(state.device)} decode / ${state.batchThreadsFor(state.device)} prefill iş parçacığı · ubatch ${state.ubatchFor(state.device)}",
                        color = TextMuted,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        SectionLabel("Yerel Web Yayını (LAN)")
        Spacer(Modifier.height(10.dp))
        GlassCard(onClick = { showWebSheet = true }) {
            SpeedToggle(
                title = "Web sohbet sayfasını yayınla",
                subtitle = if (state.webServer.running) {
                    "Aktif: ${state.webServer.primaryUrl} (dokunup adresi kopyala veya tarayıcıda aç)"
                } else {
                    "Aynı Wi-Fi ağındaki bilgisayar/tabletlerden Lumen arayüzüne eriş."
                },
                checked = state.prefs.webServerEnabled,
                accent = accent.secondary
            ) { vm.setWebServerEnabled(it) }
        }

        Spacer(Modifier.height(24.dp))
        SectionLabel("Bellek")
        Spacer(Modifier.height(10.dp))
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Memory, null, tint = accent.primary, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Text("Kullanılabilir RAM", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        state.device?.let {
                            "${com.lumen.ai.core.DeviceProfile.formatGb(it.availRamGb)} / ${it.ramLabel} boşta"
                        } ?: "—",
                        color = TextMuted,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "Modeli bellekten kaldırır ve Lumen'in arka plan süreçlerini kapatır; " +
                    "büyük modeller için gigabaytlarca alan açar. Diğer uygulamaların RAM'ini " +
                    "Android yalnızca sistem üzerinden yönetir (Cihaz Bakımı).",
                color = TextMuted,
                style = MaterialTheme.typography.bodySmall
            )
            if (state.ramStatus != null) {
                Spacer(Modifier.height(8.dp))
                Text(state.ramStatus, color = accent.primary, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(12.dp))
            GlassCard(onClick = { vm.cleanRam() }, contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Bolt, null, tint = accent.secondary, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(9.dp))
                    Text("RAM'i Boşalt", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                }
            }
            Spacer(Modifier.height(8.dp))
            GlassCard(onClick = { showRamSheet = true }, contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Shield, null, tint = accent.primary, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(9.dp))
                    Text("RAM İzinleri & Cihaz Bakımı", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        SectionLabel("Gizlilik")
        Spacer(Modifier.height(10.dp))
        GlassCard {
            PrivacyRow(Icons.Rounded.WifiOff, "İnternet gerekmez", "Model indikten sonra uygulama çevrimdışı çalışır.")
            Spacer(Modifier.height(12.dp))
            PrivacyRow(Icons.Rounded.Lock, "Veri cihazdan çıkmaz", "Sohbetler, isim ve tercihler yalnızca telefonda tutulur.")
            Spacer(Modifier.height(12.dp))
            PrivacyRow(Icons.Rounded.Person, "Hesap yok", "Kayıt, e-posta veya giriş gerekmez.")
        }

        Spacer(Modifier.height(24.dp))
        SectionLabel("Veri")
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Danger.copy(alpha = 0.08f))
                .border(1.dp, Danger.copy(alpha = 0.18f), RoundedCornerShape(18.dp))
                .clickable { confirmClear = true }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.DeleteOutline, null, tint = Danger, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Text("Sohbet geçmişini temizle", color = Danger, style = MaterialTheme.typography.titleMedium)
        }

        Spacer(Modifier.height(26.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Text("Lumen ${BuildConfig.VERSION_NAME}", color = TextMuted, style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                "llama.cpp · GGUF · ${spec?.family ?: "model yok"}",
                color = TextMuted,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 9.sp
            )
        }
        Spacer(Modifier.height(28.dp))
    }

    if (showWebSheet) {
        WebServerSheet(
            enabled = state.prefs.webServerEnabled,
            server = state.webServer,
            onToggle = { vm.setWebServerEnabled(it) },
            onRefresh = { vm.refreshWebServer() },
            onDismiss = { showWebSheet = false }
        )
    }

    if (showRamSheet) {
        RamPermissionsSheet(
            device = state.device,
            engineState = state.engine,
            ramStatus = state.ramStatus,
            onCleanRam = { vm.cleanRam() },
            onRefreshDevice = { vm.refreshDeviceInfo() },
            onDismiss = { showRamSheet = false }
        )
    }

    if (editProfile) {
        ProfileDialog(
            name = state.prefs.userName,
            assistant = state.prefs.safeAssistantName,
            onDismiss = { editProfile = false },
            onSave = { name, assistant ->
                vm.setUserName(name)
                vm.setAssistantName(assistant)
                editProfile = false
            }
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = Color(0xFF12141D),
            title = { Text("Sohbet silinsin mi?", color = TextPrimary) },
            text = {
                Text(
                    "Bu cihazdaki tüm konuşma geçmişi kalıcı olarak silinir.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.newChat()
                    confirmClear = false
                }) { Text("Sil", color = Danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Vazgeç", color = TextSecondary) }
            }
        )
    }
}

@Composable
private fun TonePill(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val accent = LocalAccent.current
    Box(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (selected) accent.primary.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.04f)
            )
            .border(
                1.dp,
                if (selected) accent.primary.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.07f),
                RoundedCornerShape(14.dp)
            )
            .clickable { onClick() }
            .padding(vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (selected) TextPrimary else TextSecondary,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

@Composable
private fun SpeedToggle(
    title: String,
    subtitle: String,
    checked: Boolean,
    accent: androidx.compose.ui.graphics.Color,
    onChange: (Boolean) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = TextPrimary, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = TextMuted, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = accent,
                checkedTrackColor = accent.copy(alpha = 0.35f),
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = Color.White.copy(alpha = 0.10f)
            )
        )
    }
}

@Composable
private fun PrivacyRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = TextSecondary, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(11.dp))
        Column {
            Text(title, color = TextPrimary, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, color = TextMuted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun ProfileDialog(
    name: String,
    assistant: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    val accent = LocalAccent.current
    var nameValue by remember { mutableStateOf(name) }
    var assistantValue by remember { mutableStateOf(assistant) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF12141D),
        title = { Text("Profilini düzenle", color = TextPrimary) },
        text = {
            Column {
                OutlinedTextField(
                    value = nameValue,
                    onValueChange = { nameValue = it },
                    label = { Text("Adın", color = TextMuted) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accent.primary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.12f),
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        cursorColor = accent.primary,
                        focusedLabelColor = accent.primary
                    )
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = assistantValue,
                    onValueChange = { assistantValue = it },
                    label = { Text("Asistanın adı", color = TextMuted) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accent.primary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.12f),
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        cursorColor = accent.primary,
                        focusedLabelColor = accent.primary
                    )
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(nameValue, assistantValue) }) {
                Text("Kaydet", color = accent.primary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Vazgeç", color = TextSecondary) }
        }
    )
}
