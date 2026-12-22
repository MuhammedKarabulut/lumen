package com.lumen.ai.ui.screens

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import java.io.File
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumen.ai.AppUiState
import com.lumen.ai.AppViewModel
import com.lumen.ai.core.AttachmentKind
import com.lumen.ai.core.AttachmentProcessor
import com.lumen.ai.core.ChatMessage
import com.lumen.ai.core.ConversationMeta
import com.lumen.ai.core.DeviceProfile
import com.lumen.ai.core.ProcessedAttachment
import com.lumen.ai.core.PromptBuilder
import com.lumen.ai.engine.EngineState
import com.lumen.ai.ui.components.AssistantText
import com.lumen.ai.ui.components.DotsLoader
import com.lumen.ai.ui.components.GlassCard
import com.lumen.ai.ui.components.LumenOrb
import com.lumen.ai.ui.components.RamPermissionsSheet
import com.lumen.ai.ui.components.StatusPill
import com.lumen.ai.ui.components.WebServerSheet
import com.lumen.ai.ui.theme.Danger
import com.lumen.ai.ui.theme.LocalAccent
import com.lumen.ai.ui.theme.TextMuted
import com.lumen.ai.ui.theme.TextPrimary
import com.lumen.ai.ui.theme.TextSecondary
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

private typealias PendingAttachment = ProcessedAttachment

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    state: AppUiState,
    vm: AppViewModel,
    onOpenModels: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val accent = LocalAccent.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var input by rememberSaveable { mutableStateOf("") }
    var attachment by remember { mutableStateOf<PendingAttachment?>(null) }
    var processingAttachment by remember { mutableStateOf(false) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var showRamSheet by remember { mutableStateOf(false) }
    var showWebSheet by remember { mutableStateOf(false) }
    var pickerError by remember { mutableStateOf<String?>(null) }
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    val hasModel = state.activeInstalled
    val spec = state.activeSpec
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var followLatest by remember { mutableStateOf(true) }
    // Yalnızca kullanıcının parmakla kaydırması otomatik takibi kapatır;
    // programatik kaydırma (scrollBy/scrollToItem) takibi bozmaz.
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start) {
                followLatest = false
            }
        }
    }
    LaunchedEffect(listState) {
        snapshotFlow { listState.canScrollForward to listState.isScrollInProgress }.collect { (canScrollForward, scrolling) ->
            if (!followLatest && !canScrollForward && !scrolling) {
                followLatest = true
            }
        }
    }
    // Alta sabitleme: son mesaj ekrandan uzunsa scrollBy ile tam alt satıra kaydırır.
    // totalItemsCount doğrudan layoutInfo'dan okunur (eski closure yakalanmaz).
    LaunchedEffect(listState, followLatest) {
        if (!followLatest) return@LaunchedEffect
        snapshotFlow {
            val info = listState.layoutInfo
            val lastIndex = info.totalItemsCount - 1
            val item = info.visibleItemsInfo.lastOrNull { it.index == lastIndex }
            listOf(
                lastIndex,
                item?.offset ?: Int.MIN_VALUE,
                item?.size ?: 0,
                info.viewportEndOffset,
                info.afterContentPadding
            )
        }.collect { values ->
            val lastIndex = values[0]
            if (followLatest && lastIndex >= 0) {
                listState.scrollToBottomOf(lastIndex)
            }
        }
    }

    // Mesaj sayısı veya son mesaj metni değiştiğinde (yeni sohbet -> ilk yanıt geçişi dahil)
    // kullanıcı takip modundaysa hemen en alta kaydır.
    val lastMessageLen = state.messages.lastOrNull()?.content?.length ?: 0
    LaunchedEffect(state.messages.size, lastMessageLen, followLatest) {
        val lastIndex = state.messages.lastIndex
        if (followLatest && lastIndex >= 0) {
            listState.scrollToBottomOf(lastIndex)
        }
    }

    LaunchedEffect(state.ramStatus) {
        if (state.ramStatus != null) {
            kotlinx.coroutines.delay(6000)
            vm.dismissRamStatus()
        }
    }

    LaunchedEffect(state.activeConversationId) {
        input = ""
        attachment = null
        pickerError = null
        followLatest = true
        if (state.messages.isNotEmpty()) {
            listState.scrollToBottomOf(state.messages.lastIndex)
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            processingAttachment = true
            pickerError = null
            scope.launch {
                val parsed = AttachmentProcessor.processUri(context, uri)
                processingAttachment = false
                if (parsed == null) {
                    pickerError = "Bu dosya okunamadı. PDF, görsel, Word/Excel veya metin dosyası seç."
                } else {
                    attachment = parsed
                }
            }
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            processingAttachment = true
            pickerError = null
            scope.launch {
                val parsed = AttachmentProcessor.processUri(context, uri)
                processingAttachment = false
                if (parsed == null) {
                    pickerError = "Görsel işlenemedi."
                } else {
                    attachment = parsed
                }
            }
        }
    }

    val cameraPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            processingAttachment = true
            pickerError = null
            scope.launch {
                val parsed = AttachmentProcessor.processBitmap(context, bitmap, "kamera_foto.jpg")
                processingAttachment = false
                if (parsed == null) {
                    pickerError = "Fotoğraf işlenemedi."
                } else {
                    attachment = parsed
                }
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LumenOrb(size = 40.dp, speaking = state.generating)
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    state.prefs.safeAssistantName,
                    color = TextPrimary,
                    style = MaterialTheme.typography.titleLarge
                )
                Spacer(Modifier.height(3.dp))
                StatusPill(
                    text = when {
                        spec == null -> "Model yok"
                        !hasModel -> "Model indirilmedi"
                        state.engine is EngineState.Loading -> "Model yükleniyor…"
                        state.generating -> "Yanıtlıyor…"
                        else -> "Çevrimdışı · ${spec.paramLabel}"
                    },
                    dotColor = if (hasModel) accent.secondary else Color(0xFFFFB86B)
                )
            }
            Box {
                CircleIcon(Icons.Rounded.Language) { showWebSheet = true }
                if (state.webServer.running) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 3.dp, end = 3.dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(accent.secondary)
                    )
                }
            }
            Spacer(Modifier.width(7.dp))
            CircleIcon(Icons.Rounded.History) { showHistory = true }
            Spacer(Modifier.width(7.dp))
            CircleIcon(Icons.Rounded.Add) { vm.newChat() }
            Spacer(Modifier.width(7.dp))
            CircleIcon(Icons.Rounded.Tune) { onOpenSettings() }
        }

        // Uygulama açıldığında doğrudan görünür RAM Temizle + İzinler şeridi
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 8.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.045f))
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Memory, null, tint = accent.secondary, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(7.dp))
            Text(
                text = state.device?.let {
                    "RAM: ${DeviceProfile.formatGb(it.availRamGb)} boş"
                } ?: "RAM hazır",
                color = TextSecondary,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(6.dp))
            Row(
                Modifier
                    .clip(CircleShape)
                    .background(accent.primary.copy(alpha = 0.18f))
                    .border(1.dp, accent.primary.copy(alpha = 0.42f), CircleShape)
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        vm.cleanRam()
                    }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.CleaningServices, null, tint = accent.primary, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    "RAM'i Temizle",
                    color = TextPrimary,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.width(6.dp))
            Row(
                Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.06f))
                    .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                    .clickable { showRamSheet = true }
                    .padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Shield, null, tint = TextSecondary, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
                Text("İzinler", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
            }
        }

        AnimatedVisibility(visible = state.ramStatus != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 6.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.primary.copy(alpha = 0.14f))
                    .clickable { showRamSheet = true }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Memory, null, tint = accent.primary, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    state.ramStatus.orEmpty(),
                    color = TextPrimary,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Box(Modifier.weight(1f)) {
            when {
                !hasModel -> MissingModelState(onOpenModels)
                state.messages.isEmpty() -> EmptyChat(state, onSuggestion = { vm.send(it) })
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = 20.dp, end = 20.dp, top = 8.dp, bottom = 18.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(state.messages, key = { it.id }) { message ->
                        MessageItem(message)
                    }
                }
            }

            val showScrollToBottom by remember {
                derivedStateOf { listState.canScrollForward && state.messages.isNotEmpty() }
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = showScrollToBottom,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = 14.dp),
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Row(
                    Modifier
                        .clip(CircleShape)
                        .background(Color(0xFF1B1F2D))
                        .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                        .clickable {
                            followLatest = true
                            scope.launch { listState.scrollToBottomOf(state.messages.lastIndex) }
                        }
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.ArrowDownward, null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("En alta", color = TextPrimary, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        Column(Modifier.padding(horizontal = 16.dp)) {
            AnimatedVisibility(
                visible = state.generating && state.engine is EngineState.Loading,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Row(
                    Modifier.padding(start = 6.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DotsLoader()
                    Spacer(Modifier.width(9.dp))
                    Text(
                        "Model belleğe alınıyor…",
                        color = TextMuted,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            AnimatedVisibility(visible = state.canContinue && !state.generating && hasModel) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    Row(
                        Modifier
                            .clip(CircleShape)
                            .background(accent.primary.copy(alpha = 0.18f))
                            .border(1.dp, accent.primary.copy(alpha = 0.45f), CircleShape)
                            .clickable {
                                followLatest = true
                                vm.send("Devam et, kaldığın yerden tamamla.")
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, tint = accent.primary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            "Yanıta devam et",
                            color = TextPrimary,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            AnimatedVisibility(visible = processingAttachment) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(accent.primary.copy(alpha = 0.12f))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DotsLoader()
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Görsel / PDF çevrimdışı analiz ediliyor…",
                        color = TextPrimary,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            AnimatedVisibility(visible = attachment != null) {
                attachment?.let { file ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val thumb = remember(file.imagePath) {
                            file.imagePath?.let { p ->
                                runCatching { BitmapFactory.decodeFile(p)?.asImageBitmap() }.getOrNull()
                            }
                        }
                        if (thumb != null) {
                            Image(
                                bitmap = thumb,
                                contentDescription = file.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                        } else {
                            val icon = when (file.kind) {
                                AttachmentKind.PDF -> Icons.Rounded.PictureAsPdf
                                AttachmentKind.IMAGE -> Icons.Rounded.Image
                                else -> Icons.Rounded.Description
                            }
                            Box(
                                Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(accent.secondary.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(icon, null, tint = accent.secondary, modifier = Modifier.size(19.dp))
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                file.name,
                                color = TextPrimary,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                file.summary.ifBlank { "${(file.extractedText.length / 1000).coerceAtLeast(1)} bin karakter eklendi" },
                                color = TextMuted,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.5.sp
                            )
                        }
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Kaldır",
                            tint = TextSecondary,
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .clickable { attachment = null }
                                .padding(5.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(visible = pickerError != null) {
                Text(
                    pickerError.orEmpty(),
                    color = Color(0xFFFFB86B),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(start = 6.dp, bottom = 6.dp)
                )
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(Color.White.copy(alpha = 0.055f))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(26.dp))
                    .padding(start = 6.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable {
                            pickerError = null
                            showAttachSheet = true
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.AddCircleOutline, "Görsel veya dosya ekle", tint = TextSecondary, modifier = Modifier.size(22.dp))
                }
                Box(Modifier.weight(1f).padding(vertical = 8.dp, horizontal = 6.dp)) {
                    if (input.isEmpty()) {
                        Text("Bir şey yaz…", color = TextMuted, style = MaterialTheme.typography.bodyLarge)
                    }
                    BasicTextField(
                        value = input,
                        onValueChange = { input = it.take(2000) },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextPrimary),
                        cursorBrush = SolidColor(accent.primary),
                        maxLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { focus ->
                                if (focus.isFocused && state.messages.isNotEmpty()) {
                                    followLatest = true
                                    scope.launch { listState.scrollToBottomOf(state.messages.lastIndex) }
                                }
                            }
                    )
                }
                Spacer(Modifier.width(8.dp))
                SendButton(
                    enabled = (input.isNotBlank() || attachment != null) && hasModel && !processingAttachment,
                    generating = state.generating,
                    onSend = {
                        val text = input
                        val file = attachment
                        input = ""
                        attachment = null
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        vm.send(text, file?.name, file?.extractedText, file?.imagePath)
                    },
                    onStop = { vm.stopGenerating() }
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Yanıtlar cihazında üretilir · internet kullanılmaz",
                modifier = Modifier.fillMaxWidth(),
                color = TextMuted,
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
                fontSize = 10.sp
            )
            Spacer(Modifier.height(10.dp))
        }
    }

    if (showAttachSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAttachSheet = false },
            containerColor = Color(0xFF0D1017),
            dragHandle = null
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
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
                Text("Görsel veya Belge Ekle", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Görseller (OCR + Vision), PDF, Word, Excel, PowerPoint ve kod dosyaları tamamen çevrimdışı işlenir.",
                    color = TextMuted,
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(14.dp))

                AttachOptionRow(
                    icon = Icons.Rounded.Image,
                    title = "Galeriden Görsel Seç",
                    subtitle = "Fotoğraf, ekran görüntüsü, not, fatura veya diyagram (JPG/PNG/WEBP)"
                ) {
                    showAttachSheet = false
                    imagePicker.launch("image/*")
                }
                Spacer(Modifier.height(8.dp))
                AttachOptionRow(
                    icon = Icons.Rounded.CameraAlt,
                    title = "Kamerayla Fotoğraf Çek",
                    subtitle = "Belgeyi, metni veya nesneyi anında çekip analiz et"
                ) {
                    showAttachSheet = false
                    cameraPicker.launch(null)
                }
                Spacer(Modifier.height(8.dp))
                AttachOptionRow(
                    icon = Icons.Rounded.PictureAsPdf,
                    title = "PDF / Belge / Kod Dosyası",
                    subtitle = "PDF (taranmış PDF dahil OCR), .docx, .xlsx, .pptx, .txt, .md, kod"
                ) {
                    showAttachSheet = false
                    filePicker.launch(
                        arrayOf(
                            "application/pdf",
                            "image/*",
                            "text/*",
                            "application/json",
                            "application/xml",
                            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                            "application/octet-stream"
                        )
                    )
                }
                Spacer(Modifier.height(22.dp))
            }
        }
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

    if (showHistory) {
        ModalBottomSheet(
            onDismissRequest = { showHistory = false },
            sheetState = sheetState,
            containerColor = Color(0xFF0D1017),
            dragHandle = null
        ) {
            HistorySheet(
                conversations = state.conversations,
                activeId = state.activeConversationId,
                onNewChat = {
                    vm.newChat()
                    showHistory = false
                },
                onOpen = { id ->
                    vm.openConversation(id)
                    showHistory = false
                },
                onDelete = { id -> vm.deleteConversation(id) }
            )
        }
    }
}

@Composable
private fun HistorySheet(
    conversations: List<ConversationMeta>,
    activeId: String,
    onNewChat: () -> Unit,
    onOpen: (String) -> Unit,
    onDelete: (String) -> Unit
) {
    val accent = LocalAccent.current
    Column(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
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
            Text("Sohbetler", color = TextPrimary, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.weight(1f))
            Row(
                Modifier
                    .clip(CircleShape)
                    .background(accent.primary.copy(alpha = 0.16f))
                    .clickable { onNewChat() }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Add, null, tint = accent.primary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Yeni", color = accent.primary, style = MaterialTheme.typography.labelLarge)
            }
        }
        Spacer(Modifier.height(14.dp))

        if (conversations.isEmpty()) {
            GlassCard(Modifier.fillMaxWidth()) {
                Text("Henüz sohbet yok", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "İlk mesajını yazdığında sohbet burada birikecek.",
                    color = TextSecondary,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        } else {
            LazyColumn(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(conversations, key = { it.id }) { conversation ->
                    HistoryRow(
                        conversation = conversation,
                        active = conversation.id == activeId,
                        onClick = { onOpen(conversation.id) },
                        onDelete = { onDelete(conversation.id) }
                    )
                }
                item { Spacer(Modifier.height(10.dp)) }
            }
        }
        Spacer(Modifier.height(18.dp))
    }
}

@Composable
private fun HistoryRow(
    conversation: ConversationMeta,
    active: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val accent = LocalAccent.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (active) accent.primary.copy(alpha = 0.13f) else Color.White.copy(alpha = 0.04f))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Rounded.History,
            null,
            tint = if (active) accent.primary else TextMuted,
            modifier = Modifier.size(17.dp)
        )
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(
                conversation.title,
                color = TextPrimary,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "${conversation.messageCount} mesaj · ${relativeTime(conversation.updatedAt)}",
                color = TextMuted,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp
            )
        }
        Icon(
            Icons.Rounded.DeleteOutline,
            contentDescription = "Sil",
            tint = TextMuted,
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .clickable { onDelete() }
                .padding(7.dp)
        )
    }
}

private fun relativeTime(timestamp: Long): String {
    val now = System.currentTimeMillis()
    val diff = now - timestamp
    return when {
        diff < TimeUnit.MINUTES.toMillis(1) -> "az önce"
        diff < TimeUnit.HOURS.toMillis(1) -> "${TimeUnit.MILLISECONDS.toMinutes(diff)} dk önce"
        diff < TimeUnit.DAYS.toMillis(1) -> {
            val date = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalDate()
            if (date == LocalDate.now()) "bugün" else "dün"
        }
        else -> Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault())
            .toLocalDate().toString().substring(5)
    }
}

@Composable
private fun AttachOptionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val accent = LocalAccent.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.045f))
            .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accent.primary.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = accent.primary, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = TextPrimary, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = TextMuted, style = MaterialTheme.typography.bodySmall, fontSize = 11.5.sp)
        }
    }
}

