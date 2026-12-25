package uk.jj.psppro.ui.together

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.jj.psppro.data.Game
import uk.jj.psppro.net.Invite
import uk.jj.psppro.net.LocalIp
import uk.jj.psppro.net.QrScanner
import uk.jj.psppro.ui.components.GlassButton
import uk.jj.psppro.ui.components.PrimaryButton
import uk.jj.psppro.ui.components.glass
import uk.jj.psppro.ui.theme.LocalAccent
import uk.jj.psppro.ui.theme.Pal

class JoinActions(
    val cameraAllowed: () -> Boolean,
    val askCamera: () -> Unit,
    val play: (Game, Invite) -> Unit,
    val close: () -> Unit,
)

/** Finds the game on this phone that matches the host's (same disc ID). */
fun matchGame(games: List<Game>, invite: Invite): Game? =
    games.filter { it.discId.equals(invite.discId, ignoreCase = true) }.maxByOrNull { it.lastPlayed }

/** Join a friend: scan their code (or type their address), check the game is here, start. */
@Composable
fun JoinScreen(games: List<Game>, cameraGranted: Boolean, actions: JoinActions, initialInvite: Invite? = null) {
    var invite by remember { mutableStateOf(initialInvite) }
    var typing by remember { mutableStateOf(false) }
    var wrongCode by remember { mutableStateOf(false) }

    fun back() { when { invite != null -> invite = null; typing -> typing = false; else -> actions.close() } }
    BackHandler { back() }

    LinkFrame("Join a friend", ::back) {
        val inv = invite
        when {
            inv != null -> Found(games, inv, actions) { invite = null }
            typing -> TypeAddress(games) { g, ip -> invite = Invite(g.discId, g.displayTitle, ip) }
            else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Point your camera at the code on your friend's phone", color = Pal.Text, fontSize = 16.sp, fontWeight = FontWeight(600), textAlign = TextAlign.Center)
                Spacer(Modifier.height(14.dp))
                Box(
                    Modifier.widthIn(max = 380.dp).fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(28.dp)).background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    if (cameraGranted) {
                        QrScanner(Modifier.fillMaxSize()) { text ->
                            val parsed = Invite.parse(text)
                            if (parsed != null) { invite = parsed; wrongCode = false; true } else { wrongCode = true; false }
                        }
                        ScanFrame(Modifier.fillMaxSize())
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                            Icon(Icons.Rounded.CameraAlt, null, tint = Pal.Muted, modifier = Modifier.size(40.dp))
                            Spacer(Modifier.height(10.dp))
                            Text("PSPPro uses the camera only to read the code. Nothing is recorded or kept.", color = Pal.Muted, fontSize = 13.sp, textAlign = TextAlign.Center, lineHeight = 18.sp)
                            Spacer(Modifier.height(14.dp))
                            PrimaryButton("Allow the camera", Icons.Rounded.QrCodeScanner, actions.askCamera)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    if (wrongCode) "That isn't a PSPPro game code. Ask your friend to tap Together → Host a game." else "On their phone: Together → Host a game",
                    color = if (wrongCode) Pal.Danger else Pal.Muted, fontSize = 13.sp, textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(18.dp))
                GlassButton("Type the address instead", Icons.Rounded.Keyboard, { typing = true }, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun Found(games: List<Game>, invite: Invite, actions: JoinActions, rescan: () -> Unit) {
    val game = remember(games, invite) { matchGame(games, invite) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        val who = invite.hostName.ifBlank { "your friend" }
        if (game == null) {
            Problem(
                "${invite.title.ifBlank { "This game" }} (${invite.discId}) isn't in your library. Both phones need the same game — add it to your games folder, then scan again."
            ) {
                PrimaryButton("Scan again", Icons.Rounded.QrCodeScanner, rescan, Modifier.fillMaxWidth())
            }
            return@Column
        }
        GameBanner(game)
        Spacer(Modifier.height(18.dp))
        Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(26.dp), strong = true).padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Join $who", color = Pal.Text, fontSize = 20.sp, fontWeight = FontWeight(700))
            Spacer(Modifier.height(6.dp))
            Text(
                if (invite.usesHotspot) "Your phone will join their private hotspot for this game only. Android will ask you to allow it — tap Connect."
                else "Both phones are on the same Wi-Fi.",
                color = Pal.Muted, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(18.dp))
            PrimaryButton("Join and start", Icons.Rounded.PlayArrow, { actions.play(game, invite) }, Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "In the game, choose its multiplayer or Ad Hoc mode — the same as $who.",
            color = Pal.Muted, fontSize = 13.sp, lineHeight = 19.sp, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(10.dp))
        GlassButton("Scan a different code", Icons.Rounded.QrCodeScanner, rescan, Modifier.fillMaxWidth(), tint = Pal.Muted)
    }
}

@Composable
private fun TypeAddress(games: List<Game>, onReady: (Game, String) -> Unit) {
    var ip by remember { mutableStateOf("192.168.") }
    var picked by remember { mutableStateOf<Game?>(null) }
    val accent = LocalAccent.current
    val ok = LocalIp.isPrivateV4(ip.trim())
    Column {
        Text("Your friend's address", color = Pal.Text, fontSize = 18.sp, fontWeight = FontWeight(700))
        Text("Under \"Can't scan?\" on their phone. Both phones must be on the same Wi-Fi or hotspot.", color = Pal.Muted, fontSize = 13.sp, lineHeight = 18.sp)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            ip, { ip = it.filter { c -> c.isDigit() || c == '.' }.take(15) }, singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            isError = ip.count { it == '.' } == 3 && !ok,
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = accent.glow, unfocusedBorderColor = Pal.Hairline, focusedTextColor = Pal.Text, unfocusedTextColor = Pal.Text, cursorColor = accent.glow),
        )
        Spacer(Modifier.height(18.dp))
        val g = picked
        if (g == null) PickGame(games, "Which game are they playing?", "Pick the same game as your friend.") { picked = it }
        else {
            GameBanner(g)
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassButton("Change game", null, { picked = null }, Modifier.weight(1f))
                PrimaryButton("Next", null, { if (ok) onReady(g, ip.trim()) }, Modifier.weight(1f))
            }
        }
    }
}

