package uk.jj.psppro.emu

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.automirrored.rounded.Undo
import kotlinx.coroutines.launch
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import uk.jj.psppro.controls.ControlsConfig
import uk.jj.psppro.controls.ControllerOverlay
import uk.jj.psppro.controls.Part
import uk.jj.psppro.data.CheatFile
import uk.jj.psppro.data.GameOptions
import uk.jj.psppro.data.StateSlot
import uk.jj.psppro.ui.controls.CheatsPanel
import uk.jj.psppro.ui.controls.GraphicsPanel
import uk.jj.psppro.ui.components.GlassButton
import uk.jj.psppro.ui.components.PrimaryButton
import uk.jj.psppro.ui.components.glass
import uk.jj.psppro.ui.components.pressScale
import uk.jj.psppro.ui.components.rememberArt
import uk.jj.psppro.ui.controls.ControlsPanel
import uk.jj.psppro.ui.controls.EditToolbar
import uk.jj.psppro.ui.theme.LocalAccent
import uk.jj.psppro.ui.theme.Pal
import java.io.File

/** What the game screen needs from its activity. */
interface GameHost {
    val title: String
    val iconFile: File?
    val backgroundFile: File?
    val hub: InputHub
    val rewindEnabled: Boolean
    fun gameState(): Int
    fun bootError(): String
    fun pause()
    fun resume()
    fun quit()
    fun saveControls(cfg: ControlsConfig)
    fun applyOrientation(cfg: ControlsConfig)
    fun haptic()
    // Stage 3
    fun options(): GameOptions
    fun setOptions(o: GameOptions)
    fun slots(): List<StateSlot>
    suspend fun saveState(slot: Int): Boolean
    suspend fun loadState(slot: Int): Boolean
    suspend fun undoLoad(): Boolean
    fun canUndoLoad(): Boolean
    fun deleteState(slot: StateSlot)
    fun cheats(): CheatFile?
    fun cheatsChanged(on: Boolean)
    // Stage 4
    fun retryLink()
    fun hostPlayers(): Int
    fun linkActive(): Boolean
    fun lockActions(): uk.jj.psppro.ui.lock.LockActions
}

/** A two-phone game: which side this phone is, the host's code, and how joining is going. */
data class LinkUi(val host: Boolean, val invite: uk.jj.psppro.net.Invite, val status: Int) {
    companion object {
        const val CONNECTING = 0
        const val READY = 1
        const val FAILED = 2
        const val LOST = 3
    }
}

class GameUiState {
    var cfg by mutableStateOf(ControlsConfig())
    var menuOpen by mutableStateOf(false)
    var editing by mutableStateOf(false)
    var selected by mutableStateOf<Part?>(null)
    var padInUse by mutableStateOf(false)
    var fastOn by mutableStateOf(false)
    var toast by mutableStateOf<String?>(null)
    var busy by mutableStateOf<String?>(null)
    var link by mutableStateOf<LinkUi?>(null)
    var locked by mutableStateOf(false)
}

private enum class MenuPage { MAIN, CONTROLS, STATES, GRAPHICS, CHEATS, LINK }