@Composable
private fun CircleIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Box(
        Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.05f))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun SendButton(enabled: Boolean, generating: Boolean, onSend: () -> Unit, onStop: () -> Unit) {
    val accent = LocalAccent.current
    val background = when {
        generating -> Brush.linearGradient(listOf(accent.tertiary, accent.primary))
        enabled -> Brush.linearGradient(listOf(accent.primary, accent.secondary))
        else -> Brush.linearGradient(listOf(Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.08f)))
    }
    Box(
        Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(background)
            .clickable(enabled = generating || enabled) { if (generating) onStop() else onSend() },
        contentAlignment = Alignment.Center
    ) {
        if (generating) {
            Icon(Icons.Rounded.Stop, null, tint = Color(0xFF0B0C14), modifier = Modifier.size(20.dp))
        } else {
            Icon(
                Icons.Rounded.ArrowUpward,
                null,
                tint = if (enabled) Color(0xFF0B0C14) else TextMuted,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}

@Composable
private fun EmptyChat(state: AppUiState, onSuggestion: (String) -> Unit) {
    val accent = LocalAccent.current
    val hour = LocalTime.now().hour
    val greeting = when (hour) {
        in 5..11 -> "İyi sabahlar"
        in 12..17 -> "İyi günler"
        in 18..22 -> "İyi akşamlar"
        else -> "İyi geceler"
    }
    val suggestions = PromptBuilder.suggestions(state.prefs)

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(28.dp))
        Text(
            text = "$greeting,\n${state.prefs.greetingName}.",
            style = MaterialTheme.typography.displayMedium.copy(
                brush = Brush.linearGradient(
                    listOf(TextPrimary, TextPrimary.copy(alpha = 0.72f), accent.primary)
                )
            )
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "Bugün senin için ne yapabilirim? Her şey bu cihazda kalıyor.",
            color = TextSecondary,
            style = MaterialTheme.typography.bodyLarge
        )
        Spacer(Modifier.height(28.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.AutoAwesome, null, tint = accent.secondary, modifier = Modifier.size(15.dp))
            Text("Bir yerden başla", color = TextMuted, style = MaterialTheme.typography.labelMedium)
        }
        Spacer(Modifier.height(12.dp))
        suggestions.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { suggestion ->
                    GlassCard(
                        modifier = Modifier.weight(1f),
                        onClick = { onSuggestion(suggestion) },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Text(
                            suggestion,
                            color = TextPrimary,
                            style = MaterialTheme.typography.bodyMedium,
                            minLines = 2
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            StatusPill(text = "${state.activeSpec?.family ?: "Model"} · tamamen çevrimdışı")
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun MissingModelState(onOpenModels: () -> Unit) {
    val accent = LocalAccent.current
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 30.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        LumenOrb(size = 86.dp)
        Spacer(Modifier.height(22.dp))
        Text(
            "Önce beynini indirelim",
            style = MaterialTheme.typography.headlineMedium,
            color = TextPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Sohbet edebilmek için cihazına uygun modeli bir kez indirmen gerekiyor. Sonrasında internet olmadan çalışır.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(22.dp))
        GlassCard(onClick = onOpenModels) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent.primary.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = accent.primary, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Modelleri aç", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                    Text("Cihazına uygun modeli seç", color = TextMuted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun MessageItem(message: ChatMessage) {
    val accent = LocalAccent.current
    if (message.role == "user") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Column(horizontalAlignment = Alignment.End) {
                val msgBitmap = remember(message.imagePath) {
                    message.imagePath?.takeIf { File(it).exists() }?.let { p ->
                        runCatching { BitmapFactory.decodeFile(p)?.asImageBitmap() }.getOrNull()
                    }
                }
                if (msgBitmap != null) {
                    Image(
                        bitmap = msgBitmap,
                        contentDescription = message.attachmentName ?: "Görsel",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .padding(bottom = 6.dp)
                            .size(width = 210.dp, height = 160.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                    )
                }
                if (message.attachmentName != null) {
                    val isPdf = message.attachmentName.lowercase().endsWith(".pdf")
                    Row(
                        Modifier
                            .padding(bottom = 5.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White.copy(alpha = 0.07f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (isPdf) Icons.Rounded.PictureAsPdf else Icons.Rounded.Description,
                            null,
                            tint = accent.secondary,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            message.attachmentName,
                            color = TextSecondary,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Box(
                    Modifier
                        .widthIn(max = 300.dp)
                        .clip(RoundedCornerShape(22.dp, 22.dp, 6.dp, 22.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(accent.primary.copy(alpha = 0.24f), accent.secondary.copy(alpha = 0.14f))
                            )
                        )
                        .border(1.dp, accent.primary.copy(alpha = 0.22f), RoundedCornerShape(22.dp, 22.dp, 6.dp, 22.dp))
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Text(
                        message.content.ifBlank { "(dosya)" },
                        color = TextPrimary,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
        }
    } else {
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LumenOrb(size = 24.dp, speaking = message.streaming)
                Spacer(Modifier.width(9.dp))
                Text("asistan", color = TextMuted, style = MaterialTheme.typography.labelSmall)
                if (message.tokensPerSecond > 0f) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "${String.format("%.1f", message.tokensPerSecond).replace('.', ',')} tok/sn",
                        color = TextMuted,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth()) {
                Spacer(Modifier.width(2.dp))
                if (message.content.isEmpty() && message.streaming) {
                    DotsLoader(Modifier.padding(vertical = 8.dp))
                } else {
                    Column(Modifier.weight(1f)) {
                        AssistantText(message.content, Modifier.fillMaxWidth())
                        if (message.streaming) {
                            BlinkingCursor()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BlinkingCursor() {
    val transition = rememberInfiniteTransition(label = "cursor")
    val alpha by transition.animateFloat(
        1f, 0.1f,
        infiniteRepeatable(tween(620, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "cursorAlpha"
    )
    Text("▍", color = TextPrimary.copy(alpha = alpha), fontSize = 15.sp)
}

/**
 * Son mesaj ekrandan uzun olsa bile en alt satırını görünür alana getirir.
 * scrollToItem(index, 0) öğenin tepesini gösterir; scrollBy(overflow) ise
 * taşan piksel kadar tam alta iner ve geri sıçramaz.
 */
private suspend fun LazyListState.scrollToBottomOf(lastIndex: Int) {
    if (lastIndex < 0) return
    val visible = layoutInfo.visibleItemsInfo.lastOrNull { it.index == lastIndex }
    if (visible == null) {
        scrollToItem(lastIndex)
    }
    val info = layoutInfo
    val item = info.visibleItemsInfo.lastOrNull { it.index == lastIndex } ?: return
    val targetEnd = info.viewportEndOffset - info.afterContentPadding
    val overflow = (item.offset + item.size) - targetEnd
    if (overflow > 1) {
        scrollBy(overflow.toFloat())
    }
}
