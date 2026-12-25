package uk.jj.psppro.ui.controls

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.StayCurrentLandscape
import androidx.compose.material.icons.rounded.StayCurrentPortrait
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.jj.psppro.controls.ControlsConfig
import uk.jj.psppro.controls.SkinPreview
import uk.jj.psppro.controls.Skins
import uk.jj.psppro.ui.components.Chip
import uk.jj.psppro.ui.components.GlassButton
import uk.jj.psppro.ui.theme.LocalAccent
import uk.jj.psppro.ui.theme.Pal

/** Controller look and feel. Used in Settings and in the in-game menu. */
@Composable
fun ControlsPanel(
    cfg: ControlsConfig,
    onChange: (ControlsConfig) -> Unit,
    onEditLayout: (() -> Unit)?,
    showOrientation: Boolean = true,
) {
    val accent = LocalAccent.current
    Column {
        Heading("Skin", Skins.resolve(cfg).name)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(Skins.all + listOf(Skins.custom(Color(cfg.customColour)))) { skin ->
                val sel = cfg.skin == skin.id
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(width = 112.dp, height = 64.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Brush.verticalGradient(listOf(Color(0xFF3A4766), Color(0xFF1A2033))))
                            .border(if (sel) 2.dp else 1.dp, if (sel) accent.glow else Pal.Hairline, RoundedCornerShape(14.dp))
                            .clickable { onChange(cfg.copy(skin = skin.id, opacity = skin.defaultOpacity)) },
                        contentAlignment = Alignment.Center
                    ) {
                        SkinPreview(skin, Modifier.fillMaxWidth().height(56.dp))
                        if (sel) Box(
                            Modifier.align(Alignment.TopEnd).padding(5.dp).size(18.dp).clip(CircleShape).background(accent.main),
                            contentAlignment = Alignment.Center
                        ) { Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(12.dp)) }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(skin.name, color = if (sel) Pal.Text else Pal.Muted, fontSize = 12.sp, fontWeight = FontWeight(600))
                }
            }
        }
        if (cfg.skin == Skins.CUSTOM_ID) {
            Spacer(Modifier.height(14.dp))
            ColourPicker(Color(cfg.customColour)) { onChange(cfg.copy(customColour = it.toArgb())) }
        }

        Spacer(Modifier.height(18.dp))
        Heading("See-through", "${(cfg.opacity * 100).toInt()}%")
        Slider(
            cfg.opacity, { onChange(cfg.copy(opacity = it)) }, valueRange = 0.2f..1f,
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = accent.main, inactiveTrackColor = Color(0x33FFFFFF))
        )
        Heading("Size", "${(cfg.size * 100).toInt()}%")
        Slider(
            cfg.size, { onChange(cfg.copy(size = it)) }, valueRange = 0.7f..1.4f,
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = accent.main, inactiveTrackColor = Color(0x33FFFFFF))
        )

        Spacer(Modifier.height(8.dp))
        Heading("Stick", if (cfg.floatingStick) "Appears where your thumb lands" else "Stays in one place")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Fixed", !cfg.floatingStick, { onChange(cfg.copy(floatingStick = false)) })
            Chip("Floating", cfg.floatingStick, { onChange(cfg.copy(floatingStick = true)) })
        }

        Spacer(Modifier.height(18.dp))
        Heading("Vibration on press", null)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Off", "Light", "Medium", "Strong").forEachIndexed { i, l ->
                Chip(l, cfg.haptics == i, { onChange(cfg.copy(haptics = i)) })
            }
        }

        if (showOrientation) {
            Spacer(Modifier.height(18.dp))
            Heading("Screen", when (cfg.orientation) {
                ControlsConfig.ORIENT_LANDSCAPE -> "Always sideways"
                ControlsConfig.ORIENT_PORTRAIT -> "Always upright, controls below the game"
                else -> "Turns with the phone"
            })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Auto", cfg.orientation == ControlsConfig.ORIENT_AUTO, { onChange(cfg.copy(orientation = ControlsConfig.ORIENT_AUTO)) }, Icons.Rounded.ScreenRotation)
                Chip("Landscape", cfg.orientation == ControlsConfig.ORIENT_LANDSCAPE, { onChange(cfg.copy(orientation = ControlsConfig.ORIENT_LANDSCAPE)) }, Icons.Rounded.StayCurrentLandscape)
                Chip("Portrait", cfg.orientation == ControlsConfig.ORIENT_PORTRAIT, { onChange(cfg.copy(orientation = ControlsConfig.ORIENT_PORTRAIT)) }, Icons.Rounded.StayCurrentPortrait)
            }
        }

        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth().clickable { onChange(cfg.copy(hideWithController = !cfg.hideWithController)) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Hide when a controller is used", color = Pal.Text, fontSize = 15.sp, fontWeight = FontWeight(600))
                Text("On-screen buttons come back when you touch the screen", color = Pal.Muted, fontSize = 13.sp)
            }
            Switch(
                cfg.hideWithController, { onChange(cfg.copy(hideWithController = it)) },
                colors = SwitchDefaults.colors(checkedTrackColor = accent.main, checkedThumbColor = Color.White, uncheckedTrackColor = Color(0x22FFFFFF), uncheckedThumbColor = Pal.Muted, uncheckedBorderColor = Color.Transparent)
            )
        }

        if (onEditLayout != null) {
            Spacer(Modifier.height(14.dp))
            GlassButton("Move and resize buttons", Icons.Rounded.OpenWith, onEditLayout, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun Heading(title: String, value: String?) {
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
        Text(title, color = Pal.Text, fontSize = 15.sp, fontWeight = FontWeight(600))
        Spacer(Modifier.width(8.dp))
        if (value != null) Text(value, color = Pal.Muted, fontSize = 13.sp)
    }
}

private val presets = listOf(
    0xFF3D8BFF, 0xFF8A7CFF, 0xFFFF4D6D, 0xFF2FD39A, 0xFFFFA23D, 0xFFFF6FB5, 0xFF22C7D6, 0xFF9AA7BD, 0xFFFFD23F, 0xFF0F0F12,
).map { Color(it) }

@Composable
private fun ColourPicker(colour: Color, onColour: (Color) -> Unit) {
    val hsvNow = FloatArray(3)
    android.graphics.Color.colorToHSV(colour.toArgb(), hsvNow)
    val hsvState = androidx.compose.runtime.rememberUpdatedState(hsvNow)
    val pickState = androidx.compose.runtime.rememberUpdatedState(onColour)
    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            presets.forEach { c ->
                Box(
                    Modifier.size(28.dp).clip(CircleShape).background(c)
                        .border(if (c.toArgb() == colour.toArgb()) 2.dp else 1.dp, if (c.toArgb() == colour.toArgb()) Color.White else Pal.Hairline, CircleShape)
                        .clickable { onColour(c) }
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        // Hue strip: drag along it to pick any colour.
        val hues = List(13) { Color(android.graphics.Color.HSVToColor(floatArrayOf(it * 30f, 0.8f, 1f))) }
        fun pick(x: Float, w: Float) {
            val h = (x / w).coerceIn(0f, 1f) * 360f
            val cur = hsvState.value
            pickState.value(Color(android.graphics.Color.HSVToColor(floatArrayOf(h, cur[1].coerceAtLeast(0.55f), cur[2].coerceAtLeast(0.5f)))))
        }
        Canvas(
            Modifier.fillMaxWidth().height(28.dp).clip(RoundedCornerShape(14.dp))
                .pointerInput(Unit) { detectTapGestures { pick(it.x, size.width.toFloat()) } }
                .pointerInput(Unit) { detectDragGestures { ch, _ -> pick(ch.position.x, size.width.toFloat()) } }
        ) {
            drawRect(Brush.horizontalGradient(hues))
            val x = hsvNow[0] / 360f * size.width
            drawCircle(Color.White, size.height * 0.42f, Offset(x, size.height / 2f))
            drawCircle(colour, size.height * 0.32f, Offset(x, size.height / 2f))
        }
        Spacer(Modifier.height(10.dp))
        // Brightness strip.
        Canvas(
            Modifier.fillMaxWidth().height(22.dp).clip(RoundedCornerShape(11.dp))
                .pointerInput(Unit) {
                    detectDragGestures { ch, _ ->
                        val v = (ch.position.x / size.width).coerceIn(0.08f, 1f)
                        val cur = hsvState.value
                        pickState.value(Color(android.graphics.Color.HSVToColor(floatArrayOf(cur[0], cur[1], v))))
                    }
                }
        ) {
            drawRect(Brush.horizontalGradient(listOf(Color.Black, Color(android.graphics.Color.HSVToColor(floatArrayOf(hsvNow[0], hsvNow[1], 1f))))))
            val x = hsvNow[2] * size.width
            drawCircle(Color.White, size.height * 0.42f, Offset(x, size.height / 2f))
        }
    }
}
