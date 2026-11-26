package uk.jj.psppro.ui.together

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material.icons.rounded.WifiTetheringOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.jj.psppro.data.Game
import uk.jj.psppro.net.Hotspot
import uk.jj.psppro.net.Invite
import uk.jj.psppro.net.QrImage
import uk.jj.psppro.ui.components.GlassButton
import uk.jj.psppro.ui.components.PrimaryButton
import uk.jj.psppro.ui.components.glass
import uk.jj.psppro.ui.library.GameIcon
import uk.jj.psppro.ui.theme.LocalAccent
import uk.jj.psppro.ui.theme.Pal

enum class HostMode { HOTSPOT, WIFI }

class HostActions(
    /** Starts PSPPro's hotspot (asking for the permission first if needed). */
    val startHotspot: () -> Unit,
    val stopHotspot: () -> Unit,
    /** This phone's address on the Wi-Fi both phones share, or null. */
    val sameWifiIp: () -> String?,
    val openLocationSettings: () -> Unit,
    val locationOff: () -> Boolean,
    val play: (Game, Invite) -> Unit,
    val close: () -> Unit,
)

/** Host a game: pick it, choose how the phones connect, show the code, start. */
@Composable
fun HostScreen(games: List<Game>, preset: Game?, hostName: String, hotspot: Hotspot.State, actions: HostActions) {
    var game by remember { mutableStateOf(preset) }
    var mode by remember { mutableStateOf<HostMode?>(null) }
    var wifiIp by remember { mutableStateOf<String?>(null) }
    var wifiChecked by remember { mutableStateOf(false) }

    fun back() {
        when {
            mode != null -> { if (mode == HostMode.HOTSPOT) actions.stopHotspot(); mode = null }
            game != null && preset == null -> game = null
            else -> actions.close()
        }
    }
    BackHandler { back() }

    LinkFrame("Host a game", ::back) {
        val g = game
        val step = when { g == null -> 0; mode == null -> 1; else -> 2 }
        AnimatedContent(step, transitionSpec = { (fadeIn(tween(220)) + scaleIn(initialScale = 0.98f)) togetherWith fadeOut(tween(150)) }, label = "host") { s ->
            when (s) {
                0 -> PickGame(games) { game = it }
                1 -> Column {
                    if (g != null) GameBanner(g)
                    Spacer(Modifier.height(20.dp))
                    Text("How will the phones connect?", color = Pal.Text, fontSize = 18.sp, fontWeight = FontWeight(700))
                    Spacer(Modifier.height(12.dp))
                    BigCard(
                        Icons.Rounded.WifiTethering, "Make a hotspot",
                        "Recommended. Works anywhere, even on a plane. Your phone makes a private Wi-Fi just for the two of you, with no internet on it.",
                        primary = true,
                    ) { mode = HostMode.HOTSPOT; actions.startHotspot() }
                    Spacer(Modifier.height(12.dp))
                    BigCard(Icons.Rounded.Router, "We're on the same Wi-Fi", "Both phones are already on the same home Wi-Fi.", primary = false) {
                        wifiIp = actions.sameWifiIp(); wifiChecked = true; mode = HostMode.WIFI
                    }
                }
                else -> if (g != null) Ready(g, mode!!, hostName, hotspot, wifiIp, wifiChecked, actions,
                    useWifi = { wifiIp = actions.sameWifiIp(); wifiChecked = true; actions.stopHotspot(); mode = HostMode.WIFI },
                    retryWifi = { wifiIp = actions.sameWifiIp() })
            }
        }
    }
}

