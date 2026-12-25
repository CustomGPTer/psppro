package uk.jj.psppro.ui.opening

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import uk.jj.psppro.ui.theme.Accent
import uk.jj.psppro.ui.theme.Outfit
import uk.jj.psppro.ui.theme.Pal
import kotlin.math.PI
import kotlin.math.sin

private const val TOTAL_MS = 2600

/**
 * The opening: three ribbons of light sweep across the dark, converge into one bright line,
 * and the PSPPro wordmark rises out of the flash with a soft chime. Tap anywhere to skip.
 */
@Composable
fun OpeningScreen(accent: Accent, playChime: Boolean, onDone: () -> Unit) {
    val context = LocalContext.current
    val done = rememberUpdatedState(onDone)
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch {
            delay(1150)
            if (playChime) Chime.play(context)
        }
        p.animateTo(1f, tween(TOTAL_MS, easing = LinearEasing))
        done.value()
    }
    Box(
        Modifier
            .fillMaxSize()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { done.value() },
        contentAlignment = Alignment.Center
    ) {
        val t = p.value * TOTAL_MS
        Canvas(Modifier.fillMaxSize()) { drawOpening(t, accent) }

        // Wordmark
        val logoIn = ((t - 1150f) / 650f).coerceIn(0f, 1f)
        val logoEase = 1f - (1f - logoIn) * (1f - logoIn) * (1f - logoIn)
        val fadeOut = 1f - ((t - 2250f) / 350f).coerceIn(0f, 1f)
        val sheen = ((t - 1500f) / 800f).coerceIn(0f, 1f)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                alpha = logoEase * fadeOut
                val s = 0.9f + 0.1f * logoEase
                scaleX = s; scaleY = s
                translationY = (1f - logoEase) * 24.dp.toPx()
            }
        ) {
            Wordmark(accent, sheen)
            Spacer(Modifier.height(14.dp))
            val tag = ((t - 1650f) / 500f).coerceIn(0f, 1f)
            Text(
                "PLAY  ·  PAUSE  ·  REWIND",
                color = Pal.Muted.copy(alpha = tag),
                fontFamily = Outfit,
                fontWeight = FontWeight(500),
                fontSize = 11.sp,
                letterSpacing = 4.sp,
            )
        }
    }
}

@Composable
private fun Wordmark(accent: Accent, sheen: Float) {
    Row(
        Modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                // A band of light that slides across the letters once.
                val x = -size.width * 0.4f + sheen * size.width * 1.8f
                drawRect(
                    Brush.linearGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = 0.85f), Color.Transparent),
                        start = Offset(x - size.width * 0.18f, 0f),
                        end = Offset(x + size.width * 0.18f, size.height),
                    ),
                    blendMode = BlendMode.SrcAtop,
                )
            }
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = Pal.Text, fontWeight = FontWeight(300), letterSpacing = 6.sp)) { append("PSP") }
                withStyle(
                    SpanStyle(
                        brush = Brush.linearGradient(listOf(accent.glow, accent.main, Pal.Violet)),
                        fontWeight = FontWeight(800),
                        letterSpacing = 1.sp,
                    )
                ) { append("Pro") }
            },
            fontFamily = Outfit,
            fontSize = 54.sp,
        )
    }
}

private fun DrawScope.drawOpening(t: Float, accent: Accent) {
    val w = size.width
    val h = size.height
    val cy = h * 0.5f
    drawRect(Pal.Void)

    // Background bloom grows towards the flash.
    val bloom = ((t - 600f) / 900f).coerceIn(0f, 1f) * (1f - ((t - 2200f) / 400f).coerceIn(0f, 1f))
    drawRect(
        Brush.radialGradient(
            listOf(accent.main.copy(alpha = 0.28f * bloom), accent.deep.copy(alpha = 0.25f * bloom), Color.Transparent),
            center = Offset(w / 2f, cy),
            radius = w.coerceAtLeast(h) * 0.7f,
        )
    )

    // Sweep (0–950ms): ribbons draw in from the left. Converge (750–1350ms): amplitude falls to a line.
    val sweep = (t / 950f).coerceIn(0f, 1f)
    val sweepEase = 1f - (1f - sweep) * (1f - sweep)
    val converge = ((t - 750f) / 600f).coerceIn(0f, 1f)
    val ampScale = 1f - converge * converge * (3f - 2f * converge)
    val fade = 1f - ((t - 1120f) / 260f).coerceIn(0f, 1f)

    val colours = listOf(accent.glow, accent.main, Pal.Violet)
    if (fade > 0f) clipRect(right = w * sweepEase + 2f) {
        for (i in 0 until 3) {
            val path = Path()
            val amp = h * (0.10f - i * 0.022f) * ampScale
            val k = 2f * PI.toFloat() / (w * (0.9f + i * 0.35f))
            val ph = i * 2.1f + t / 700f
            for (s in 0..72) {
                val x = w * s / 72f
                val y = cy + amp * sin(k * x + ph) + amp * 0.3f * sin(k * 2.6f * x - ph)
                if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            val c = colours[i]
            val a = 0.9f * fade
            drawPath(path, c.copy(alpha = 0.10f * a), style = Stroke(22f, cap = StrokeCap.Round))
            drawPath(path, c.copy(alpha = 0.25f * a), style = Stroke(8f, cap = StrokeCap.Round))
            drawPath(path, Color.White.copy(alpha = 0.85f * a), style = Stroke(1.8f, cap = StrokeCap.Round))
        }
        // Leading spark at the tip of the sweep.
        if (sweep < 1f) {
            val tipX = w * sweepEase
            drawCircle(Brush.radialGradient(listOf(Color.White, accent.glow.copy(alpha = 0.4f), Color.Transparent), Offset(tipX, cy), 60f), 60f, Offset(tipX, cy))
        }
    }

    // Flash where the lines meet (1150–1500ms), then a horizontal light streak that thins out.
    val flash = (1f - kotlin.math.abs((t - 1250f) / 260f)).coerceIn(0f, 1f)
    if (flash > 0f) {
        drawRect(Color.White.copy(alpha = 0.07f * flash))
        drawCircle(
            Brush.radialGradient(listOf(Color.White.copy(alpha = flash), accent.glow.copy(alpha = 0.5f * flash), Color.Transparent), Offset(w / 2f, cy), w * 0.45f),
            w * 0.45f, Offset(w / 2f, cy)
        )
    }
    val streak = ((t - 1200f) / 1000f).coerceIn(0f, 1f)
    if (streak > 0f && streak < 1f) {
        val len = w * (0.2f + 0.8f * streak)
        val a = (1f - streak)
        drawLine(
            Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = a), Color.Transparent), startX = w / 2f - len / 2f, endX = w / 2f + len / 2f),
            Offset(w / 2f - len / 2f, cy + h * 0.075f), Offset(w / 2f + len / 2f, cy + h * 0.075f), strokeWidth = 2f
        )
    }
}
