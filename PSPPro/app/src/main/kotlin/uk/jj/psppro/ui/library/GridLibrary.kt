package uk.jj.psppro.ui.library

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import uk.jj.psppro.data.Game
import uk.jj.psppro.data.formatPlayTime
import uk.jj.psppro.ui.components.MetaPill
import uk.jj.psppro.ui.components.glass
import uk.jj.psppro.ui.components.pressScale
import uk.jj.psppro.ui.theme.Pal

/** Cover grid: every game at a glance. Tap to play, long-press for details. */
@Composable
fun GridLibrary(games: List<Game>, continueGame: Game?, actions: LibraryActions, onContinue: (Game) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(164.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        if (continueGame != null) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "continue") {
                ContinueCard(continueGame, { onContinue(continueGame) }, Modifier.fillMaxWidth().padding(bottom = 4.dp))
            }
        }
        items(games, key = { it.key }) { g ->
            GridCard(g, games.indexOf(g), actions)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GridCard(game: Game, index: Int, actions: LibraryActions) {
    val interaction = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current
    // Cards rise in, one after another, the first time they appear.
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay((index.coerceAtMost(12) * 35).toLong())
        appear.animateTo(1f, tween(380))
    }
    Column(
        Modifier
            .graphicsLayer {
                alpha = appear.value
                translationY = (1f - appear.value) * 28.dp.toPx()
            }
            .pressScale(interaction, 0.96f)
            .glass(RoundedCornerShape(18.dp))
            .combinedClickable(
                interactionSource = interaction, indication = null,
                onClick = { actions.play(game) },
                onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); actions.showDetails(game) },
                onLongClickLabel = "Game details"
            )
            .padding(8.dp)
    ) {
        Box {
            GameIcon(game, Modifier.fillMaxWidth().aspectRatio(144f / 80f), corner = 12)
            if (game.favourite) {
                Box(
                    Modifier.padding(6.dp).size(24.dp).clip(RoundedCornerShape(50)).background(Color(0x99000000)).align(Alignment.TopEnd),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Rounded.Favorite, "Favourite", tint = Pal.Danger, modifier = Modifier.size(14.dp)) }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            game.displayTitle, color = Pal.Text, fontSize = 14.sp, fontWeight = FontWeight(600),
            maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 18.sp,
            modifier = Modifier.padding(horizontal = 4.dp).height(36.dp)
        )
        Spacer(Modifier.height(6.dp))
        Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (game.regionCode.isNotBlank()) { MetaPill(game.regionCode); Spacer(Modifier.size(6.dp)) }
            Text(
                if (game.playSeconds > 0) formatPlayTime(game.playSeconds) else game.formatLabel,
                color = Pal.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(2.dp))
    }
}
