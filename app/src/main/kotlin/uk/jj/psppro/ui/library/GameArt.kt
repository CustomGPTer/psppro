package uk.jj.psppro.ui.library

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.jj.psppro.data.Game
import uk.jj.psppro.data.Library
import uk.jj.psppro.ui.components.rememberArt
import uk.jj.psppro.ui.theme.Accents
import uk.jj.psppro.ui.theme.Outfit
import uk.jj.psppro.ui.theme.Pal
import kotlin.math.abs

/** A game's own icon (ICON0), or a designed stand-in when the game has none. Aspect 144:80. */
@Composable
fun GameIcon(game: Game, modifier: Modifier = Modifier, corner: Int = 10) {
    val context = LocalContext.current
    val file = if (game.hasIcon) Library.get(context).iconFile(game.key) else null
    val art = rememberArt(file)
    val shape = RoundedCornerShape(corner.dp)
    Box(modifier.clip(shape), contentAlignment = Alignment.Center) {
        if (art != null) {
            val a by animateFloatAsState(1f, tween(250), label = "icon")
            Image(art, game.displayTitle, Modifier.fillMaxSize().graphicsLayer { alpha = a }, contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
        } else {
            PlaceholderArt(game)
        }
    }
}

@Composable
private fun PlaceholderArt(game: Game) {
    val accent = Accents[abs(game.key.hashCode()) % Accents.size]
    Box(
        Modifier.fillMaxSize().background(Brush.linearGradient(listOf(accent.deep, accent.main.copy(alpha = 0.55f), Pal.Void))),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            // A tiny ribbon motif so stand-in art still feels part of the family.
            val y = size.height * 0.72f
            drawLine(Brush.horizontalGradient(listOf(Color.Transparent, accent.glow.copy(alpha = 0.7f), Color.Transparent)), Offset(0f, y), Offset(size.width, y - size.height * 0.12f), strokeWidth = 2f)
            drawCircle(Color.White.copy(alpha = 0.06f), size.height * 0.9f, Offset(size.width * 0.85f, 0f), style = Stroke(1.5f))
        }
        Text(
            game.displayTitle,
            color = Pal.Text,
            fontFamily = Outfit,
            fontWeight = FontWeight(700),
            fontSize = 13.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
    }
}