@Composable
fun GameOverlay(host: GameHost, ui: GameUiState) {
    val portrait = LocalConfiguration.current.orientation == Configuration.ORIENTATION_PORTRAIT
    var state by remember { mutableIntStateOf(0) }
    var everRan by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            state = host.gameState()
            if (state == 1 || state == 2) everRan = true
            delay(if (everRan) 500 else 150)
        }
    }
    // Pause while the menu or the editor is up.
    LaunchedEffect(ui.menuOpen, ui.editing, ui.locked) {
        // A linked game keeps running behind the lock so the other phone isn't left waiting.
        val stop = ui.menuOpen || ui.editing || (ui.locked && ui.link == null)
        if (stop) { host.hub.releaseAll(); host.pause() } else host.resume()
        host.hub.enabled = !(ui.menuOpen || ui.editing || ui.locked)
    }
    BackHandler(enabled = !ui.locked) {
        when {
            ui.editing -> { ui.editing = false; ui.selected = null; host.saveControls(ui.cfg) }
            ui.menuOpen -> ui.menuOpen = false
            state == 3 -> host.quit()
            else -> ui.menuOpen = true
        }
    }

    Box(Modifier.fillMaxSize()) {
        // The controller. Drawn as soon as the game is up.
        if (everRan && !ui.menuOpen) {
            ControllerOverlay(
                ui.cfg, portrait, host.hub.touch,
                editing = ui.editing,
                selected = ui.selected,
                onSelect = { ui.selected = it },
                onLayoutChange = { ui.cfg = ui.cfg.withLayout(portrait, it) },
                hidden = ui.padInUse && ui.cfg.hideWithController,
                onTouched = { ui.padInUse = false },
                showFast = ui.link == null,
                showRewind = host.rewindEnabled,
                fastOn = ui.fastOn,
            )
        }
        if (ui.editing) {
            EditToolbar(
                ui.cfg, portrait, ui.selected, { ui.cfg = it },
                onDone = { ui.editing = false; ui.selected = null; host.saveControls(ui.cfg) },
                modifier = if (portrait) Modifier.align(Alignment.TopCenter).padding(top = 70.dp, start = 12.dp, end = 12.dp) else Modifier.align(Alignment.Center)
            )
        }

        AnimatedVisibility(!everRan && state != 3, enter = fadeIn(), exit = fadeOut(tween(500))) {
            LoadingScreen(host)
        }
        AnimatedVisibility(state == 3, enter = fadeIn() + scaleIn(initialScale = 0.96f), exit = fadeOut()) {
            ErrorScreen(host)
        }
        AnimatedVisibility(ui.menuOpen, enter = fadeIn(tween(180)), exit = fadeOut(tween(160))) {
            PauseMenu(host, ui, portrait)
        }
        Toast(ui, Modifier.align(Alignment.TopCenter))
        ui.link?.let { l ->
            if (everRan && !ui.menuOpen) LinkChip(l, host::retryLink, Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(top = 64.dp))
        }
        AnimatedVisibility(ui.busy != null, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(Color(0xCC03050B)).clickable(remember { MutableInteractionSource() }, null) { }, contentAlignment = Alignment.Center) {
                Column(Modifier.glass(RoundedCornerShape(22.dp), strong = true).padding(horizontal = 28.dp, vertical = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    val spin = rememberInfiniteTransition(label = "busy")
                    val a by spin.animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "a")
                    val accent = LocalAccent.current
                    Canvas(Modifier.size(40.dp)) {
                        drawArc(Brush.sweepGradient(listOf(Color.Transparent, accent.glow)), a, 280f, false, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(ui.busy.orEmpty(), color = Pal.Text, fontSize = 15.sp, fontWeight = FontWeight(600))
                }
            }
        }
        if (ui.locked) uk.jj.psppro.ui.lock.LockScreen(remember { host.lockActions() })
    }
}

@Composable
private fun LinkChip(l: LinkUi, retry: () -> Unit, modifier: Modifier) {
    if (l.host || l.status == LinkUi.READY) return
    val who = l.invite.hostName.ifBlank { "your friend" }
    val (text, bad) = when (l.status) {
        LinkUi.CONNECTING -> "Joining $who's hotspot…" to false
        LinkUi.LOST -> "Lost $who's hotspot" to true
        else -> "Couldn't join $who's hotspot" to true
    }
    Row(
        modifier.glass(RoundedCornerShape(50), strong = true).padding(start = 16.dp, end = if (bad) 6.dp else 16.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, color = if (bad) Pal.Danger else Pal.Text, fontSize = 13.sp, fontWeight = FontWeight(600))
        if (bad) {
            Spacer(Modifier.width(10.dp))
            GlassButton("Try again", null, retry, height = 34.dp)
        }
    }
}

@Composable
private fun Toast(ui: GameUiState, modifier: Modifier) {
    val msg = ui.toast
    LaunchedEffect(msg) { if (msg != null) { delay(2200); if (ui.toast == msg) ui.toast = null } }
    AnimatedVisibility(msg != null, modifier = modifier, enter = fadeIn() + slideInVertically { -it }, exit = fadeOut() + slideOutVertically { -it }) {
        Text(
            msg.orEmpty(), color = Pal.Text, fontSize = 14.sp, fontWeight = FontWeight(600),
            modifier = Modifier.padding(top = 18.dp).glass(RoundedCornerShape(50), strong = true).padding(horizontal = 18.dp, vertical = 10.dp)
        )
    }
}

