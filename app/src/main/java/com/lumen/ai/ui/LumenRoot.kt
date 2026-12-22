package com.lumen.ai.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lumen.ai.AppUiState
import com.lumen.ai.AppViewModel
import com.lumen.ai.ui.components.AuroraBackground
import com.lumen.ai.ui.components.DotsLoader
import com.lumen.ai.ui.components.LumenOrb
import com.lumen.ai.ui.screens.ChatScreen
import com.lumen.ai.ui.screens.ModelsScreen
import com.lumen.ai.ui.screens.OnboardingScreen
import com.lumen.ai.ui.screens.SettingsScreen
import com.lumen.ai.ui.theme.Danger
import com.lumen.ai.ui.theme.LocalAccent
import com.lumen.ai.ui.theme.LumenTheme
import com.lumen.ai.ui.theme.TextMuted
import com.lumen.ai.ui.theme.TextPrimary
import com.lumen.ai.ui.theme.TextSecondary
import kotlinx.coroutines.delay

private enum class Tab(val label: String, val icon: ImageVector) {
    Chat("Sohbet", Icons.Rounded.ChatBubbleOutline),
    Models("Modeller", Icons.Rounded.Memory),
    Settings("Ayarlar", Icons.Rounded.Tune)
}

@Composable
fun LumenRoot(vm: AppViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    var splashDone by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(1500)
        splashDone = true
    }

    val stage = when {
        !state.ready || !splashDone -> 0
        !state.prefs.onboarded -> 1
        else -> 2
    }

    LumenTheme(state.prefs.accentId) {
        AuroraBackground {
            AnimatedContent(
                targetState = stage,
                transitionSpec = { fadeIn(tween(500)) togetherWith fadeOut(tween(350)) },
                label = "root"
            ) { current ->
                when (current) {
                    0 -> SplashScreen()
                    1 -> OnboardingScreen(state, vm)
                    else -> MainScreen(state, vm)
                }
            }
        }
    }
}

@Composable
private fun SplashScreen() {
    val accent = LocalAccent.current
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            LumenOrb(size = 112.dp, speaking = true)
            Spacer(Modifier.height(28.dp))
            Text(
                text = "LUMEN",
                style = MaterialTheme.typography.displayLarge,
                color = TextPrimary,
                letterSpacing = 10.sp
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "cep telefonunda yaşayan yapay zekâ",
                color = TextSecondary,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 64.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                Modifier
                    .width(54.dp)
                    .height(2.dp)
                    .background(Brush.horizontalGradient(listOf(Color.Transparent, accent.primary, Color.Transparent)))
            )
            Spacer(Modifier.height(18.dp))
            DotsLoader()
        }
    }
}

@Composable
private fun MainScreen(state: AppUiState, vm: AppViewModel) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val accent = LocalAccent.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val imeVisible = WindowInsets.ime.getBottom(density) > 0

    LaunchedEffect(state.error) {
        if (state.error != null) {
            delay(4200)
            vm.dismissError()
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                when (tab) {
                    0 -> ChatScreen(
                        state = state,
                        vm = vm,
                        onOpenModels = { tab = 1 },
                        onOpenSettings = { tab = 2 }
                    )
                    1 -> ModelsScreen(state, vm)
                    else -> SettingsScreen(state, vm, onOpenModels = { tab = 1 })
                }
            }
            if (!imeVisible) {
                BottomBar(
                    selected = tab,
                    onSelect = { tab = it }
                )
            }
        }

        androidx.compose.animation.AnimatedVisibility(
            visible = state.error != null,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 56.dp, start = 24.dp, end = 24.dp)
        ) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF2A1620))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    state.error.orEmpty(),
                    color = Danger,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "Kapat",
                    color = TextSecondary,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.clickable { vm.dismissError() }
                )
            }
        }
    }
}

@Composable
private fun BottomBar(selected: Int, onSelect: (Int) -> Unit) {
    val accent = LocalAccent.current
    Row(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Tab.entries.forEachIndexed { index, tab ->
            val isSelected = index == selected
            val background by animateColorAsState(
                targetValue = if (isSelected) accent.primary.copy(alpha = 0.16f) else Color.Transparent,
                animationSpec = tween(260),
                label = "tabBg"
            )
            val tint by animateColorAsState(
                targetValue = if (isSelected) TextPrimary else TextSecondary,
                animationSpec = tween(260),
                label = "tabTint"
            )
            Row(
                Modifier
                    .weight(1f)
                    .height(52.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(background)
                    .clickable { onSelect(index) },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(tab.icon, contentDescription = tab.label, tint = tint, modifier = Modifier.size(20.dp))
                if (isSelected) {
                    Spacer(Modifier.width(8.dp))
                    Text(tab.label, color = tint, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
