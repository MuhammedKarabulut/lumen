package com.lumen.ai.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumen.ai.ui.theme.LocalAccent
import com.lumen.ai.ui.theme.TextMuted
import com.lumen.ai.ui.theme.TextPrimary
import com.lumen.ai.ui.theme.TextSecondary
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun AuroraBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val accent = LocalAccent.current
    val transition = rememberInfiniteTransition(label = "aurora")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(26000, easing = LinearEasing), RepeatMode.Restart),
        label = "auroraT"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF04050A), Color(0xFF080A12), Color(0xFF030409))
                )
            )
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val angle = t * 2f * PI.toFloat()

            val c1 = Offset(w * (0.24f + 0.08f * cos(angle)), h * (0.16f + 0.03f * sin(angle * 0.8f)))
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.primary.copy(alpha = 0.34f), Color.Transparent),
                    center = c1,
                    radius = w * 0.85f
                ),
                radius = w * 0.85f,
                center = c1
            )

            val c2 = Offset(w * (0.9f + 0.05f * sin(angle * 0.7f)), h * (0.34f + 0.05f * cos(angle)))
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.secondary.copy(alpha = 0.16f), Color.Transparent),
                    center = c2,
                    radius = w * 0.7f
                ),
                radius = w * 0.7f,
                center = c2
            )

            val c3 = Offset(w * (0.55f + 0.1f * cos(angle * 0.5f + 1f)), h * 0.95f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.tertiary.copy(alpha = 0.16f), Color.Transparent),
                    center = c3,
                    radius = w * 0.75f
                ),
                radius = w * 0.75f,
                center = c3
            )
        }
        content()
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(26.dp),
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val base = Modifier
        .clip(shape)
        .background(
            Brush.linearGradient(
                listOf(Color.White.copy(alpha = 0.075f), Color.White.copy(alpha = 0.028f))
            )
        )
        .border(
            width = 1.dp,
            brush = Brush.linearGradient(
                listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.03f))
            ),
            shape = shape
        )

    Column(
        modifier = modifier
            .then(base)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(contentPadding),
        content = content
    )
}

@Composable
fun GradientButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    onClick: () -> Unit
) {
    val accent = LocalAccent.current
    val active = enabled && !loading
    val brush = if (active) {
        Brush.horizontalGradient(listOf(accent.primary, accent.secondary))
    } else {
        Brush.horizontalGradient(listOf(Color(0xFF232636), Color(0xFF232636)))
    }

    Row(
        modifier = modifier
            .height(56.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(brush)
            .then(if (active) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 22.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = Color(0xFF0B0C14),
                strokeWidth = 2.5.dp
            )
            Spacer(Modifier.width(10.dp))
        } else if (icon != null) {
            Icon(icon, contentDescription = null, tint = Color(0xFF0B0C14), modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(
            text = text,
            color = if (active) Color(0xFF0B0C14) else TextMuted,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun GhostButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = TextSecondary, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun LumenOrb(
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    speaking: Boolean = false
) {
    val accent = LocalAccent.current
    val transition = rememberInfiniteTransition(label = "orb")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(11000, easing = LinearEasing), RepeatMode.Restart),
        label = "orbRotation"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "orbPulse"
    )
    val glow = if (speaking) pulse else 0.5f

    Canvas(modifier.size(size)) {
        val r = this.size.minDimension / 2f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accent.primary.copy(alpha = 0.40f * glow), Color.Transparent),
                center = center,
                radius = r
            ),
            radius = r,
            center = center
        )

        rotate(rotation) {
            drawArc(
                color = accent.secondary.copy(alpha = 0.85f),
                startAngle = 10f,
                sweepAngle = 110f,
                useCenter = false,
                topLeft = Offset(r * 0.16f, r * 0.16f),
                size = Size(r * 1.68f, r * 1.68f),
                style = Stroke(width = r * 0.055f, cap = StrokeCap.Round)
            )
            drawArc(
                color = accent.tertiary.copy(alpha = 0.65f),
                startAngle = 190f,
                sweepAngle = 70f,
                useCenter = false,
                topLeft = Offset(r * 0.16f, r * 0.16f),
                size = Size(r * 1.68f, r * 1.68f),
                style = Stroke(width = r * 0.05f, cap = StrokeCap.Round)
            )
        }

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.92f),
                    accent.primary.copy(alpha = 0.95f),
                    accent.tertiary.copy(alpha = 0.9f)
                ),
                center = Offset(center.x - r * 0.28f, center.y - r * 0.32f),
                radius = r * 0.95f
            ),
            radius = r * 0.64f,
            center = center
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.22f),
            radius = r * 0.17f,
            center = Offset(center.x - r * 0.24f, center.y - r * 0.27f)
        )
    }
}

@Composable
fun ProgressRing(
    progress: Float,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 7.dp,
    color: Color = LocalAccent.current.primary,
    trackColor: Color = Color.White.copy(alpha = 0.08f)
) {
    Canvas(modifier) {
        val stroke = strokeWidth.toPx()
        val inset = stroke / 2f
        val arcSize = Size(size.width - stroke, size.height - stroke)
        drawArc(
            color = trackColor,
            startAngle = -90f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
        drawArc(
            color = color,
            startAngle = -90f,
            sweepAngle = 360f * progress.coerceIn(0f, 1f),
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
    }
}

@Composable
fun StatusPill(
    text: String,
    modifier: Modifier = Modifier,
    dotColor: Color = LocalAccent.current.secondary
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, Color.White.copy(alpha = 0.08f), CircleShape)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(dotColor))
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            color = TextSecondary,
            style = MaterialTheme.typography.labelMedium,
            fontSize = 11.sp
        )
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        modifier = modifier,
        color = TextMuted,
        style = MaterialTheme.typography.labelSmall,
        letterSpacing = 1.6.sp
    )
}

@Composable
fun DotsLoader(modifier: Modifier = Modifier, color: Color = TextSecondary) {
    val transition = rememberInfiniteTransition(label = "dots")
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(3) { index ->
            val alpha by transition.animateFloat(
                initialValue = 0.25f + index * 0.15f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    tween(520, delayMillis = index * 120, easing = FastOutSlowInEasing),
                    RepeatMode.Reverse
                ),
                label = "dot$index"
            )
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color.copy(alpha = alpha))
            )
        }
    }
}

@Composable
fun CenterMessage(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, color = TextPrimary, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(subtitle, color = TextSecondary, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    }
}