@Composable
private fun LoadingScreen(host: GameHost) {
    val bg = rememberArt(host.backgroundFile)
    val icon = rememberArt(host.iconFile)
    val accent = LocalAccent.current
    Box(Modifier.fillMaxSize().background(Pal.Void), contentAlignment = Alignment.Center) {
        if (bg != null) {
            Image(bg, null, Modifier.fillMaxSize().blur(18.dp).graphicsLayer { alpha = 0.55f }, contentScale = ContentScale.Crop)
        }
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0x55000000), Color(0xEE03050B)))))
        val spin = rememberInfiniteTransition(label = "load")
        val a by spin.animateFloat(0f, 360f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "a")
        val pulse by spin.animateFloat(0.6f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "p")
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(170.dp)) {
                    drawArc(
                        Brush.sweepGradient(listOf(Color.Transparent, accent.glow, Color.White)),
                        startAngle = a, sweepAngle = 300f, useCenter = false,
                        style = Stroke(3.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
                if (icon != null) {
                    Image(icon, null, Modifier.width(120.dp).aspectRatio(144f / 80f).clip(RoundedCornerShape(10.dp)).graphicsLayer { alpha = pulse })
                } else {
                    Icon(Icons.Rounded.SportsEsports, null, tint = accent.glow, modifier = Modifier.size(48.dp).graphicsLayer { alpha = pulse })
                }
            }
            Spacer(Modifier.height(22.dp))
            Text(host.title, color = Pal.Text, fontSize = 22.sp, fontWeight = FontWeight(700), textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 32.dp))
            Spacer(Modifier.height(6.dp))
            Text("Starting…", color = Pal.Muted, fontSize = 14.sp)
        }
    }
}

@Composable
private fun ErrorScreen(host: GameHost) {
    Box(Modifier.fillMaxSize().background(Color(0xF203050B)).safeDrawingPadding(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 460.dp).padding(24.dp).glass(RoundedCornerShape(26.dp), strong = true).padding(26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Rounded.ErrorOutline, null, tint = Pal.Danger, modifier = Modifier.size(44.dp))
            Spacer(Modifier.height(12.dp))
            Text("This game couldn't start", color = Pal.Text, fontSize = 20.sp, fontWeight = FontWeight(700))
            Spacer(Modifier.height(8.dp))
            Text(
                friendlyError(host.bootError()),
                color = Pal.Muted, fontSize = 14.sp, textAlign = TextAlign.Center, lineHeight = 20.sp
            )
            Spacer(Modifier.height(20.dp))
            PrimaryButton("Back to library", Icons.AutoMirrored.Rounded.ArrowBack, host::quit)
        }
    }
}

private fun friendlyError(raw: String): String {
    val r = raw.lowercase()
    return when {
        r.contains("encrypted") || r.contains("kirk") -> "The game file is encrypted in a way that can't be read. Make a fresh copy from your own disc."
        r.contains("not found") || r.contains("could not open") || r.contains("can't open") -> "The game file couldn't be opened. It may have been moved, or the memory card isn't in the phone."
        r.contains("ps1") || r.contains("psx") -> "This is a PS1 game. PSPPro plays PSP games only."
        r.isBlank() -> "The game file may be damaged or incomplete."
        else -> "The game file may be damaged or incomplete.\n\n($raw)"
    }
}

