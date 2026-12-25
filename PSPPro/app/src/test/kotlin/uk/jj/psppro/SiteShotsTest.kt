package uk.jj.psppro

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uk.jj.psppro.data.Library
import uk.jj.psppro.ui.theme.PspProTheme
import java.io.File

/** Pictures for the website: the real game screen over a made-up game. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-xxhdpi")
class SiteShotsTest {
    @get:Rule val rule = createComposeRule()
    private val out = File("build/site").apply { mkdirs() }

    @org.junit.Before fun warm() {
        uk.jj.psppro.ui.components.ArtCache.dispatcher = kotlinx.coroutines.Dispatchers.Unconfined
        android.graphics.Bitmap.createBitmap(4, 4, android.graphics.Bitmap.Config.ARGB_8888)
    }

    @org.junit.After fun settle() { rule.waitForIdle(); Thread.sleep(1500) }

    private fun icon(): File {
        val lib = Library.get(ApplicationProvider.getApplicationContext())
        val f = lib.iconFile("site")
        javaClass.getResourceAsStream("/art/icon0.png")!!.use { s -> f.outputStream().use { s.copyTo(it) } }
        return f
    }

    /** The made-up game, placed where the engine puts the picture when the phone is upright. */
    @androidx.compose.runtime.Composable
    private fun GameFrame() {
        val bmp = androidx.compose.runtime.remember {
            javaClass.getResourceAsStream("/art/game.png")!!.use { android.graphics.BitmapFactory.decodeStream(it) }.asImageBitmap()
        }
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Color(0xFF000000))
            val gw = size.width
            val gh = gw * 272f / 480f
            val top = size.height * 0.06f
            drawImage(bmp, dstOffset = IntOffset(0, top.toInt()), dstSize = IntSize(gw.toInt(), gh.toInt()))
        }
    }

    private fun overlay(name: String, menu: Boolean, link: Boolean = false, page: String? = null) {
        val f = icon()
        val host = object : uk.jj.psppro.emu.GameHost by ScreensTestHost(f) {}
        val ui = uk.jj.psppro.emu.GameUiState().apply {
            cfg = uk.jj.psppro.controls.ControlsConfig(skin = "classic")
            if (link) this.link = uk.jj.psppro.emu.LinkUi(true, uk.jj.psppro.net.Invite("ULES99001", "Neon Drift", "192.168.49.1", "AndroidShare_4821", "k7x2pq9mwd", "wpa2", "Jon"), uk.jj.psppro.emu.LinkUi.READY)
        }
        rule.setContent {
            PspProTheme {
                Box(Modifier.fillMaxSize()) {
                    GameFrame()
                    uk.jj.psppro.emu.GameOverlay(host, ui)
                }
            }
        }
        rule.mainClock.advanceTimeBy(1200)
        if (menu) { ui.menuOpen = true; rule.mainClock.advanceTimeBy(800) }
        if (page != null) { rule.onNodeWithText(page).performClick(); rule.mainClock.advanceTimeBy(1200) }
        rule.onRoot().captureRoboImage(File(out, "$name.png").path)
    }

    @Test fun game() = overlay("game", menu = false)
    @Test fun menu() = overlay("menu", menu = true)
    @Test fun states() = overlay("states", menu = true, page = "Save and load")
    @Test fun twoPhones() = overlay("two_phones", menu = true, link = true, page = "Two phones")

    private fun games(): List<uk.jj.psppro.data.Game> {
        val lib = Library.get(ApplicationProvider.getApplicationContext())
        val names = listOf("Neon Drift", "Sky Ruins", "Iron Tactics", "Moonlit Garden", "Cube Demo", "Desert Run")
        val ids = listOf("ULES99001", "ULUS99002", "UCJS99003", "NPEH99004", "ULUS99999", "ULES99006")
        return names.mapIndexed { i, n ->
            val key = "s$i"
            javaClass.getResourceAsStream("/art/icon$i.png")!!.use { s -> lib.iconFile(key).outputStream().use { s.copyTo(it) } }
            javaClass.getResourceAsStream("/art/bg$i.png")!!.use { s -> lib.backgroundFile(key).outputStream().use { s.copyTo(it) } }
            uk.jj.psppro.data.Game(key, "content://x/$i", "$n.iso", n, ids[i], if (i % 2 == 0) 2 else 1, uk.jj.psppro.data.Game.TYPE_ISO,
                900_000_000L + i * 1_000_000, 0, true, true, true, favourite = i == 1,
                lastPlayed = if (i == 0) System.currentTimeMillis() - 3_600_000 else 0, playSeconds = if (i == 0) 3 * 3600 + 1200 else 0)
        }
    }

    private fun shot(name: String, wait: Long = 1200, content: @androidx.compose.runtime.Composable () -> Unit) {
        rule.setContent { PspProTheme { content() } }
        rule.mainClock.advanceTimeBy(wait)
        rule.onRoot().captureRoboImage(File(out, "$name.png").path)
    }

    private val noLib = uk.jj.psppro.ui.library.LibraryActions(play = {}, toggleFavourite = {}, showDetails = {}, chooseFolder = {}, setView = {})
    private val inv = uk.jj.psppro.net.Invite("ULES99001", "Neon Drift", "192.168.49.1", "AndroidShare_4821", "k7x2pq9mwd", "wpa2", "Jon")

    @Test fun library() {
        val g = games()
        shot("library", 2000) {
            uk.jj.psppro.ui.home.HomeScreen(listOf(
                uk.jj.psppro.ui.home.libraryTab { uk.jj.psppro.ui.library.LibraryScreen(uk.jj.psppro.data.LibraryState(g, loaded = true), uk.jj.psppro.data.AppSettings(gamesFolder = "x", gamesFolderName = "PSP"), noLib, mapOf(g[0].key to System.currentTimeMillis() - 3_600_000)) },
                uk.jj.psppro.ui.home.togetherTab { }, uk.jj.psppro.ui.home.savesTab { }, uk.jj.psppro.ui.home.settingsTab { }))
        }
    }

    @Test fun together() = shot("together") {
        uk.jj.psppro.ui.home.HomeScreen(listOf(
            uk.jj.psppro.ui.home.libraryTab { },
            uk.jj.psppro.ui.home.togetherTab { uk.jj.psppro.ui.together.TogetherScreen(uk.jj.psppro.data.AppSettings(playerName = "Jon"), 6, uk.jj.psppro.ui.together.TogetherActions({}, {}, {}, {})) },
            uk.jj.psppro.ui.home.savesTab { }, uk.jj.psppro.ui.home.settingsTab { }), start = 1)
    }

    @Test fun hostCode() {
        val g = games()
        val on = uk.jj.psppro.net.Hotspot.State.On(uk.jj.psppro.net.HotspotInfo("AndroidShare_4821", "k7x2pq9mwd", "wpa2", "192.168.49.1"))
        rule.setContent { PspProTheme { uk.jj.psppro.ui.together.HostScreen(g, g[0], "Jon", on, uk.jj.psppro.ui.together.HostActions({}, {}, { null }, {}, { false }, { _, _ -> }, {})) } }
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithText("Make a hotspot").performClick()
        rule.mainClock.advanceTimeBy(900)
        rule.onRoot().captureRoboImage(File(out, "host_code.png").path)
    }

    @Test fun join() {
        val g = games()
        shot("join") { uk.jj.psppro.ui.together.JoinScreen(g, false, uk.jj.psppro.ui.together.JoinActions({ false }, {}, { _, _ -> }, {}), initialInvite = inv) }
    }

    @Test fun controller() = shot("controller") {
        uk.jj.psppro.ui.controls.ControllerSettingsScreen(uk.jj.psppro.controls.ControlsConfig(), {}, onEditLayout = {}, onMapping = {}, onClose = {})
    }

    @Test fun lock() = shot("lock") {
        uk.jj.psppro.ui.lock.LockScreen(uk.jj.psppro.ui.lock.LockActions({ uk.jj.psppro.lock.AppLock.Check.Ok }, { 0 }, 4, {}, {}))
    }

    @Test fun send() {
        rule.mainClock.autoAdvance = false
        rule.setContent { PspProTheme { uk.jj.psppro.ui.together.SendScreen(uk.jj.psppro.net.Hotspot.State.Off, 1, uk.jj.psppro.ui.together.SendActions({}, { 8765 }, {}, { "192.168.1.23" }, {}, { false }, {}, {})) } }
        rule.mainClock.advanceTimeBy(800)
        rule.onNodeWithText("Friend scans a code").performClick()
        rule.mainClock.advanceTimeBy(800)
        rule.onRoot().captureRoboImage(File(out, "send.png").path)
    }

    @Test fun gameSettings() {
        val g = games()
        shot("game_settings", 600) {
            uk.jj.psppro.ui.library.GameSettingsScreen(g[0], uk.jj.psppro.data.GameOptions(), null, System.currentTimeMillis() - 3_600_000, null,
                uk.jj.psppro.ui.library.GameSettingsActions({}, {}, {}, {}, {}, {}))
        }
    }
}

