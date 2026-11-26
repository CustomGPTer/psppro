package uk.jj.psppro.ui.components

import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import uk.jj.psppro.ui.theme.Accent
import uk.jj.psppro.ui.theme.Pal
import kotlin.math.PI
import kotlin.math.sin

/** One flowing ribbon of light, as on the PSP home menu. */
private data class Ribbon(
    val baseY: Float,      // 0..1 of height
    val amp: Float,        // 0..1 of height
    val waveLen: Float,    // in widths
    val speed: Float,      // radians per second
    val thickness: Float,  // 0..1 of height
    val alpha: Float,
    val phase: Float,
)

private val ribbons = listOf(
    Ribbon(0.58f, 0.060f, 1.30f, 0.32f, 0.16f, 0.16f, 0.0f),
    Ribbon(0.62f, 0.045f, 0.95f, -0.24f, 0.10f, 0.13f, 1.7f),
    Ribbon(0.55f, 0.075f, 1.75f, 0.18f, 0.22f, 0.09f, 3.1f),
    Ribbon(0.66f, 0.030f, 0.70f, 0.41f, 0.05f, 0.20f, 4.4f),
)

/**
 * Animated background: a deep gradient sky with slow ribbons of light.
 * [intensity] scales brightness (used by the opening screen), [animate] can be turned off to save battery.
 */
@Composable
fun WaveBackground(
    accent: Accent,
    modifier: Modifier = Modifier.fillMaxSize(),
    animate: Boolean = true,
    intensity: Float = 1f,
) {
    val time = remember { mutableFloatStateOf(0f) }
    if (animate) {
        LaunchedEffect(Unit) {
            val start = withInfiniteAnimationFrameMillis { it }
            while (true) {
                withInfiniteAnimationFrameMillis { now -> time.floatValue = (now - start) / 1000f }
            }
        }
    }
    Canvas(modifier) {
        drawSky(accent)
        val t = time.floatValue
        ribbons.forEach { drawRibbon(it, t, accent, intensity) }
        drawSparkles(t, accent, intensity)
    }
}

internal fun DrawScope.drawSky(accent: Accent) {
    drawRect(
        Brush.verticalGradient(
            0f to lerp(Pal.Void, accent.deep, 0.35f),
            0.55f to lerp(Pal.Night, accent.deep, 0.85f),
            1f to Pal.Void,
        )
    )
    drawRect(
        Brush.radialGradient(
            colors = listOf(accent.main.copy(alpha = 0.18f), Color.Transparent),
            center = Offset(size.width * 0.78f, size.height * 0.18f),
            radius = size.maxDimension * 0.65f,
        )
    )
}

private fun ribbonY(r: Ribbon, x: Float, w: Float, h: Float, t: Float): Float {
    val k = (2f * PI.toFloat()) / (r.waveLen * w)
    val a = r.amp * h
    return r.baseY * h +
        a * sin(k * x + r.speed * t + r.phase) +
        a * 0.35f * sin(k * 2.3f * x - r.speed * 1.6f * t + r.phase * 0.5f)
}

private fun DrawScope.drawRibbon(r: Ribbon, t: Float, accent: Accent, intensity: Float) {
    val w = size.width
    val h = size.height
    val steps = 64
    val top = Path()
    val fill = Path()
    val thick = r.thickness * h
    for (i in 0..steps) {
        val x = w * i / steps
        val y = ribbonY(r, x, w, h, t)
        if (i == 0) { top.moveTo(x, y); fill.moveTo(x, y) } else { top.lineTo(x, y); fill.lineTo(x, y) }
    }
    for (i in steps downTo 0) {
        val x = w * i / steps
        val y = ribbonY(r, x, w, h, t * 0.8f + 0.6f) + thick
        fill.lineTo(x, y)
    }
    fill.close()
    val a = (r.alpha * intensity).coerceIn(0f, 1f)
    drawPath(
        fill,
        Brush.verticalGradient(
            listOf(accent.glow.copy(alpha = a), accent.main.copy(alpha = a * 0.35f), Color.Transparent),
            startY = r.baseY * h - r.amp * h,
            endY = r.baseY * h + thick + r.amp * h,
        )
    )
    // Glowing edge: wide soft strokes under a fine bright one.
    val edge = Brush.horizontalGradient(
        listOf(Color.Transparent, accent.glow.copy(alpha = a * 2.2f), Color.White.copy(alpha = a * 2.6f), accent.glow.copy(alpha = a * 2.2f), Color.Transparent)
    )
    drawPath(top, edge, style = Stroke(width = 10f, cap = StrokeCap.Round), alpha = 0.18f)
    drawPath(top, edge, style = Stroke(width = 4f, cap = StrokeCap.Round), alpha = 0.45f)
    drawPath(top, edge, style = Stroke(width = 1.4f, cap = StrokeCap.Round), alpha = 1f)
}

private fun DrawScope.drawSparkles(t: Float, accent: Accent, intensity: Float) {
    // A few slow drifting motes of light. Positions are fixed pseudo-random, so no allocation per frame.
    for (i in 0 until 18) {
        val seed = i * 9301 + 49297
        val bx = ((seed * 7) % 1000) / 1000f
        val by = ((seed * 13) % 1000) / 1000f
        val sp = 0.008f + ((seed % 7) / 7f) * 0.012f
        val x = ((bx + t * sp) % 1f) * size.width
        val y = (0.35f + by * 0.5f) * size.height + sin(t * 0.7f + i) * 8f
        val tw = 0.5f + 0.5f * sin(t * (1.1f + i * 0.13f) + i)
        val r = 1.2f + (i % 3) * 0.7f
        drawCircle(accent.glow.copy(alpha = 0.10f * tw * intensity), r * 4f, Offset(x, y))
        drawCircle(Color.White.copy(alpha = 0.55f * tw * intensity), r, Offset(x, y))
    }
}