@Composable
private fun Ready(
    game: Game, mode: HostMode, hostName: String, hotspot: Hotspot.State, wifiIp: String?, wifiChecked: Boolean,
    actions: HostActions, useWifi: () -> Unit, retryWifi: () -> Unit,
) {
    val invite: Invite? = when (mode) {
        HostMode.HOTSPOT -> (hotspot as? Hotspot.State.On)?.info?.let { Invite(game.discId, game.displayTitle, it.ip, it.ssid, it.pass, it.security, hostName) }
        HostMode.WIFI -> wifiIp?.let { Invite(game.discId, game.displayTitle, it, hostName = hostName) }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        GameBanner(game)
        Spacer(Modifier.height(18.dp))
        when {
            invite != null -> CodeCard(invite, mode)
            mode == HostMode.HOTSPOT && hotspot is Hotspot.State.Failed -> Problem(
                if (actions.locationOff()) "Android needs Location switched on to make a hotspot (PSPPro never reads where you are). Switch it on, then try again." else hotspot.reason,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (actions.locationOff()) GlassButton("Location", null, actions.openLocationSettings, Modifier.weight(1f))
                    PrimaryButton("Try again", null, actions.startHotspot, Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                GlassButton("Use the same Wi-Fi instead", Icons.Rounded.Router, useWifi, Modifier.fillMaxWidth())
            }
            mode == HostMode.WIFI && wifiChecked -> Problem("This phone isn't on a Wi-Fi network. Connect both phones to the same Wi-Fi, or go back and make a hotspot.") {
                PrimaryButton("Check again", null, retryWifi, Modifier.fillMaxWidth())
            }
            else -> Starting()
        }
        if (invite != null) {
            Spacer(Modifier.height(20.dp))
            PrimaryButton("Start the game", Icons.Rounded.PlayArrow, { actions.play(game, invite) }, Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            if (mode == HostMode.HOTSPOT) GlassButton("Stop the hotspot", Icons.Rounded.WifiTetheringOff, actions.close, Modifier.fillMaxWidth(), tint = Pal.Muted)
            Spacer(Modifier.height(16.dp))
            Text(
                "When you're both in the game, choose its multiplayer or Ad Hoc mode on each phone. Save states are paused while the phones are linked, so both stay in step — save inside the game as usual.",
                color = Pal.Muted, fontSize = 13.sp, lineHeight = 19.sp, textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun CodeCard(invite: Invite, mode: HostMode) {
    var details by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().glass(RoundedCornerShape(26.dp), strong = true).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Scan with PSPPro on your friend's phone", color = Pal.Text, fontSize = 16.sp, fontWeight = FontWeight(700), textAlign = TextAlign.Center)
        Text("Together → Join a friend", color = LocalAccent.current.glow, fontSize = 13.sp, fontWeight = FontWeight(600))
        Spacer(Modifier.height(16.dp))
        Box(
            Modifier.widthIn(max = 260.dp).fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(20.dp)).background(Color.White).padding(12.dp),
            contentAlignment = Alignment.Center
        ) { QrImage(invite.toUri(), Modifier.fillMaxSize()) }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.clip(RoundedCornerShape(50)).clickable { details = !details }.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Can't scan?", color = Pal.Muted, fontSize = 13.sp, fontWeight = FontWeight(600))
            Icon(if (details) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = Pal.Muted, modifier = Modifier.size(18.dp))
        }
        if (details) {
            Spacer(Modifier.height(6.dp))
            if (mode == HostMode.HOTSPOT) {
                Detail("Wi-Fi name", invite.ssid)
                Detail("Password", invite.pass.ifBlank { "none" })
            }
            Detail("Address", invite.ip)
            Spacer(Modifier.height(6.dp))
            Text(
                if (mode == HostMode.HOTSPOT) "On your friend's phone, join this Wi-Fi in Settings, then in PSPPro: Join a friend → Type the address."
                else "In PSPPro on your friend's phone: Join a friend → Type the address.",
                color = Pal.Muted, fontSize = 12.sp, lineHeight = 17.sp, textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun Detail(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, color = Pal.Muted, fontSize = 13.sp, modifier = Modifier.width(96.dp))
        Text(value, color = Pal.Text, fontSize = 14.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight(600))
    }
}

@Composable
private fun Starting() {
    val accent = LocalAccent.current
    val t = rememberInfiniteTransition(label = "start")
    val a by t.animateFloat(0f, 360f, infiniteRepeatable(tween(1000, easing = LinearEasing)), label = "a")
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(26.dp), strong = true).padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(46.dp)) {
            drawArc(Brush.sweepGradient(listOf(Color.Transparent, accent.glow)), a, 290f, false, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
        }
        Spacer(Modifier.height(14.dp))
        Text("Making a private hotspot…", color = Pal.Text, fontSize = 16.sp, fontWeight = FontWeight(600))
        Text("This takes a few seconds", color = Pal.Muted, fontSize = 13.sp)
    }
}

@Composable
internal fun Problem(text: String, buttons: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(26.dp), strong = true).padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Rounded.ErrorOutline, null, tint = Pal.Danger, modifier = Modifier.size(36.dp))
        Spacer(Modifier.height(10.dp))
        Text(text, color = Pal.Text, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(18.dp))
        buttons()
    }
}

@Composable
internal fun GameBanner(game: Game) {
    Row(
        Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GameIcon(game, Modifier.width(84.dp).aspectRatio(144f / 80f), corner = 8)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(game.displayTitle, color = Pal.Text, fontSize = 16.sp, fontWeight = FontWeight(700), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOf(game.discId, game.regionLabel).filter { it.isNotBlank() }.joinToString(" · "), color = Pal.Muted, fontSize = 12.sp)
        }
    }
}

@Composable
internal fun PickGame(games: List<Game>, title: String = "Which game?", subtitle: String = "Your friend needs the same game in PSPPro too.", onPick: (Game) -> Unit) {
    Column {
        Text(title, color = Pal.Text, fontSize = 18.sp, fontWeight = FontWeight(700))
        Text(subtitle, color = Pal.Muted, fontSize = 13.sp)
        Spacer(Modifier.height(12.dp))
        val sorted = remember(games) { games.sortedWith(compareByDescending<Game> { it.lastPlayed }.thenBy { it.displayTitle.lowercase() }) }
        LazyColumn(Modifier.fillMaxWidth().height(520.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(sorted, key = { it.key }) { g ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0x0FFFFFFF)).border(1.dp, Pal.Hairline, RoundedCornerShape(16.dp))
                        .clickable { onPick(g) }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GameIcon(g, Modifier.width(72.dp).aspectRatio(144f / 80f), corner = 8)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(g.displayTitle, color = Pal.Text, fontSize = 15.sp, fontWeight = FontWeight(600), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(g.discId.ifBlank { g.formatLabel }, color = Pal.Muted, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

/** Full-screen page with a back button and a title, used by the two-phone screens. */
@Composable
internal fun LinkFrame(title: String, onBack: () -> Unit, scroll: Boolean = true, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(Pal.Void).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) { }) {
        val accent = LocalAccent.current
        Box(Modifier.fillMaxWidth().height(260.dp).background(Brush.verticalGradient(listOf(accent.deep.copy(alpha = 0.9f), Color.Transparent))))
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassButton(null, Icons.AutoMirrored.Rounded.ArrowBack, onBack, height = 44.dp, contentDescription = "Back")
                Spacer(Modifier.width(14.dp))
                Text(title, color = Pal.Text, fontSize = 22.sp, fontWeight = FontWeight(700))
            }
            Column(
                Modifier.fillMaxWidth().weight(1f).then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier).padding(horizontal = 18.dp, vertical = 8.dp),
            ) {
                Box(Modifier.widthIn(max = 560.dp).align(Alignment.CenterHorizontally)) { content() }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
