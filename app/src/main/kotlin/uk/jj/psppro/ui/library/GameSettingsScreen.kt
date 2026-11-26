package uk.jj.psppro.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.jj.psppro.data.CheatFile
import uk.jj.psppro.data.Game
import uk.jj.psppro.data.GameOptions
import uk.jj.psppro.data.formatSize
import uk.jj.psppro.data.formatWhen
import uk.jj.psppro.ui.components.GlassButton
import uk.jj.psppro.ui.components.glass
import uk.jj.psppro.ui.controls.CheatsPanel
import uk.jj.psppro.ui.controls.GraphicsPanel
import uk.jj.psppro.ui.theme.LocalAccent
import uk.jj.psppro.ui.theme.Pal

class GameSettingsActions(
    val setOptions: (GameOptions) -> Unit,
    val importCheats: () -> Unit,
    val removeCheats: () -> Unit,
    val shrink: () -> Unit,
    val forgetPlace: () -> Unit,
    val close: () -> Unit,
)

/** Per-game settings from the library: picture, cheats and storage. */
@Composable
fun GameSettingsScreen(
    game: Game,
    options: GameOptions,
    cheats: CheatFile?,
    autoSaveTime: Long,
    shrinkProgress: Float?,
    actions: GameSettingsActions,
) {
    BackHandler(onBack = actions.close)
    Column(Modifier.fillMaxSize().background(Pal.Void).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassButton(null, Icons.AutoMirrored.Rounded.ArrowBack, actions.close, height = 44.dp, contentDescription = "Back")
            Spacer(Modifier.width(12.dp))
            GameIcon(game, Modifier.width(64.dp).height(36.dp), corner = 6)
            Spacer(Modifier.width(10.dp))
            Text(game.displayTitle, color = Pal.Text, fontSize = 18.sp, fontWeight = FontWeight(700), maxLines = 1)
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            Section("Picture")
            Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(16.dp)) {
                GraphicsPanel(options, live = false, onChange = actions.setOptions)
            }
            Section("Cheats")
            Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(16.dp)) {
                CheatsPanel(cheats, options.cheats, onMaster = { actions.setOptions(options.copy(cheats = it)) }, onToggled = {}, onImport = actions.importCheats, onRemove = actions.removeCheats)
            }
            Section("Storage")
            Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(16.dp)) {
                if (autoSaveTime > 0) {
                    Text("Your place in this game was saved ${formatWhen(autoSaveTime).lowercase()}.", color = Pal.Muted, fontSize = 14.sp)
                    Spacer(Modifier.height(8.dp))
                    GlassButton("Forget where I left off", Icons.Rounded.History, actions.forgetPlace, Modifier.fillMaxWidth(), height = 44.dp)
                    Spacer(Modifier.height(14.dp))
                }
                if (game.fileName.endsWith(".iso", ignoreCase = true) && game.parentDoc.isNotBlank()) {
                    Text("Shrink to CSO", color = Pal.Text, fontSize = 15.sp, fontWeight = FontWeight(600))
                    Text(
                        "Makes a compressed copy (usually about half the size, ${formatSize(game.sizeBytes)} now) that plays exactly the same. The copy is checked against the original before you're asked whether to delete the ISO.",
                        color = Pal.Muted, fontSize = 13.sp, lineHeight = 18.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    if (shrinkProgress == null) {
                        GlassButton("Shrink this game", Icons.Rounded.Compress, actions.shrink, Modifier.fillMaxWidth(), height = 44.dp)
                    } else {
                        Text(if (shrinkProgress < 0.8f) "Shrinking… keep PSPPro open" else "Checking the copy…", color = Pal.Text, fontSize = 13.sp)
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { shrinkProgress },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                            color = LocalAccent.current.glow, trackColor = Color(0x22FFFFFF), drawStopIndicator = {}
                        )
                    }
                } else {
                    Text(
                        if (game.fileName.endsWith(".iso", true)) "Look for new games in Settings once, then this game can be shrunk." else "This game is already a compressed file.",
                        color = Pal.Muted, fontSize = 13.sp
                    )
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun Section(t: String) {
    Text(
        t.uppercase(), color = LocalAccent.current.glow, fontSize = 12.sp, fontWeight = FontWeight(700), letterSpacing = 1.5.sp,
        modifier = Modifier.padding(start = 6.dp, top = 16.dp, bottom = 8.dp)
    )
}