/** A game screen host with made-up save slots, for the site pictures. */
class ScreensTestHost(private val icon: File) : uk.jj.psppro.emu.GameHost {
    override val title = "Neon Drift"
    override val iconFile: File? = icon
    override val backgroundFile: File? = null
    override val hub = uk.jj.psppro.emu.InputHub({ _, _ -> }, {})
    override val rewindEnabled = false
    override fun gameState() = 1
    override fun bootError() = ""
    override fun pause() {}
    override fun resume() {}
    override fun quit() {}
    override fun saveControls(cfg: uk.jj.psppro.controls.ControlsConfig) {}
    override fun applyOrientation(cfg: uk.jj.psppro.controls.ControlsConfig) {}
    override fun haptic() {}
    private var opts = uk.jj.psppro.data.GameOptions()
    override fun options() = opts
    override fun setOptions(o: uk.jj.psppro.data.GameOptions) { opts = o }
    override fun slots(): List<uk.jj.psppro.data.StateSlot> {
        val dir = File("build/site-states").apply { mkdirs() }
        return (0 until 10).map { i ->
            val f = File(dir, "S_$i.ppst"); val pic = File(dir, "S_$i.jpg")
            if (i < 3) {
                f.writeText("x")
                val src = android.graphics.BitmapFactory.decodeStream(javaClass.getResourceAsStream("/art/game.png"))
                val shifted = android.graphics.Bitmap.createBitmap(src, i * 40, 0, src.width - i * 40, src.height)
                pic.outputStream().use { shifted.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }
            }
            uk.jj.psppro.data.StateSlot(i, f, pic, if (f.exists()) System.currentTimeMillis() - (i * 3 + 1) * 3_600_000L / 2 else 0L)
        }
    }
    override suspend fun saveState(slot: Int) = true
    override suspend fun loadState(slot: Int) = true
    override suspend fun undoLoad() = true
    override fun canUndoLoad() = false
    override fun deleteState(slot: uk.jj.psppro.data.StateSlot) {}
    override fun cheats(): uk.jj.psppro.data.CheatFile? = null
    override fun cheatsChanged(on: Boolean) {}
    override fun retryLink() {}
    override fun hostPlayers() = 2
    override fun linkActive() = true
    override fun lockActions() = uk.jj.psppro.ui.lock.LockActions({ uk.jj.psppro.lock.AppLock.Check.Ok }, { 0 }, 4, null, {})
}
