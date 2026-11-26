package uk.jj.psppro.ui.controls

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.jj.psppro.controls.ControlsConfig
import uk.jj.psppro.controls.ControllerOverlay
import uk.jj.psppro.controls.Layouts
import uk.jj.psppro.controls.NoPad
import uk.jj.psppro.controls.Part
import uk.jj.psppro.ui.components.GlassButton
import uk.jj.psppro.ui.components.PrimaryButton
import uk.jj.psppro.ui.components.glass
import uk.jj.psppro.ui.theme.Pal

/** Toolbar shown while moving and resizing on-screen buttons. */
@Composable
fun EditToolbar(
    cfg: ControlsConfig,
    portrait: Boolean,
    selected: Part?,
    onChange: (ControlsConfig) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val layout = cfg.layout(portrait)
    Column(
        modifier.glass(RoundedCornerShape(22.dp), strong = true).padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            if (selected == null) "Drag any button to move it · tap one to resize or hide it" else selected.label,
            color = Pal.Text, fontSize = 14.sp, fontWeight = FontWeight(600)
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (selected != null) {
                val pl = layout.getValue(selected)
                GlassButton(null, Icons.Rounded.Remove, {
                    onChange(cfg.withLayout(portrait, layout + (selected to pl.copy(scale = (pl.scale - 0.1f).coerceAtLeast(0.5f)))))
                }, height = 42.dp, contentDescription = "Smaller")
                Text("${(pl.scale * 100).toInt()}%", color = Pal.Text, fontSize = 14.sp, modifier = Modifier.width(48.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                GlassButton(null, Icons.Rounded.Add, {
                    onChange(cfg.withLayout(portrait, layout + (selected to pl.copy(scale = (pl.scale + 0.1f).coerceAtMost(2f)))))
                }, height = 42.dp, contentDescription = "Bigger")
                GlassButton(
                    if (pl.visible) "Hide" else "Show", if (pl.visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    { onChange(cfg.withLayout(portrait, layout + (selected to pl.copy(visible = !pl.visible)))) }, height = 42.dp
                )
            }
            GlassButton("Reset", Icons.Rounded.RestartAlt, {
                onChange(cfg.withLayout(portrait, if (portrait) Layouts.portrait else Layouts.landscape))
            }, height = 42.dp)
            PrimaryButton("Done", Icons.Rounded.Check, onDone, height = 42.dp)
        }
    }
}

/**
 * Full-screen layout editor used from Settings: a stand-in game screen with the controller on top.
 * Hidden pieces still show here (faintly) so they can be brought back.
 */
@Composable
fun LayoutEditorScreen(
    cfg: ControlsConfig,
    portrait: Boolean,
    selected: Part?,
    onSelect: (Part?) -> Unit,
    onChange: (ControlsConfig) -> Unit,
    onDone: () -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        MockGameScreen(portrait)
        val shown = cfg.withLayout(portrait, cfg.layout(portrait).mapValues { it.value.copy(visible = true) })
        ControllerOverlay(
            shown, portrait, NoPad, editing = true, selected = selected, onSelect = onSelect,
            onLayoutChange = { lay ->
                // Keep each piece's own shown/hidden choice while moving it.
                val real = cfg.layout(portrait)
                onChange(cfg.withLayout(portrait, lay.mapValues { (k, v) -> v.copy(visible = real[k]?.visible ?: true) }))
            }
        )
        EditToolbar(
            cfg, portrait, selected, onChange, onDone,
            if (portrait) Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 70.dp, start = 12.dp, end = 12.dp)
            else Modifier.align(Alignment.Center)
        )
    }
}

/** A stand-in for the game picture, the same size and place the real one will be. */
@Composable
fun MockGameScreen(portrait: Boolean) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Color(0xFF05070D))
            val w = size.width
            val h = size.height
            val gw: Float
            val gh: Float
            if (portrait) { gw = w; gh = w * 272f / 480f } else { gh = h; gw = h * 480f / 272f }
            val top = if (portrait) h * 0.06f else 0f
            val left = (w - gw) / 2f
            drawRect(
                Brush.linearGradient(listOf(Color(0xFF1B2F5E), Color(0xFF0C1430), Color(0xFF241245)), Offset(left, top), Offset(left + gw, top + gh)),
                Offset(left, top), Size(gw, gh)
            )
            drawRect(Color(0x33FFFFFF), Offset(left, top), Size(gw, gh), style = Stroke(2f))
            // Horizon lines, so it reads as "the game goes here".
            for (i in 1..5) {
                val y = top + gh * (0.55f + i * 0.08f)
                drawLine(Color(0x226FD3FF), Offset(left, y), Offset(left + gw, y), 1.5f)
            }
        }
    }
}