@Composable
private fun PauseMenu(host: GameHost, ui: GameUiState, portrait: Boolean) {
    var page by remember { mutableStateOf(MenuPage.MAIN) }
    var confirmQuit by remember { mutableStateOf(false) }
    LaunchedEffect(ui.menuOpen) { if (ui.menuOpen) { page = MenuPage.MAIN; confirmQuit = false } }
    BackHandler(enabled = page != MenuPage.MAIN || confirmQuit) { if (confirmQuit) confirmQuit = false else page = MenuPage.MAIN }

    Box(
        Modifier.fillMaxSize()
            .background(Brush.horizontalGradient(listOf(Color(0xF203050B), Color(0xCC03050B), Color(0x8803050B))))
            .clickable(remember { MutableInteractionSource() }, null) { if (page == MenuPage.MAIN && !confirmQuit) ui.menuOpen = false }
    ) {
        val panel = Modifier
            .then(if (portrait) Modifier.fillMaxWidth().align(Alignment.BottomCenter) else Modifier.width(420.dp).fillMaxHeight().align(Alignment.CenterStart))
            .safeDrawingPadding()
            .padding(14.dp)
            .glass(RoundedCornerShape(26.dp), strong = true)
            .clickable(remember { MutableInteractionSource() }, null) { }
            .padding(20.dp)
        Column(panel) {
            Header(host)
            Spacer(Modifier.height(16.dp))
            AnimatedContent(
                if (confirmQuit) 99 else page.ordinal,
                transitionSpec = {
                    if (targetState > initialState) (slideInHorizontally { it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 3 } + fadeOut())
                    else (slideInHorizontally { -it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { it / 3 } + fadeOut())
                },
                label = "menu"
            ) { p ->
                when (p) {
                    99 -> Column {
                        Text("Quit to the library?", color = Pal.Text, fontSize = 18.sp, fontWeight = FontWeight(700))
                        Spacer(Modifier.height(6.dp))
                        Text("Anything you haven't saved in the game will be lost.", color = Pal.Muted, fontSize = 14.sp)
                        Spacer(Modifier.height(18.dp))
                        Row {
                            GlassButton("Keep playing", null, { confirmQuit = false }, Modifier.weight(1f))
                            Spacer(Modifier.width(10.dp))
                            PrimaryButton("Quit", Icons.AutoMirrored.Rounded.ExitToApp, host::quit, Modifier.weight(1f))
                        }
                    }
                    MenuPage.CONTROLS.ordinal -> SubPage("Controls", portrait, { page = MenuPage.MAIN }) {
                        ControlsPanel(
                            ui.cfg,
                            onChange = { c ->
                                val turned = c.orientation != ui.cfg.orientation
                                ui.cfg = c; host.saveControls(c)
                                if (turned) host.applyOrientation(c)
                            },
                            onEditLayout = { ui.menuOpen = false; ui.editing = true },
                        )
                    }
                    MenuPage.STATES.ordinal -> SubPage("Save and load", portrait, { page = MenuPage.MAIN }) {
                        if (ui.link != null) Text(
                            "Save states are paused in two-phone games, so both phones always stay in step. Save inside the game as usual — those saves work normally.",
                            color = Pal.Muted, fontSize = 14.sp, lineHeight = 20.sp
                        ) else StatesPage(host, ui)
                    }
                    MenuPage.LINK.ordinal -> SubPage("Two phones", portrait, { page = MenuPage.MAIN }) {
                        ui.link?.let { LinkPage(host, it) }
                    }
                    MenuPage.GRAPHICS.ordinal -> SubPage("Graphics", portrait, { page = MenuPage.MAIN }) {
                        var o by remember { mutableStateOf(host.options()) }
                        GraphicsPanel(o, live = true) { o = it; host.setOptions(it) }
                    }
                    MenuPage.CHEATS.ordinal -> SubPage("Cheats", portrait, { page = MenuPage.MAIN }) {
                        CheatsPanel(host.cheats(), host.options().cheats, onMaster = { on ->
                            host.setOptions(host.options().copy(cheats = on)); host.cheatsChanged(on)
                        }, onToggled = { host.cheatsChanged(host.options().cheats) }, onImport = null)
                    }
                    else -> Column(Modifier.heightIn(max = if (portrait) 480.dp else 2000.dp).verticalScroll(rememberScrollState())) {
                        MenuRow(Icons.Rounded.PlayArrow, "Resume", "Back to the game", primary = true) { ui.menuOpen = false }
                        ui.link?.let { l ->
                            MenuRow(Icons.Rounded.WifiTethering, "Two phones", if (l.host) "Your code, and who has joined" else "Linked to ${l.invite.hostName.ifBlank { "your friend" }}") { page = MenuPage.LINK }
                        }
                        MenuRow(Icons.Rounded.Save, "Save and load", if (ui.link != null) "Paused while the phones are linked" else "10 save slots with pictures") { page = MenuPage.STATES }
                        MenuRow(Icons.Rounded.Tune, "Graphics", "Sharpness, filters, speed of the picture") { page = MenuPage.GRAPHICS }
                        MenuRow(Icons.Rounded.AutoFixHigh, "Cheats", "From a cheat file you add") { page = MenuPage.CHEATS }
                        MenuRow(Icons.Rounded.SportsEsports, "Controls", "Skin, size, stick, vibration, screen") { page = MenuPage.CONTROLS }
                        MenuRow(Icons.AutoMirrored.Rounded.ExitToApp, "Quit game", "Back to your library") { confirmQuit = true }
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(host: GameHost) {
    val icon = rememberArt(host.iconFile)
    val accent = LocalAccent.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Image(icon, null, Modifier.width(72.dp).aspectRatio(144f / 80f).clip(RoundedCornerShape(8.dp)))
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text("PAUSED", color = accent.glow, fontSize = 11.sp, fontWeight = FontWeight(700), letterSpacing = 1.6.sp)
            Text(host.title, color = Pal.Text, fontSize = 17.sp, fontWeight = FontWeight(700), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun MenuRow(icon: ImageVector, title: String, subtitle: String, primary: Boolean = false, onClick: () -> Unit) {
    val accent = LocalAccent.current
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .pressScale(interaction, 0.97f)
            .clip(RoundedCornerShape(18.dp))
            .background(if (primary) Brush.horizontalGradient(listOf(accent.main, accent.glow.copy(alpha = 0.85f))) else Brush.horizontalGradient(listOf(Color(0x14FFFFFF), Color(0x0AFFFFFF))))
            .clickable(interaction, null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = if (primary) Color.White else accent.glow, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight(700))
            Text(subtitle, color = if (primary) Color(0xDDFFFFFF) else Pal.Muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun SubPage(title: String, portrait: Boolean, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.heightIn(max = if (portrait) 480.dp else 2000.dp).verticalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlassButton(null, Icons.AutoMirrored.Rounded.ArrowBack, onBack, height = 40.dp, contentDescription = "Back")
            Spacer(Modifier.width(12.dp))
            Text(title, color = Pal.Text, fontSize = 18.sp, fontWeight = FontWeight(700))
        }
        Spacer(Modifier.height(14.dp))
        content()
    }
}

/** Ten save slots with the picture from the moment each was saved. */
@Composable
private fun StatesPage(host: GameHost, ui: GameUiState) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var version by remember { mutableIntStateOf(0) }
    val slots = remember(version) { host.slots() }
    var picked by remember { mutableStateOf<StateSlot?>(null) }
    val canUndo = remember(version) { host.canUndoLoad() }
    val accent = LocalAccent.current

    // A save finishes writing (and its picture lands) a moment after the engine says so, and a
    // slow phone can take longer than the wait — so keep the cards in step with the files.
    val shown by androidx.compose.runtime.rememberUpdatedState(slots)
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            val now = host.slots()
            if (now.map { it.modified to it.picture.exists() } != shown.map { it.modified to it.picture.exists() }) version++
        }
    }

    fun run(label: String, done: String, failed: String, block: suspend () -> Boolean, closeMenu: Boolean) {
        scope.launch {
            ui.busy = label
            val ok = block()
            ui.busy = null
            ui.toast = if (ok) done else failed
            version++
            picked = null
            if (ok && closeMenu) ui.menuOpen = false
        }
    }

    Column {
        if (canUndo) {
            GlassButton("Undo last load", Icons.AutoMirrored.Rounded.Undo, {
                run("Going back…", "Back to before you loaded", "Couldn't undo", { host.undoLoad() }, closeMenu = true)
            }, Modifier.fillMaxWidth(), height = 44.dp)
            Spacer(Modifier.height(12.dp))
        }
        slots.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth()) {
                pair.forEachIndexed { i, s ->
                    if (i > 0) Spacer(Modifier.width(10.dp))
                    SlotCard(s, picked?.slot == s.slot, Modifier.weight(1f)) {
                        if (!s.exists) run("Saving…", "Saved in slot ${s.slot + 1}", "Couldn't save", { host.saveState(s.slot) }, closeMenu = false)
                        else picked = if (picked?.slot == s.slot) null else s
                    }
                }
                if (pair.size == 1) { Spacer(Modifier.width(10.dp)); Spacer(Modifier.weight(1f)) }
            }
            val p = picked
            if (p != null && pair.any { it.slot == p.slot }) {
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    PrimaryButton("Load", Icons.Rounded.Restore, {
                        run("Loading…", "Loaded slot ${p.slot + 1}", "Couldn't load that save", { host.loadState(p.slot) }, closeMenu = true)
                    }, Modifier.weight(1f), height = 42.dp)
                    GlassButton("Save here", Icons.Rounded.Save, {
                        run("Saving…", "Saved in slot ${p.slot + 1}", "Couldn't save", { host.saveState(p.slot) }, closeMenu = false)
                    }, Modifier.weight(1f), height = 42.dp)
                    GlassButton(null, Icons.Rounded.DeleteOutline, { host.deleteState(p); ui.toast = "Slot ${p.slot + 1} emptied"; picked = null; version++ }, height = 42.dp, tint = Pal.Danger, contentDescription = "Delete")
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        Text("Tap an empty slot to save. Tap a used one to load, save over it or empty it.", color = Pal.Muted, fontSize = 12.sp)
    }
}

@Composable
private fun SlotCard(s: StateSlot, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val accent = LocalAccent.current
    val pic = rememberArt(if (s.exists && s.picture.exists()) s.picture else null)
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier
            .pressScale(interaction, 0.96f)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0x14FFFFFF))
            .then(if (selected) Modifier.background(accent.main.copy(alpha = 0.18f)) else Modifier)
            .clickable(interaction, null, onClick = onClick)
            .padding(6.dp)
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(480f / 272f).clip(RoundedCornerShape(9.dp)).background(Color(0x22000000)), contentAlignment = Alignment.Center) {
            if (pic != null) Image(pic, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Icon(Icons.Rounded.Add, null, tint = Pal.Faint, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(5.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Slot ${s.slot + 1}", color = Pal.Text, fontSize = 12.sp, fontWeight = FontWeight(700))
            Spacer(Modifier.width(6.dp))
            Text(if (s.exists) uk.jj.psppro.data.formatWhen(s.modified) else "Empty", color = Pal.Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun LinkPage(host: GameHost, l: LinkUi) {
    var players by remember { mutableIntStateOf(0) }
    var active by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) { players = host.hostPlayers(); active = host.linkActive(); delay(1000) }
    }
    val accent = LocalAccent.current
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        val friends = (players - 1).coerceAtLeast(0)
        Text(
            when {
                l.host && friends > 0 -> "$friends other phone${if (friends == 1) " has" else "s have"} joined"
                l.host && active -> "Waiting for your friend to join in the game…"
                l.host -> "Choose the game's multiplayer or Ad Hoc mode to open it to your friend"
                l.status == LinkUi.READY && active -> "Linked to ${l.invite.hostName.ifBlank { "your friend" }}"
                l.status == LinkUi.READY -> "Ready — choose the game's multiplayer or Ad Hoc mode"
                l.status == LinkUi.CONNECTING -> "Joining the hotspot…"
                else -> "Not linked to the hotspot"
            },
            color = if (l.host && friends > 0 || !l.host && active) Pal.Success else Pal.Text,
            fontSize = 15.sp, fontWeight = FontWeight(600), textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(14.dp))
        if (l.host) {
            Box(Modifier.widthIn(max = 180.dp).fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(Color.White).padding(8.dp)) {
                uk.jj.psppro.net.QrImage(l.invite.toUri(), Modifier.fillMaxSize())
            }
            Spacer(Modifier.height(10.dp))
            Text("Another phone can scan this to join", color = Pal.Muted, fontSize = 13.sp)
            if (l.invite.usesHotspot) {
                Spacer(Modifier.height(10.dp))
                Text("Wi-Fi ${l.invite.ssid} · ${l.invite.pass}", color = accent.glow, fontSize = 12.sp)
            }
        } else if (l.status == LinkUi.FAILED || l.status == LinkUi.LOST) {
            PrimaryButton("Try joining again", null, host::retryLink, Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(12.dp))
        Text("Speed controls and save states are paused while linked.", color = Pal.Faint, fontSize = 12.sp, textAlign = TextAlign.Center)
    }
}
