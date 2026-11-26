package uk.jj.psppro.ui.library

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.jj.psppro.data.Game
import uk.jj.psppro.data.Library
import uk.jj.psppro.data.formatPlayTime
import uk.jj.psppro.data.formatSize
import uk.jj.psppro.data.formatWhen
import uk.jj.psppro.ui.components.GlassButton
import uk.jj.psppro.ui.components.PrimaryButton
import uk.jj.psppro.ui.components.rememberArt
import uk.jj.psppro.ui.theme.Pal

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameDetailsSheet(game: Game, onDismiss: () -> Unit, actions: LibraryActions, placeSaved: Long = 0L) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        containerColor = Pal.Night,
        scrimColor = Color(0xAA000000),
        dragHandle = null,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            Header(game)
            Column(Modifier.padding(horizontal = 22.dp)) {
                Spacer(Modifier.height(14.dp))
                Text(game.displayTitle, color = Pal.Text, fontSize = 24.sp, fontWeight = FontWeight(700), lineHeight = 28.sp)
                Spacer(Modifier.height(18.dp))
                if (placeSaved > 0) {
                    PrimaryButton("Continue", Icons.Rounded.PlayArrow, { onDismiss(); actions.resume(game) }, Modifier.fillMaxWidth())
                    Text(
                        "Carries on from where you quit, ${formatWhen(placeSaved).lowercase()}",
                        color = Pal.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (placeSaved > 0) GlassButton("Start the game", Icons.Rounded.RestartAlt, { onDismiss(); actions.play(game) }, Modifier.weight(1f))
                    else PrimaryButton("Play", Icons.Rounded.PlayArrow, { onDismiss(); actions.play(game) }, Modifier.weight(1f))
                    Spacer(Modifier.width(10.dp))
                    GlassButton(
                        null,
                        if (game.favourite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        { actions.toggleFavourite(game) },
                        tint = if (game.favourite) Pal.Danger else Pal.Text,
                        contentDescription = if (game.favourite) "Remove from favourites" else "Add to favourites"
                    )
                    Spacer(Modifier.width(10.dp))
                    GlassButton(null, Icons.Rounded.Tune, { onDismiss(); actions.openSettings(game) }, contentDescription = "Game settings")
                }
                actions.playWithFriend?.let { pf ->
                    if (game.discId.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        GlassButton("Play with a friend", Icons.Rounded.Groups, { onDismiss(); pf(game) }, Modifier.fillMaxWidth())
                    }
                }
                Spacer(Modifier.height(22.dp))
                InfoRow("Disc ID", game.discId.ifBlank { "—" })
                InfoRow("Region", game.regionLabel.ifBlank { "Unknown" })
                InfoRow("Format", game.formatLabel)
                InfoRow("Size", formatSize(game.sizeBytes).ifBlank { "—" })
                InfoRow("Play time", formatPlayTime(game.playSeconds))
                InfoRow("Last played", formatWhen(game.lastPlayed))
                InfoRow("File", game.fileName)
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun Header(game: Game) {
    val context = LocalContext.current
    val bg = rememberArt(if (game.hasBackground) Library.get(context).backgroundFile(game.key) else null)
    Box(Modifier.fillMaxWidth().aspectRatio(480f / 220f)) {
        if (bg != null) {
            Image(bg, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF0B1A3D), Pal.Night))))
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Pal.Night)))
        GameIcon(
            game,
            Modifier.align(Alignment.BottomStart).padding(start = 22.dp).width(144.dp).aspectRatio(144f / 80f)
                .clip(RoundedCornerShape(10.dp)),
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Pal.Muted, fontSize = 14.sp)
        Spacer(Modifier.width(16.dp))
        Text(value, color = Pal.Text, fontSize = 14.sp, fontWeight = FontWeight(500), textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Pal.Hairline))
}
