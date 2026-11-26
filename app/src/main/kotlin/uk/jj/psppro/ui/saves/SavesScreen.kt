package uk.jj.psppro.ui.saves

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.jj.psppro.data.Game
import uk.jj.psppro.data.PspSave
import uk.jj.psppro.data.formatSize
import uk.jj.psppro.data.formatWhen
import uk.jj.psppro.ui.components.GlassButton
import uk.jj.psppro.ui.components.glass
import uk.jj.psppro.ui.components.rememberArt
import uk.jj.psppro.ui.library.GameIcon
import uk.jj.psppro.ui.theme.LocalAccent
import uk.jj.psppro.ui.theme.Pal

/** Everything the saves screen shows, worked out off the main thread by the caller. */
data class SavesData(
    val groups: List<SaveGroup> = emptyList(),
    val loaded: Boolean = false,
)

data class SaveGroup(
    val gameId: String,
    val game: Game?,
    val title: String,
    val saves: List<PspSave>,
    val stateCount: Int,
    val stateBytes: Long,
)

class SavesActions(
    val backup: () -> Unit,
    val restore: () -> Unit,
    val importSave: () -> Unit,
    val exportSave: (PspSave) -> Unit,
    val deleteSave: (PspSave) -> Unit,
    val deleteStates: (SaveGroup) -> Unit,
)

@Composable
fun SavesScreen(data: SavesData, actions: SavesActions) {
    var confirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    val accent = LocalAccent.current
    LazyColumn(
        Modifier.fillMaxSize().background(Pal.Void).statusBarsPadding(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Saves", color = Pal.Text, fontSize = 30.sp, fontWeight = FontWeight(700))
            Spacer(Modifier.height(4.dp))
            Text("Game saves and save states live only on this phone. Back them up to a folder you choose.", color = Pal.Muted, fontSize = 14.sp)
        }
        item {
            Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(14.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassButton("Back up all", Icons.Rounded.Backup, actions.backup, Modifier.weight(1f), height = 46.dp)
                    GlassButton("Restore", Icons.Rounded.Restore, {
                        confirm = "Restore a backup? Saves in the backup will replace the same saves on this phone." to actions.restore
                    }, Modifier.weight(1f), height = 46.dp)
                }
                Spacer(Modifier.height(8.dp))
                GlassButton("Add a game save from a file", Icons.Rounded.FileDownload, actions.importSave, Modifier.fillMaxWidth(), height = 46.dp)
            }
        }
        if (data.loaded && data.groups.isEmpty()) {
            item {
                Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.SaveAlt, null, tint = Pal.Muted, modifier = Modifier.size(44.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("No saves yet", color = Pal.Text, fontSize = 18.sp, fontWeight = FontWeight(600))
                    Text("Save in a game, or use Save and load in the game menu.", color = Pal.Muted, fontSize = 14.sp)
                }
            }
        }
        items(data.groups, key = { it.gameId }) { g ->
            Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (g.game != null) GameIcon(g.game, Modifier.width(72.dp).aspectRatio(144f / 80f), corner = 8)
                    else SaveIcon(g.saves.firstOrNull(), Modifier.width(72.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(g.title, color = Pal.Text, fontSize = 16.sp, fontWeight = FontWeight(700), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            buildString {
                                append(g.gameId)
                                if (g.saves.isNotEmpty()) append(" · ${g.saves.size} game save${if (g.saves.size == 1) "" else "s"}")
                                if (g.stateCount > 0) append(" · ${g.stateCount} save state${if (g.stateCount == 1) "" else "s"}")
                            },
                            color = Pal.Muted, fontSize = 12.sp
                        )
                    }
                }
                g.saves.forEach { s ->
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0x0FFFFFFF)).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        SaveIcon(s, Modifier.width(58.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.saveTitle.ifBlank { s.folder.name }, color = Pal.Text, fontSize = 14.sp, fontWeight = FontWeight(600), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (s.detail.isNotBlank()) Text(s.detail.lines().first(), color = Pal.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${formatWhen(s.modified)} · ${formatSize(s.sizeBytes)}", color = Pal.Faint, fontSize = 11.sp)
                        }
                        GlassButton(null, Icons.Rounded.FileUpload, { actions.exportSave(s) }, height = 38.dp, contentDescription = "Save a copy")
                        Spacer(Modifier.width(6.dp))
                        GlassButton(null, Icons.Rounded.DeleteOutline, {
                            confirm = "Delete “${s.saveTitle.ifBlank { s.folder.name }}”? This can't be undone." to { actions.deleteSave(s) }
                        }, height = 38.dp, tint = Pal.Danger, contentDescription = "Delete save")
                    }
                }
                if (g.stateCount > 0) {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Save states use ${formatSize(g.stateBytes)}", color = Pal.Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        GlassButton("Clear", Icons.Rounded.DeleteOutline, {
                            confirm = "Delete all ${g.stateCount} save states for ${g.title}? Game saves are kept." to { actions.deleteStates(g) }
                        }, height = 36.dp, tint = Pal.Danger)
                    }
                }
            }
        }
    }
    confirm?.let { (text, act) ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            containerColor = Pal.Deep,
            text = { Text(text, color = Pal.Text) },
            confirmButton = { TextButton({ confirm = null; act() }) { Text("Yes", color = accent.glow) } },
            dismissButton = { TextButton({ confirm = null }) { Text("Cancel", color = Pal.Muted) } },
        )
    }
}

@Composable
private fun SaveIcon(s: PspSave?, modifier: Modifier) {
    val art = rememberArt(s?.icon)
    Box(modifier.aspectRatio(144f / 80f).clip(RoundedCornerShape(8.dp)).background(Color(0x22FFFFFF)), contentAlignment = Alignment.Center) {
        if (art != null) Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Icon(Icons.Rounded.SaveAlt, null, tint = Pal.Faint, modifier = Modifier.size(20.dp))
    }
}
