package uk.jj.psppro.ui.components

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uk.jj.psppro.ui.theme.LocalAccent
import uk.jj.psppro.ui.theme.Pal
import java.io.File

/** Small in-memory cache of decoded game art. */
object ArtCache {
    /** Where art is decoded. Tests swap this so everything stays on one thread. */
    @Volatile var dispatcher: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.IO

    private val cache = object : LruCache<String, ImageBitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    fun peek(file: File): ImageBitmap? = cache.get(file.path + file.lastModified())

    suspend fun load(file: File): ImageBitmap? = withContext(dispatcher) {
        val k = file.path + file.lastModified()
        cache.get(k) ?: run {
            if (!file.exists()) return@withContext null
            val bmp = try { BitmapFactory.decodeFile(file.path) } catch (_: Throwable) { null } ?: return@withContext null
            bmp.asImageBitmap().also { cache.put(k, it) }
        }
    }

    fun clear() = cache.evictAll()
}

@Composable
fun rememberArt(file: File?): ImageBitmap? {
    val art by produceState(initialValue = file?.let { ArtCache.peek(it) }, file, file?.lastModified()) {
        value = file?.let { ArtCache.load(it) }
    }
    return art
}

/** Frosted-glass panel used throughout the app. */
fun Modifier.glass(shape: Shape = RoundedCornerShape(20.dp), strong: Boolean = false): Modifier =
    this.clip(shape)
        .background(
            Brush.verticalGradient(
                if (strong) listOf(Color(0x33FFFFFF), Color(0x14FFFFFF)) else listOf(Color(0x1FFFFFFF), Color(0x0AFFFFFF))
            )
        )
        .border(1.dp, Brush.verticalGradient(listOf(Color(0x40FFFFFF), Color(0x0DFFFFFF))), shape)

/** Gentle press-in scale, for anything tappable. */
@Composable
fun Modifier.pressScale(interaction: MutableInteractionSource, pressed: Float = 0.95f): Modifier {
    val isPressed by interaction.collectIsPressedAsState()
    val s by animateFloatAsState(if (isPressed) pressed else 1f, spring(dampingRatio = 0.55f, stiffness = 600f), label = "press")
    return this.graphicsLayer { scaleX = s; scaleY = s }
}

@Composable
fun PrimaryButton(
    text: String,
    icon: ImageVector?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 52.dp,
) {
    val accent = LocalAccent.current
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier
            .pressScale(interaction)
            .height(height)
            .clip(RoundedCornerShape(50))
            .background(Brush.horizontalGradient(listOf(accent.main, accent.glow.copy(alpha = 0.95f))))
            .border(1.dp, Color(0x55FFFFFF), RoundedCornerShape(50))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = Color.White, fontWeight = FontWeight(700), fontSize = 16.sp)
    }
}

@Composable
fun GlassButton(
    text: String?,
    icon: ImageVector?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Pal.Text,
    height: Dp = 52.dp,
    contentDescription: String? = text,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier
            .pressScale(interaction)
            .height(height)
            .glass(RoundedCornerShape(50))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = if (text == null) 14.dp else 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) Icon(icon, contentDescription, tint = tint, modifier = Modifier.size(22.dp))
        if (icon != null && text != null) Spacer(Modifier.width(8.dp))
        if (text != null) Text(text, color = tint, fontWeight = FontWeight(600), fontSize = 15.sp)
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit, icon: ImageVector? = null) {
    val accent = LocalAccent.current
    val interaction = remember { MutableInteractionSource() }
    val bg by animateFloatAsState(if (selected) 1f else 0f, label = "chip")
    Row(
        Modifier
            .pressScale(interaction)
            .height(36.dp)
            .clip(RoundedCornerShape(50))
            .background(accent.main.copy(alpha = 0.28f * bg))
            .border(1.dp, if (selected) accent.glow.copy(alpha = 0.6f) else Pal.Hairline, RoundedCornerShape(50))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, null, tint = if (selected) Pal.Text else Pal.Muted, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, color = if (selected) Pal.Text else Pal.Muted, fontWeight = FontWeight(600), fontSize = 13.sp)
    }
}

@Composable
fun MetaPill(text: String, modifier: Modifier = Modifier, color: Color = Pal.Muted) {
    Box(
        modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0x1AFFFFFF))
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(text, color = color, fontSize = 11.sp, fontWeight = FontWeight(600), letterSpacing = 0.5.sp)
    }
}

@Composable
fun RowScope.Gap(w: Dp) = Spacer(Modifier.width(w))
