package com.lumen.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumen.ai.AppUiState
import com.lumen.ai.AppViewModel
import com.lumen.ai.core.DeviceProfile
import com.lumen.ai.core.DownloadStatus
import com.lumen.ai.core.ModelCatalog
import com.lumen.ai.core.ModelSpec
import com.lumen.ai.ui.components.GlassCard
import com.lumen.ai.ui.components.ProgressRing
import com.lumen.ai.ui.components.SectionLabel
import com.lumen.ai.ui.theme.LocalAccent
import com.lumen.ai.ui.theme.TextMuted
import com.lumen.ai.ui.theme.TextPrimary
import com.lumen.ai.ui.theme.TextSecondary

private data class ModelFilter(val id: String, val label: String)

private val modelFilters = listOf(
    ModelFilter("all", "Tümü"),
    ModelFilter("vision", "Görsel (Vision)"),
    ModelFilter("moe", "MoE / Strata"),
    ModelFilter("deepseek", "DeepSeek"),
    ModelFilter("flash", "Flash & Hızlı"),
    ModelFilter("qwen", "Qwen"),
    ModelFilter("other", "Gemma & Diğer"),
    ModelFilter("installed", "İndirilenler")
)

@Composable
fun ModelsScreen(state: AppUiState, vm: AppViewModel) {
    val device = state.device
    val accent = LocalAccent.current
    var pendingDelete by remember { mutableStateOf<ModelSpec?>(null) }
    var selectedFilter by rememberSaveable { mutableStateOf("all") }
    var query by rememberSaveable { mutableStateOf("") }

    val filtered = remember(selectedFilter, query, state.installed) {
        val base = when (selectedFilter) {
            "vision" -> ModelCatalog.all.filter { it.supportsVision }
            "moe" -> ModelCatalog.all.filter { it.isMoE }
            "deepseek" -> ModelCatalog.all.filter { it.category == "deepseek" }
            "flash" -> ModelCatalog.all.filter { it.isFlash }
            "qwen" -> ModelCatalog.all.filter { it.category == "qwen" || it.id.startsWith("qwen") }
            "other" -> ModelCatalog.all.filter { it.category == "other" || it.id.startsWith("gemma") || it.id.startsWith("gpt-oss") || it.id.startsWith("nemotron") || it.id.startsWith("lfm2") || it.id.startsWith("olmoe") || it.id.startsWith("glm") }
            "installed" -> ModelCatalog.all.filter { state.installed.containsKey(it.id) }
            else -> ModelCatalog.all
        }
        val q = query.trim().lowercase()
        if (q.isEmpty()) base else base.filter {
            it.displayName.lowercase().contains(q) ||
                it.family.lowercase().contains(q) ||
                it.tier.lowercase().contains(q) ||
                it.quant.lowercase().contains(q) ||
                it.tagline.lowercase().contains(q)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 18.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text("Modeller", style = MaterialTheme.typography.headlineLarge, color = TextPrimary)
                Spacer(Modifier.height(6.dp))
                Text(
                    "${ModelCatalog.all.size} doğrulanmış yerel model · MoE, DeepSeek, Flash, Qwen, Gemma ve daha fazlası.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                Spacer(Modifier.height(16.dp))
                CapabilityHero(device = device, recommended = state.recommended)
                Spacer(Modifier.height(16.dp))

                // Arama kutusu
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.05f))
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Search, null, tint = TextMuted, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                "Model ara (DeepSeek, MoE, Flash, Gemma, 30B…)",
                                color = TextMuted,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it.take(40) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
                            cursorBrush = SolidColor(accent.primary),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (query.isNotEmpty()) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Temizle",
                            tint = TextSecondary,
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .clickable { query = "" }
                                .padding(3.dp)
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Kategori filtre çipleri
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    modelFilters.forEach { filter ->
                        val selected = selectedFilter == filter.id
                        val count = when (filter.id) {
                            "all" -> ModelCatalog.all.size
                            "vision" -> ModelCatalog.all.count { it.supportsVision }
                            "moe" -> ModelCatalog.all.count { it.isMoE }
                            "deepseek" -> ModelCatalog.all.count { it.category == "deepseek" }
                            "flash" -> ModelCatalog.all.count { it.isFlash }
                            "qwen" -> ModelCatalog.all.count { it.category == "qwen" || it.id.startsWith("qwen") }
                            "installed" -> state.installed.size
                            else -> null
                        }
                        Row(
                            Modifier
                                .clip(CircleShape)
                                .background(
                                    if (selected) accent.primary.copy(alpha = 0.22f)
                                    else Color.White.copy(alpha = 0.05f)
                                )
                                .border(
                                    1.dp,
                                    if (selected) accent.primary.copy(alpha = 0.65f)
                                    else Color.White.copy(alpha = 0.09f),
                                    CircleShape
                                )
                                .clickable { selectedFilter = filter.id }
                                .padding(horizontal = 13.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (count != null) "${filter.label} ($count)" else filter.label,
                                color = if (selected) TextPrimary else TextSecondary,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                SectionLabel("${filtered.size} model listeleniyor")
            }
        }

        if (filtered.isEmpty()) {
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    Text("Eşleşen model bulunamadı", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Farklı bir kategori seç veya arama metnini temizle.",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        } else {
            items(filtered, key = { it.id }) { spec ->
                ModelRow(
                    spec = spec,
                    state = state,
                    device = device,
                    onDownload = { vm.downloadModel(spec) },
                    onSelect = { vm.selectModel(spec) },
                    onDelete = { pendingDelete = spec },
                    onCancel = { vm.cancelDownload() }
                )
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.White.copy(alpha = 0.035f))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Lock, null, tint = accent.secondary, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    "Modeller Hugging Face üzerinden tek seferlik indirilir. Yarım kalan indirmeler kaldığı yerden devam eder; indirme bitince tamamen çevrimdışı çalışır.",
                    color = TextMuted,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }

    pendingDelete?.let { spec ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = Color(0xFF12141D),
            title = { Text("${spec.displayName} silinsin mi?", color = TextPrimary) },
            text = {
                Text(
                    "Model cihazdan kaldırılır ve ${spec.sizeLabel} alan boşalır. İstediğin zaman yeniden indirebilirsin.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteModel(spec)
                    pendingDelete = null
                }) { Text("Sil", color = Color(0xFFFF6B81)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Vazgeç", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun CapabilityHero(device: DeviceProfile?, recommended: ModelSpec?) {
    val accent = LocalAccent.current
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.Center) {
                ProgressRing(
                    progress = (device?.score ?: 0) / 100f,
                    modifier = Modifier.size(84.dp),
                    strokeWidth = 6.dp
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "${device?.score ?: 0}",
                        color = TextPrimary,
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text("güç", color = TextMuted, style = MaterialTheme.typography.labelSmall, fontSize = 9.sp)
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Bu cihaz için en iyisi",
                    color = TextMuted,
                    style = MaterialTheme.typography.labelSmall
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    recommended?.displayName ?: "—",
                    color = TextPrimary,
                    style = MaterialTheme.typography.titleLarge
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Memory, null, tint = TextMuted, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(device?.ramLabel ?: "-", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.width(12.dp))
                    Icon(Icons.Rounded.Storage, null, tint = TextMuted, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(device?.freeStorageLabel ?: "-", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    recommended?.paramLabel ?: "",
                    color = accent.secondary,
                    style = MaterialTheme.typography.headlineMedium
                )
                Text("önerilen", color = TextMuted, style = MaterialTheme.typography.labelSmall, fontSize = 9.sp)
            }
        }
    }
}

@Composable
private fun ModelRow(
    spec: ModelSpec,
    state: AppUiState,
    device: DeviceProfile?,
    onDownload: () -> Unit,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
    onCancel: () -> Unit
) {
    val accent = LocalAccent.current
    val installed = state.installed.containsKey(spec.id)
    val active = state.prefs.modelId == spec.id
    val download = state.download?.takeIf { it.modelId == spec.id }
    val ramFits = device?.let { it.totalRamGb >= spec.minRamGb } ?: true
    val storageFits = device?.let { it.freeStorageGb >= spec.minStorageGb } ?: true

    GlassCard(
        shape = RoundedCornerShape(24.dp),
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (active) Brush.linearGradient(listOf(accent.primary, accent.secondary))
                        else Brush.linearGradient(listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.05f)))
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    spec.paramLabel,
                    color = if (active) Color(0xFF0B0C14) else TextSecondary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        spec.displayName,
                        color = TextPrimary,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (active) {
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.Rounded.CheckCircle, null, tint = accent.secondary, modifier = Modifier.size(15.dp))
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    "${spec.family} · ${spec.quant}" + (spec.activeParamLabel?.let { " · $it" } ?: ""),
                    color = TextMuted,
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.5.sp
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(spec.sizeLabel, color = TextSecondary, style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(3.dp))
                Text(
                    spec.tier,
                    color = if (spec.isMoE) accent.secondary else accent.primary,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 9.5.sp
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Text(spec.tagline, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
        if (!ramFits || (!installed && !storageFits)) {
            Spacer(Modifier.height(5.dp))
            val warn = when {
                !installed && !storageFits -> "Depolama yetersiz olabilir (boş: ${device?.freeStorageLabel ?: "?"}, gereken: ${DeviceProfile.formatGb(spec.minStorageGb)})."
                else -> "Cihaz RAM'i (${device?.ramLabel ?: "?"}) sınırda; çalıştırmadan önce RAM'i Temizle önerilir."
            }
            Text(
                warn,
                color = Color(0xFFFFB86B),
                style = MaterialTheme.typography.bodySmall,
                fontSize = 11.sp
            )
        }

        Spacer(Modifier.height(12.dp))
        when {
            download != null && download.status == DownloadStatus.RUNNING -> {
                Column {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "%${(download.progress * 100).toInt()}",
                            color = TextPrimary,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "${ModelSpec.formatBytes(download.bytes)} / ${ModelSpec.formatBytes(download.total)} · ${ModelSpec.formatBytes(download.speedBps)}/sn",
                            color = TextMuted,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "İptal",
                            color = accent.tertiary,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onCancel() }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(download.progress)
                                .height(5.dp)
                                .clip(CircleShape)
                                .background(Brush.horizontalGradient(listOf(accent.primary, accent.secondary)))
                        )
                    }
                }
            }
            download != null && download.status == DownloadStatus.FAILED -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        download.error?.take(55) ?: "İndirme başarısız",
                        color = Color(0xFFFF8A9B),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    SmallAction("Tekrar dene", primary = true, onClick = onDownload)
                }
            }
            installed && active -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Şu an kullanımda",
                        color = accent.secondary,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "Sil",
                        tint = TextMuted,
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .clickable { onDelete() }
                            .padding(6.dp)
                    )
                }
            }
            installed -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "İndirildi",
                        color = TextMuted,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "Sil",
                        tint = TextMuted,
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .clickable { onDelete() }
                            .padding(6.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    SmallAction("Bu modeli kullan", primary = true, onClick = onSelect)
                }
            }
            else -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (spec.isMoE) "Strata UFS akışı · tek indirme" else "Tek seferlik indirme",
                        color = TextMuted,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    SmallAction("İndir", primary = true, onClick = onDownload)
                }
            }
        }
    }
}

@Composable
private fun SmallAction(text: String, primary: Boolean, onClick: () -> Unit) {
    val accent = LocalAccent.current
    Row(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (primary) Brush.horizontalGradient(listOf(accent.primary, accent.secondary))
                else Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.08f)))
            )
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (text == "İndir") {
            Icon(Icons.Rounded.Download, null, tint = Color(0xFF0B0C14), modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text,
            color = if (primary) Color(0xFF0B0C14) else TextSecondary,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
    }
}