/** Animated corners and a sweeping line over the camera view. */
@Composable
private fun ScanFrame(modifier: Modifier) {
    val accent = LocalAccent.current
    val t = rememberInfiniteTransition(label = "scan")
    val y by t.animateFloat(0.2f, 0.8f, infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Reverse), label = "y")
    Canvas(modifier.graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }) {
        val inset = size.minDimension * 0.16f
        val side = size.minDimension - inset * 2
        val tl = Offset((size.width - side) / 2, (size.height - side) / 2)
        val len = side * 0.18f
        val w = 4.dp.toPx()
        val c = accent.glow
        // Dim outside the square.
        drawRect(Color(0x66000000))
        drawRoundRect(Color.Transparent, tl, Size(side, side), CornerRadius(18.dp.toPx()), blendMode = androidx.compose.ui.graphics.BlendMode.Clear)
        listOf(
            tl to (1f to 1f), Offset(tl.x + side, tl.y) to (-1f to 1f),
            Offset(tl.x, tl.y + side) to (1f to -1f), Offset(tl.x + side, tl.y + side) to (-1f to -1f),
        ).forEach { (p, d) ->
            drawLine(c, p, Offset(p.x + len * d.first, p.y), w, StrokeCap.Round)
            drawLine(c, p, Offset(p.x, p.y + len * d.second), w, StrokeCap.Round)
        }
        val ly = tl.y + side * y
        drawLine(Brush.horizontalGradient(listOf(Color.Transparent, c, Color.Transparent), tl.x, tl.x + side), Offset(tl.x + 10f, ly), Offset(tl.x + side - 10f, ly), 2.dp.toPx())
    }
}
