package com.lumen.ai.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumen.ai.AppUiState
import com.lumen.ai.AppViewModel
import com.lumen.ai.core.DownloadStatus
import com.lumen.ai.core.ModelCatalog
import com.lumen.ai.core.ModelSpec
import com.lumen.ai.ui.components.GhostButton
import com.lumen.ai.ui.components.GlassCard
import com.lumen.ai.ui.components.GradientButton
import com.lumen.ai.ui.components.LumenOrb
import com.lumen.ai.ui.components.ProgressRing
import com.lumen.ai.ui.theme.Accents
import com.lumen.ai.ui.theme.LocalAccent
import com.lumen.ai.ui.theme.TextMuted
import com.lumen.ai.ui.theme.TextPrimary
import com.lumen.ai.ui.theme.TextSecondary
import kotlinx.coroutines.delay

private data class ToneOption(val id: String, val title: String, val desc: String)

private val tones = listOf(
    ToneOption("samimi", "Samimi", "Arkadaş gibi, sıcak"),
    ToneOption("dengeli", "Dengeli", "Net ama mesafeli değil"),
    ToneOption("profesyonel", "Profesyonel", "Kısa, ciddi, verimli"),
    ToneOption("yaratici", "Yaratıcı", "İlham veren, renkli")
)

@Composable
fun OnboardingScreen(state: AppUiState, vm: AppViewModel) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var name by rememberSaveable { mutableStateOf(state.prefs.userName) }
    var assistantName by rememberSaveable { mutableStateOf(state.prefs.safeAssistantName) }
    var pendingSpec by remember { mutableStateOf(state.recommended ?: ModelCatalog.all.first()) }
    var showAlternatives by remember { mutableStateOf(false) }

    val device = state.device
    val download = state.download?.takeIf { it.modelId == pendingSpec.id }
    val isInstalled = state.installed.containsKey(pendingSpec.id)
    val accent = LocalAccent.current

    // İndirme tamamlanınca modeli seç.
    LaunchedEffect(download?.status) {
        if (download?.status == DownloadStatus.DONE) {
            vm.selectModel(pendingSpec)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (step > 0) {
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.06f))
                        .clickable { step -= 1 },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.ArrowBack, null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                }
            } else {
                LumenOrb(size = 34.dp)
            }
            Spacer(Modifier.weight(1f))
            StepDots(step)
            Spacer(Modifier.weight(1f))
            Text(
                text = "${step + 1}/3",
                color = TextMuted,
                style = MaterialTheme.typography.labelMedium
            )
        }

        AnimatedContent(
            targetState = step,
            modifier = Modifier.weight(1f),
            transitionSpec = {
                (slideInHorizontally { it / 4 } + fadeIn()) togetherWith
                    (slideOutHorizontally { -it / 4 } + fadeOut())
            },
            label = "onboarding"
        ) { current ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                when (current) {
                    0 -> StepWelcome(
                        name = name,
                        onNameChange = {
                            name = it
                            vm.setUserName(it)
                        },
                        assistantName = assistantName
                    )
                    1 -> StepPersona(
                        assistantName = assistantName,
                        onAssistantNameChange = {
                            assistantName = it
                            vm.setAssistantName(it)
                        },
                        tone = state.prefs.tone,
                        onTone = vm::setTone,
                        accentId = state.prefs.accentId,
                        onAccent = vm::setAccent
                    )
                    else -> StepDevice(
                        state = state,
                        pendingSpec = pendingSpec,
                        onPick = {
                            pendingSpec = it
                            showAlternatives = false
                        },
                        showAlternatives = showAlternatives,
                        onToggleAlternatives = { showAlternatives = !showAlternatives },
                        onDownload = { vm.downloadModel(pendingSpec) },
                        onCancel = { vm.cancelDownload() }
                    )
                }
                Spacer(Modifier.height(20.dp))
            }
        }

        Box(Modifier.padding(vertical = 16.dp)) {
            when {
                step < 2 -> {
                    GradientButton(
                        text = "Devam et",
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.Rounded.ArrowForward,
                        enabled = step != 0 || name.trim().length >= 2,
                        onClick = {
                            if (step == 0) {
                                if (assistantName.isBlank()) {
                                    assistantName = "Lumen"
                                    vm.setAssistantName("Lumen")
                                }
                                step = 1
                            } else {
                                step = 2
                            }
                        }
                    )
                }
                isInstalled -> {
                    GradientButton(
                        text = "Sohbete başla",
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.Rounded.CheckCircle,
                        onClick = {
                            vm.selectModel(pendingSpec)
                            vm.finishOnboarding()
                        }
                    )
                }
                else -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        GhostButton(
                            text = "Şimdilik atla, sonra indir",
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { vm.finishOnboarding() }
                        )
                        Text(
                            text = "Model indirilmeden sohbet başlayamaz.",
                            color = TextMuted,
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StepDots(step: Int) {
    val accent = LocalAccent.current
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        repeat(3) { index ->
            Box(
                Modifier
                    .height(5.dp)
                    .width(if (index == step) 26.dp else 8.dp)
                    .clip(CircleShape)
                    .background(
                        if (index <= step) accent.primary else Color.White.copy(alpha = 0.14f)
                    )
            )
        }
    }
}

@Composable
private fun StepWelcome(name: String, onNameChange: (String) -> Unit, assistantName: String) {
    val accent = LocalAccent.current
    Spacer(Modifier.height(34.dp))
    LumenOrb(size = 96.dp, speaking = true)
    Spacer(Modifier.height(26.dp))
    Text(
        "Merhaba, ben\n$assistantName.",
        style = MaterialTheme.typography.displayMedium,
        color = TextPrimary
    )
    Spacer(Modifier.height(12.dp))
    Text(
        "Telefonunda yaşayan, internete ihtiyaç duymayan kişisel yapay zekânım. " +
            "Sana gerçekten özel hissettirmek için önce seni tanımak istiyorum.",
        style = MaterialTheme.typography.bodyLarge,
        color = TextSecondary
    )
    Spacer(Modifier.height(30.dp))
    OutlinedTextField(
        value = name,
        onValueChange = onNameChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        placeholder = { Text("Adın ne?", color = TextMuted) },
        shape = RoundedCornerShape(18.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = accent.primary,
            unfocusedBorderColor = Color.White.copy(alpha = 0.12f),
            focusedContainerColor = Color.White.copy(alpha = 0.05f),
            unfocusedContainerColor = Color.White.copy(alpha = 0.03f),
            cursorColor = accent.primary,
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary
        )
    )
    Spacer(Modifier.height(22.dp))
    Row(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.04f))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.Lock, null, tint = accent.secondary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(12.dp))
        Text(
            "Adın ve sohbetlerin yalnızca bu telefonda kalır. Hiçbir sunucuya gitmez.",
            color = TextSecondary,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun StepPersona(
    assistantName: String,
    onAssistantNameChange: (String) -> Unit,
    tone: String,
    onTone: (String) -> Unit,
    accentId: String,
    onAccent: (String) -> Unit
) {
    val accent = LocalAccent.current
    Spacer(Modifier.height(26.dp))
    Text("Ona bir karakter ver", style = MaterialTheme.typography.headlineLarge, color = TextPrimary)
    Spacer(Modifier.height(8.dp))
    Text(
        "İsmi ve konuşma tarzı, tüm yanıtlarını şekillendirir.",
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary
    )
    Spacer(Modifier.height(24.dp))

    OutlinedTextField(
        value = assistantName,
        onValueChange = onAssistantNameChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text("Asistanın adı", color = TextMuted) },
        shape = RoundedCornerShape(18.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = accent.primary,
            unfocusedBorderColor = Color.White.copy(alpha = 0.12f),
            focusedContainerColor = Color.White.copy(alpha = 0.05f),
            unfocusedContainerColor = Color.White.copy(alpha = 0.03f),
            cursorColor = accent.primary,
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary,
            focusedLabelColor = accent.primary,
            unfocusedLabelColor = TextMuted
        )
    )

    Spacer(Modifier.height(26.dp))
    Text("Nasıl konuşsun?", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(12.dp))

    tones.chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { option ->
                ToneCard(
                    option = option,
                    selected = tone == option.id,
                    modifier = Modifier.weight(1f),
                    onClick = { onTone(option.id) }
                )
            }
        }
        Spacer(Modifier.height(10.dp))
    }

    Spacer(Modifier.height(18.dp))
    Text("Rengini seç", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Accents.forEach { a ->
            val selected = a.id == accentId
            Box(
                Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(listOf(a.primary, a.secondary))
                    )
                    .then(
                        if (selected) Modifier.border(2.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                        else Modifier
                    )
                    .clickable { onAccent(a.id) }
            )
        }
    }

    Spacer(Modifier.height(26.dp))
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LumenOrb(size = 44.dp)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(
                    assistantName.ifBlank { "Lumen" },
                    color = TextPrimary,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    "“Merhaba ${if (assistantName.isBlank()) "dostum" else "dostum"}, bugün ne yapıyoruz?”",
                    color = TextSecondary,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun ToneCard(option: ToneOption, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val accent = LocalAccent.current
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(
                if (selected) accent.primary.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.04f)
            )
            .border(
                1.dp,
                if (selected) accent.primary.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.07f),
                RoundedCornerShape(18.dp)
            )
            .clickable { onClick() }
            .padding(14.dp)
    ) {
        Text(option.title, color = TextPrimary, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(3.dp))
        Text(option.desc, color = TextMuted, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun StepDevice(
    state: AppUiState,
    pendingSpec: ModelSpec,
    onPick: (ModelSpec) -> Unit,
    showAlternatives: Boolean,
    onToggleAlternatives: () -> Unit,
    onDownload: () -> Unit,
    onCancel: () -> Unit
) {
    val accent = LocalAccent.current
    val device = state.device
    var scanned by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(450)
        scanned = true
    }
    val scoreProgress by animateFloatAsState(
        targetValue = if (scanned) (device?.score ?: 0) / 100f else 0f,
        animationSpec = tween(1400),
        label = "score"
    )

    Spacer(Modifier.height(22.dp))
    Text("Cihazını tanıdım", style = MaterialTheme.typography.headlineLarge, color = TextPrimary)
    Spacer(Modifier.height(8.dp))
    Text(
        "Telefonunun gücüne göre en verimli modeli seçtim. İndirme yalnızca bir kez yapılır; sonrası tamamen çevrimdışı.",
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary
    )
    Spacer(Modifier.height(20.dp))

    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.Center) {
                ProgressRing(progress = scoreProgress, modifier = Modifier.size(92.dp), strokeWidth = 7.dp)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "${(scoreProgress * 100).toInt()}",
                        color = TextPrimary,
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text("güç", color = TextMuted, style = MaterialTheme.typography.labelSmall)
                }
            }
            Spacer(Modifier.width(18.dp))
            Column {
                Text(
                    "${device?.manufacturer ?: ""} ${device?.model ?: ""}".trim(),
                    color = TextPrimary,
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(6.dp))
                DeviceStat(Icons.Rounded.Memory, "${device?.ramLabel ?: "-"} RAM")
                DeviceStat(Icons.Rounded.PhoneAndroid, "${device?.cores ?: "-"} çekirdek · ${device?.abi ?: ""}")
                DeviceStat(Icons.Rounded.Storage, "${device?.freeStorageLabel ?: "-"} boş alan")
            }
        }
    }

    Spacer(Modifier.height(18.dp))
    ModelChoiceCard(
        spec = pendingSpec,
        recommended = state.recommended?.id == pendingSpec.id,
        fits = device?.let { ModelCatalog.fits(pendingSpec, it) } ?: true
    )

    Spacer(Modifier.height(12.dp))
    DownloadBlock(
        state = state,
        spec = pendingSpec,
        installed = state.installed.containsKey(pendingSpec.id),
        onDownload = onDownload,
        onCancel = onCancel
    )

    Spacer(Modifier.height(10.dp))
    GhostButton(
        text = if (showAlternatives) "Diğer modelleri gizle" else "Daha hafif / farklı model seç",
        modifier = Modifier.fillMaxWidth(),
        onClick = onToggleAlternatives
    )

    AnimatedVisibility(showAlternatives) {
        val alternatives = if (device == null) emptyList()
        else ModelCatalog.alternativesFor(device, pendingSpec)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            alternatives.forEach { spec ->
                GlassCard(onClick = { onPick(spec) }, contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(spec.displayName, color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${spec.paramLabel} · ${spec.sizeLabel} · en az ${spec.minRamGb.toInt()} GB RAM",
                                color = TextMuted,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (state.installed.containsKey(spec.id)) {
                            Icon(Icons.Rounded.CheckCircle, null, tint = accent.secondary, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun DeviceStat(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
        Icon(icon, null, tint = TextMuted, modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(7.dp))
        Text(text, color = TextSecondary, style = MaterialTheme.typography.bodySmall, fontSize = 12.sp)
    }
}

@Composable
private fun ModelChoiceCard(spec: ModelSpec, recommended: Boolean, fits: Boolean) {
    val accent = LocalAccent.current
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.linearGradient(listOf(accent.primary.copy(alpha = 0.9f), accent.secondary.copy(alpha = 0.9f)))),
                contentAlignment = Alignment.Center
            ) {
                Text(spec.paramLabel, color = Color(0xFF0B0C14), fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(spec.displayName, color = TextPrimary, style = MaterialTheme.typography.titleLarge)
                    if (recommended) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            Modifier
                                .clip(CircleShape)
                                .background(accent.secondary.copy(alpha = 0.18f))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text("Önerilen", color = accent.secondary, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    "${spec.family} · ${spec.quant} · ${spec.sizeLabel}",
                    color = TextMuted,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(spec.description, color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
        if (!fits) {
            Spacer(Modifier.height(8.dp))
            Text(
                "Bu model cihazın için ağır olabilir; yine de deneyebilirsin.",
                color = androidx.compose.ui.graphics.Color(0xFFFFB86B),
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun DownloadBlock(
    state: AppUiState,
    spec: ModelSpec,
    installed: Boolean,
    onDownload: () -> Unit,
    onCancel: () -> Unit
) {
    val accent = LocalAccent.current
    val download = state.download?.takeIf { it.modelId == spec.id }

    when {
        installed -> {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(accent.secondary.copy(alpha = 0.12f))
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.CheckCircle, null, tint = accent.secondary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Model cihazında hazır", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                    Text("Artık uçak modunda bile çalışır.", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        download != null && download.status == DownloadStatus.RUNNING -> {
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "%${(download.progress * 100).toInt()}",
                        color = TextPrimary,
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${ModelSpec.formatBytes(download.bytes)} / ${ModelSpec.formatBytes(download.total)}",
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            if (download.speedBps > 0) "${ModelSpec.formatBytes(download.speedBps)}/sn" else "Bağlantı bekleniyor…",
                            color = TextMuted,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    Text(
                        "İptal",
                        color = accent.tertiary,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onCancel() }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
                Spacer(Modifier.height(14.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(download.progress)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(Brush.horizontalGradient(listOf(accent.primary, accent.secondary)))
                    )
                }
            }
        }
        download != null && download.status == DownloadStatus.FAILED -> {
            Column {
                Text(
                    "İndirme tamamlanamadı: ${download.error ?: "bilinmeyen hata"}",
                    color = androidx.compose.ui.graphics.Color(0xFFFF8A9B),
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(10.dp))
                GradientButton(
                    text = "Yeniden dene · ${spec.sizeLabel}",
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Rounded.Download,
                    onClick = onDownload
                )
            }
        }
        else -> {
            Column {
                GradientButton(
                    text = "Tek seferlik indir · ${spec.sizeLabel}",
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Rounded.Download,
                    onClick = onDownload
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Wi-Fi önerilir. İndirme bittikten sonra internet gerekmez.",
                    color = TextMuted,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
