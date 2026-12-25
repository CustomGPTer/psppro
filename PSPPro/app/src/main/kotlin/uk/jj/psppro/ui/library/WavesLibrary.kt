package uk.jj.psppro.ui.library

import android.view.HapticFeedbackConstants
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import uk.jj.psppro.data.Game
import uk.jj.psppro.data.Library
import uk.jj.psppro.data.formatPlayTime
import uk.jj.psppro.data.formatSize
import uk.jj.psppro.data.formatWhen
import uk.jj.psppro.ui.components.GlassButton
import uk.jj.psppro.ui.components.MetaPill
import uk.jj.psppro.ui.components.PrimaryButton
import uk.jj.psppro.ui.components.rememberArt
import uk.jj.psppro.ui.theme.LocalAccent
import uk.jj.psppro.ui.theme.Pal
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * PSP-menu style library: the highlighted game's own background art fills the screen behind
 * slow ribbons of light, and its icon sits large in a row you sweep through with a thumb.
 */
@Composable
fun WavesLibrary(games: List<Game>, continueGame: Game?, actions: LibraryActions, onContinue: (Game) -> Unit, onFocus: (Game) -> Unit) {
    var selected by rememberSaveable(games.size) { mutableIntStateOf(0) }
    if (selected > games.lastIndex) selected = games.lastIndex.coerceAtLeast(0)
    val game = games.getOrNull(selected) ?: return
    LaunchedEffect(game.key) { onFocus(game) }

    Box(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val landscape = maxWidth > maxHeight
            Column(Modifier.fillMaxSize()) {
                if (continueGame != null && !landscape) {
                    ContinueCard(continueGame, { onContinue(continueGame) }, Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                }
                Spacer(Modifier.weight(if (landscape) 0.6f else 1f))
                IconCarousel(games, selected, onSelect = { selected = it }, onPlay = actions.play)
                Spacer(Modifier.height(if (landscape) 10.dp else 22.dp))
                AnimatedDetails(game) { g -> GameDetailsPanel(g, actions) }
                Spacer(Modifier.weight(if (landscape) 0.4f else 0.6f))
                if (continueGame != null && landscape) {
                    ContinueCard(continueGame, { onContinue(continueGame) }, Modifier.padding(start = 20.dp, bottom = 10.dp))
                }
            }
        }
    }
}

@Composable
fun BackgroundArt(game: Game, animate: Boolean) {
    val context = LocalContext.current
    Crossfade(game.key, animationSpec = tween(600), label = "bg") { key ->
        val g = remember(key) { game }
        val file = if (g.hasBackground) Library.get(context).backgroundFile(g.key) else null
        val art = rememberArt(file)
        if (art != null) {
            val drift = if (animate) {
                val t = rememberInfiniteTransition(label = "kenburns")
                t.animateFloat(0f, 1f, infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Reverse), label = "kb").value
            } else 0f
            Image(
                art, null,
                Modifier.fillMaxSize().graphicsLayer {
                    val s = 1.04f + 0.05f * drift
                    scaleX = s; scaleY = s
                    translationX = (drift - 0.5f) * 24f
                    alpha = 0.55f
                },
                contentScale = ContentScale.Crop
            )
        }
    }
    // Keep the text readable whatever the art.
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(0f to Color(0x66000000), 0.35f to Color(0x22000000), 0.7f to Color(0x99030508), 1f to Pal.Void)
        )
    )
}

