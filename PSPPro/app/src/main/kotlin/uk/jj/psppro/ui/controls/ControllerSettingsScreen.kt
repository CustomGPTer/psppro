package uk.jj.psppro.ui.controls

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.StayCurrentLandscape
import androidx.compose.material.icons.rounded.StayCurrentPortrait
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import uk.jj.psppro.controls.ControlsConfig
import uk.jj.psppro.controls.PadInput
import uk.jj.psppro.controls.Psp
import uk.jj.psppro.ui.components.GlassButton
import uk.jj.psppro.ui.components.glass
import uk.jj.psppro.ui.theme.LocalAccent
import uk.jj.psppro.ui.theme.Pal

/** Settings › Controller. */
@Composable
fun ControllerSettingsScreen(
    cfg: ControlsConfig,
    onChange: (ControlsConfig) -> Unit,
    onEditLayout: (portrait: Boolean) -> Unit,
    onMapping: () -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    Column(Modifier.fillMaxSize().background(Pal.Void).statusBarsPadding().navigationBarsPadding()) {
        TopRow("Controller", onClose)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(16.dp)) {
                ControlsPanel(cfg, onChange, onEditLayout = null)
            }
            Spacer(Modifier.height(16.dp))
            Text("BUTTON LAYOUT", color = LocalAccent.current.glow, fontSize = 12.sp, fontWeight = FontWeight(700), letterSpacing = 1.5.sp, modifier = Modifier.padding(start = 6.dp, bottom = 8.dp))
            Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp))) {
                LinkRow(Icons.Rounded.StayCurrentLandscape, "Sideways layout", "Move and resize buttons for landscape") { onEditLayout(false) }
                Box(Modifier.fillMaxWidth().padding(start = 56.dp).height(1.dp).background(Pal.Hairline))
                LinkRow(Icons.Rounded.StayCurrentPortrait, "Upright layout", "Game at the top, buttons below") { onEditLayout(true) }
            }
            Spacer(Modifier.height(16.dp))
            Text("GAME CONTROLLERS", color = LocalAccent.current.glow, fontSize = 12.sp, fontWeight = FontWeight(700), letterSpacing = 1.5.sp, modifier = Modifier.padding(start = 6.dp, bottom = 8.dp))
            Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp))) {
                val pads by produceState(PadInput.connectedControllers()) { while (true) { delay(1500); value = PadInput.connectedControllers() } }
                LinkRow(
                    Icons.Rounded.Gamepad, "Button mapping",
                    if (pads.isEmpty()) "Xbox, PlayStation and 8BitDo controllers work straight away. Connect one in Bluetooth settings."
                    else "Connected: ${pads.joinToString()}",
                    onMapping
                )
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun TopRow(title: String, onBack: () -> Unit) {
    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        GlassButton(null, Icons.AutoMirrored.Rounded.ArrowBack, onBack, height = 44.dp, contentDescription = "Back")
        Spacer(Modifier.width(12.dp))
        Text(title, color = Pal.Text, fontSize = 22.sp, fontWeight = FontWeight(700))
    }
}

@Composable
private fun LinkRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = LocalAccent.current.glow, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Pal.Text, fontSize = 15.sp, fontWeight = FontWeight(600))
            Text(subtitle, color = Pal.Muted, fontSize = 13.sp, lineHeight = 18.sp)
        }
    }
}

/**
 * Settings › Controller › Button mapping. Tap a PSP button, then press the controller button
 * you want for it. [capture] is fed key codes by the activity while waiting.
 */
@Composable
fun PadMappingScreen(
    cfg: ControlsConfig,
    onChange: (ControlsConfig) -> Unit,
    capture: (((Int) -> Unit)?) -> Unit,
    onClose: () -> Unit,
) {
    var waitingFor by remember { mutableStateOf<Pair<Int, String>?>(null) }
    BackHandler { if (waitingFor != null) { waitingFor = null; capture(null) } else onClose() }
    LaunchedEffect(waitingFor) {
        val w = waitingFor
        if (w == null) { capture(null); return@LaunchedEffect }
        capture { code ->
            // A controller button belongs to one PSP button at a time.
            val cleaned = cfg.padMap.mapValues { (_, codes) -> codes - code }
            onChange(cfg.copy(padMap = cleaned + (w.first to listOf(code))))
            waitingFor = null
        }
    }
    Box(Modifier.fillMaxSize().background(Pal.Void)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            TopRow("Button mapping", onClose)
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
                Text("Tap a PSP button, then press the button you want on your controller.", color = Pal.Muted, fontSize = 14.sp, modifier = Modifier.padding(start = 4.dp, bottom = 12.dp))
                Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp))) {
                    Psp.mappable.forEachIndexed { i, (bit, name) ->
                        if (i > 0) Box(Modifier.fillMaxWidth().padding(start = 16.dp).height(1.dp).background(Pal.Hairline))
                        Row(Modifier.fillMaxWidth().clickable { waitingFor = bit to name }.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(name, color = Pal.Text, fontSize = 15.sp, fontWeight = FontWeight(600), modifier = Modifier.weight(1f))
                            val codes = cfg.padMap[bit].orEmpty()
                            Text(if (codes.isEmpty()) "Not set" else codes.joinToString { ControlsConfig.keyName(it) }, color = if (codes.isEmpty()) Pal.Faint else Pal.Muted, fontSize = 14.sp)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                GlassButton("Back to the usual mapping", Icons.Rounded.RestartAlt, { onChange(cfg.copy(padMap = ControlsConfig.DEFAULT_PAD)) }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(28.dp))
            }
        }
        AnimatedVisibility(waitingFor != null, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(Color(0xCC000000)).clickable { waitingFor = null }, contentAlignment = Alignment.Center) {
                Column(
                    Modifier.widthIn(max = 360.dp).padding(24.dp).glass(RoundedCornerShape(24.dp), strong = true).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Rounded.Gamepad, null, tint = LocalAccent.current.glow, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("Press a button for ${waitingFor?.second ?: ""}", color = Pal.Text, fontSize = 18.sp, fontWeight = FontWeight(700), textAlign = TextAlign.Center)
                    Spacer(Modifier.height(6.dp))
                    Text("Tap anywhere to cancel", color = Pal.Muted, fontSize = 13.sp)
                }
            }
        }
    }
}
