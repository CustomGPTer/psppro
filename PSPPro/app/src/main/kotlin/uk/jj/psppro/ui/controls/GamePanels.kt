package uk.jj.psppro.ui.controls

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.jj.psppro.data.CheatFile
import uk.jj.psppro.data.GameOptions
import uk.jj.psppro.ui.components.Chip
import uk.jj.psppro.ui.components.GlassButton
import uk.jj.psppro.ui.theme.LocalAccent
import uk.jj.psppro.ui.theme.Pal

/** One-tap picture presets, with every detail underneath for people who want it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GraphicsPanel(o: GameOptions, live: Boolean, onChange: (GameOptions) -> Unit) {
    var advanced by remember { mutableStateOf(o.preset == GameOptions.PRESET_CUSTOM) }
    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PresetCard(Icons.Rounded.BatterySaver, "Battery", "Longest play", o.preset == GameOptions.PRESET_BATTERY, Modifier.weight(1f)) { onChange(o.withPreset(GameOptions.PRESET_BATTERY)) }
            PresetCard(Icons.Rounded.Balance, "Balanced", "Sharp and smooth", o.preset == GameOptions.PRESET_BALANCED, Modifier.weight(1f)) { onChange(o.withPreset(GameOptions.PRESET_BALANCED)) }
            PresetCard(Icons.Rounded.HighQuality, "Max", "Sharpest picture", o.preset == GameOptions.PRESET_MAX, Modifier.weight(1f)) { onChange(o.withPreset(GameOptions.PRESET_MAX)) }
        }
        Spacer(Modifier.height(16.dp))
        Label("Screen filter")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GameOptions.filters.forEach { (id, name) -> Chip(name, o.filter == id, { onChange(o.copy(filter = id)) }) }
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth().clickable { advanced = !advanced }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Tune, null, tint = LocalAccent.current.glow, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(if (advanced) "Hide the details" else "Show every setting", color = Pal.Text, fontSize = 14.sp, fontWeight = FontWeight(600))
        }
        if (advanced) {
            Spacer(Modifier.height(6.dp))
            Label("Sharpness (game drawn at)")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..5).forEach { r -> Chip(if (r == 1) "1× (original)" else "$r×", o.resolution == r, { onChange(o.copy(resolution = r, preset = GameOptions.PRESET_CUSTOM)) }) }
            }
            Spacer(Modifier.height(12.dp))
            Label("Smoother textures")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1 to "Off", 2 to "2×", 3 to "3×", 4 to "4×").forEach { (v, l) -> Chip(l, o.texScale == v, { onChange(o.copy(texScale = v, preset = GameOptions.PRESET_CUSTOM)) }) }
            }
            Spacer(Modifier.height(12.dp))
            Label("Detail at a distance")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to "Off", 1 to "2×", 2 to "4×", 3 to "8×", 4 to "16×").forEach { (v, l) -> Chip(l, o.aniso == v, { onChange(o.copy(aniso = v, preset = GameOptions.PRESET_CUSTOM)) }) }
            }
            Spacer(Modifier.height(12.dp))
            Label("Skip frames when the phone is struggling")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Never", o.frameSkip == 0 && !o.autoSkip, { onChange(o.copy(frameSkip = 0, autoSkip = false, preset = GameOptions.PRESET_CUSTOM)) })
                Chip("When needed", o.autoSkip, { onChange(o.copy(frameSkip = maxOf(o.frameSkip, 1), autoSkip = true, preset = GameOptions.PRESET_CUSTOM)) })
                Chip("1", o.frameSkip == 1 && !o.autoSkip, { onChange(o.copy(frameSkip = 1, autoSkip = false, preset = GameOptions.PRESET_CUSTOM)) })
                Chip("2", o.frameSkip == 2 && !o.autoSkip, { onChange(o.copy(frameSkip = 2, autoSkip = false, preset = GameOptions.PRESET_CUSTOM)) })
            }
            Spacer(Modifier.height(10.dp))
            ToggleRow("Show frames per second", null, o.showFps) { onChange(o.copy(showFps = it)) }
            ToggleRow(
                "Vulkan graphics", if (live) "Changes take effect next time you start the game" else "Turn off only if a game shows glitches; uses OpenGL instead",
                o.vulkan
            ) { onChange(o.copy(vulkan = it)) }
        }
    }
}

@Composable
private fun PresetCard(icon: ImageVector, title: String, sub: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val accent = LocalAccent.current
    Column(
        modifier.clip(RoundedCornerShape(16.dp))
            .background(if (selected) accent.main.copy(alpha = 0.30f) else Color(0x14FFFFFF))
            .clickable(onClick = onClick)
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, null, tint = if (selected) Color.White else accent.glow, modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(6.dp))
        Text(title, color = Pal.Text, fontSize = 14.sp, fontWeight = FontWeight(700))
        Text(sub, color = Pal.Muted, fontSize = 11.sp)
    }
}

@Composable
private fun Label(t: String) {
    Text(t, color = Pal.Text, fontSize = 14.sp, fontWeight = FontWeight(600), modifier = Modifier.padding(bottom = 8.dp))
}

@Composable
fun ToggleRow(title: String, subtitle: String?, value: Boolean, onChange: (Boolean) -> Unit) {
    val accent = LocalAccent.current
    Row(Modifier.fillMaxWidth().clickable { onChange(!value) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Pal.Text, fontSize = 14.sp, fontWeight = FontWeight(600))
            if (subtitle != null) Text(subtitle, color = Pal.Muted, fontSize = 12.sp)
        }
        Switch(
            value, onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = accent.main, checkedThumbColor = Color.White, uncheckedTrackColor = Color(0x22FFFFFF), uncheckedThumbColor = Pal.Muted, uncheckedBorderColor = Color.Transparent)
        )
    }
}

/** Cheats from a file the user adds. [onImport] is null in-game (files are added from the library). */
@Composable
fun CheatsPanel(file: CheatFile?, masterOn: Boolean, onMaster: (Boolean) -> Unit, onToggled: () -> Unit, onImport: (() -> Unit)?, onRemove: (() -> Unit)? = null) {
    var version by remember { mutableIntStateOf(0) }
    var master by remember { mutableStateOf(masterOn) }
    val cheats = remember(version, file) { file?.list().orEmpty() }
    Column {
        if (file == null) {
            Text("This game has no disc ID, so cheats can't be used with it.", color = Pal.Muted, fontSize = 14.sp)
            return@Column
        }
        if (cheats.isEmpty()) {
            Text(
                "No cheats for this game yet. Add a CWCheat file (.ini, .db or .txt) you already have — PSPPro keeps just the part for this game. Nothing is downloaded.",
                color = Pal.Muted, fontSize = 14.sp, lineHeight = 20.sp
            )
            if (onImport == null) {
                Spacer(Modifier.height(8.dp))
                Text("Add a cheat file from the game's details in your library.", color = Pal.Faint, fontSize = 12.sp)
            }
        } else {
            ToggleRow("Use cheats", "Some games can misbehave with cheats on", master) { master = it; onMaster(it) }
            Spacer(Modifier.height(6.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0x0FFFFFFF))) {
                cheats.forEachIndexed { i, c ->
                    if (i > 0) Box(Modifier.fillMaxWidth().padding(start = 14.dp).height(1.dp).background(Pal.Hairline))
                    Row(Modifier.padding(start = 14.dp, end = 6.dp)) {
                        ToggleRow(c.name, null, c.enabled) { on -> file.setEnabled(c, on); version++; onToggled() }
                    }
                }
            }
        }
        if (onImport != null) {
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassButton(if (cheats.isEmpty()) "Add cheat file" else "Replace cheat file", Icons.Rounded.FileOpen, onImport, Modifier.weight(1f), height = 44.dp)
                if (cheats.isNotEmpty() && onRemove != null) GlassButton(null, Icons.Rounded.DeleteOutline, { onRemove(); version++ }, height = 44.dp, tint = Pal.Danger, contentDescription = "Remove cheats")
            }
        }
    }
}