@Composable
private fun IconCarousel(games: List<Game>, selected: Int, onSelect: (Int) -> Unit, onPlay: (Game) -> Unit) {
    val density = LocalDensity.current
    val view = LocalView.current
    val accent = LocalAccent.current
    val scope = rememberCoroutineScope()
    val pos = remember { Animatable(selected.toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    val itemW = 132.dp
    val itemH = itemW * (80f / 144f)
    val spacing = 150.dp
    val spacingPx = with(density) { spacing.toPx() }
    val focusX = 28.dp
    val maxIndex = (games.size - 1).coerceAtLeast(0)

    LaunchedEffect(selected) {
        if (!dragging && pos.targetValue.roundToInt() != selected) {
            pos.animateTo(selected.toFloat(), spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow))
        }
    }

    fun settle(velocity: Float) {
        val projected = pos.value - velocity / spacingPx * 0.22f
        val target = projected.roundToInt().coerceIn(0, maxIndex)
        onSelect(target)
        scope.launch { pos.animateTo(target.toFloat(), spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow), initialVelocity = -velocity / spacingPx) }
    }

    var lastTick by remember { mutableIntStateOf(selected) }
    val dragState = rememberDraggableState { dx ->
        scope.launch {
            val next = (pos.value - dx / spacingPx).coerceIn(-0.45f, maxIndex + 0.45f)
            pos.snapTo(next)
            val r = next.roundToInt().coerceIn(0, maxIndex)
            if (r != lastTick) {
                lastTick = r
                onSelect(r)
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
        }
    }

    val breathe = rememberInfiniteTransition(label = "breathe").animateFloat(
        0f, 1f, infiniteRepeatable(tween(2200), RepeatMode.Reverse), label = "b"
    )

    Box(
        Modifier
            .fillMaxWidth()
            .height(itemH * 1.62f)
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (e.key) {
                    Key.DirectionRight -> { onSelect((selected + 1).coerceAtMost(maxIndex)); true }
                    Key.DirectionLeft -> { onSelect((selected - 1).coerceAtLeast(0)); true }
                    Key.DirectionCenter, Key.Enter, Key.ButtonA -> { games.getOrNull(selected)?.let(onPlay); true }
                    else -> false
                }
            }
            .focusable()
            .draggable(
                dragState, Orientation.Horizontal,
                onDragStarted = { dragging = true; lastTick = pos.value.roundToInt() },
                onDragStopped = { v -> dragging = false; settle(v) }
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        val p = pos.value
        val from = (p - 2).toInt().coerceAtLeast(0)
        val to = (p + 9).toInt().coerceAtMost(maxIndex)
        for (i in from..to) {
            val g = games[i]
            val d = i - p
            val focus = (1f - abs(d)).coerceIn(0f, 1f)
            val scale = 1f + 0.42f * focus + 0.012f * focus * breathe.value
            val x = if (d < 0) d * spacingPx * 1.25f else d * spacingPx + focus * 0f + (if (d > 0) with(density) { 52.dp.toPx() } * (1f - focus).coerceAtMost(1f) else 0f)
            val alpha = when {
                d < -0.5f -> ((1.5f + d)).coerceIn(0f, 1f) * 0.6f
                d > 0.5f -> (1f - (d - 1f) * 0.11f).coerceIn(0.22f, 0.72f)
                else -> 0.72f + 0.28f * focus
            }
            Box(
                Modifier
                    .zIndex(focus * 10f)
                    .offset { IntOffset((with(density) { focusX.toPx() } + x).roundToInt(), 0) }
                    .size(itemW, itemH)
                    .graphicsLayer {
                        scaleX = scale; scaleY = scale
                        this.alpha = alpha
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    }
                    .drawBehind {
                        if (focus > 0.01f) {
                            val r = size.width * 0.8f
                            val c = Offset(size.width / 2f, size.height / 2f)
                            drawCircle(
                                Brush.radialGradient(
                                    0f to accent.glow.copy(alpha = 0.38f * focus),
                                    0.45f to accent.main.copy(alpha = 0.16f * focus),
                                    1f to Color.Transparent,
                                    center = c, radius = r
                                ),
                                radius = r, center = c
                            )
                        }
                    }
                    .pointerInput(i, selected) {
                        detectTapGestures(
                            onTap = {
                                if (i == selected) onPlay(g) else {
                                    onSelect(i)
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                }
                            }
                        )
                    }
            ) {
                GameIcon(g, Modifier.fillMaxSize(), corner = 9)
                if (focus > 0.5f) {
                    // Thin light edge on the highlighted icon.
                    Box(
                        Modifier.fillMaxSize().graphicsLayer { this.alpha = (focus - 0.5f) * 2f }
                            .background(Color.Transparent, RoundedCornerShape(9.dp))
                            .then(Modifier.drawBehind {
                                drawRoundRect(
                                    Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.75f), accent.glow.copy(alpha = 0.25f))),
                                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(9.dp.toPx()),
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx())
                                )
                            })
                    )
                }
            }
        }
    }
}

@Composable
private fun GameDetailsPanel(game: Game, actions: LibraryActions) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 28.dp)) {
        Text(
            game.displayTitle, color = Pal.Text, fontSize = 26.sp, fontWeight = FontWeight(700),
            maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 30.sp
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (game.discId.isNotBlank()) MetaPill(game.discId)
            if (game.regionLabel.isNotBlank()) MetaPill(game.regionLabel)
            MetaPill(game.formatLabel)
            formatSize(game.sizeBytes).takeIf { it.isNotBlank() }?.let { MetaPill(it) }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            if (game.playSeconds > 0) "Played ${formatPlayTime(game.playSeconds)} · last ${formatWhen(game.lastPlayed).lowercase()}" else "Not played yet",
            color = Pal.Muted, fontSize = 13.sp
        )
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            PrimaryButton("Play", Icons.Rounded.PlayArrow, { actions.play(game) }, Modifier.width(150.dp))
            Spacer(Modifier.width(10.dp))
            GlassButton(
                null, if (game.favourite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, { actions.toggleFavourite(game) },
                tint = if (game.favourite) Pal.Danger else Pal.Text,
                contentDescription = if (game.favourite) "Remove from favourites" else "Add to favourites"
            )
            Spacer(Modifier.width(10.dp))
            GlassButton(null, Icons.Rounded.Info, { actions.showDetails(game) }, contentDescription = "Game details")
        }
    }
}
