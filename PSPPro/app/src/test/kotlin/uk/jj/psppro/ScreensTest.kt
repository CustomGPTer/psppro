package uk.jj.psppro

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uk.jj.psppro.data.AppSettings
import uk.jj.psppro.data.Game
import uk.jj.psppro.data.Library
import uk.jj.psppro.data.LibraryState
import uk.jj.psppro.data.ScanProgress
import uk.jj.psppro.ui.home.HomeScreen
import uk.jj.psppro.ui.home.libraryTab
import uk.jj.psppro.ui.home.settingsTab
import uk.jj.psppro.ui.library.GameDetailsSheet
import uk.jj.psppro.ui.library.LibraryActions
import uk.jj.psppro.ui.library.LibraryScreen
import uk.jj.psppro.ui.opening.OpeningScreen
import uk.jj.psppro.ui.settings.SettingsActions
import uk.jj.psppro.ui.settings.SettingsScreen
import uk.jj.psppro.ui.theme.Accents
import uk.jj.psppro.ui.theme.PspProTheme
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-xxhdpi")
class ScreensTest {
    @get:Rule val rule = createComposeRule()

    private val out = File("build/shots").apply { mkdirs() }

    @org.junit.Before fun warmUpNativeGraphics() {
        uk.jj.psppro.ui.components.ArtCache.dispatcher = kotlinx.coroutines.Dispatchers.Unconfined
        // Load Robolectric's native graphics on the test thread before any background decode.
        android.graphics.Bitmap.createBitmap(4, 4, android.graphics.Bitmap.Config.ARGB_8888)
        javaClass.getResourceAsStream("/art/icon0.png")!!.use { android.graphics.BitmapFactory.decodeStream(it) }
    }

    @org.junit.After fun settle() {
        // Let background art decoding finish before the sandbox is torn down.
        rule.waitForIdle()
        Thread.sleep(1500)
    }

    private fun fakeGames(): List<Game> {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val lib = Library.get(ctx)
        val names = listOf("Neon Drift", "Sky Ruins", "Iron Tactics", "Moonlit Garden", "Cube Demo", "Desert Run")
        val ids = listOf("ULES01234", "ULUS10567", "UCJS10089", "NPEH00123", "ULUS99999", "ULES00777")
        return names.mapIndexed { i, n ->
            val key = "k$i"
            javaClass.getResourceAsStream("/art/icon$i.png")!!.use { s -> lib.iconFile(key).outputStream().use { s.copyTo(it) } }
            javaClass.getResourceAsStream("/art/bg$i.png")!!.use { s -> lib.backgroundFile(key).outputStream().use { s.copyTo(it) } }
            Game(
                key, "content://x/$i", "$n.iso", n, ids[i], if (i % 2 == 0) 2 else 1, Game.TYPE_ISO, 900_000_000L + i * 1_000_000,
                0, true, true, true, favourite = i == 1, lastPlayed = if (i == 2) System.currentTimeMillis() - 3_600_000 else 0,
                playSeconds = if (i == 2) 3 * 3600 + 1200 else 0
            )
        }
    }

    private val noop = LibraryActions(play = {}, toggleFavourite = {}, showDetails = {}, chooseFolder = {}, setView = {})

    private fun shot(name: String) = rule.onRoot().captureRoboImage(File(out, "$name.png").path)

    @Test fun libraryWaves() {
        val games = fakeGames()
        rule.setContent {
            PspProTheme(Accents[0]) {
                HomeScreen(listOf(libraryTab { LibraryScreen(LibraryState(games, loaded = true), AppSettings(gamesFolder = "x", gamesFolderName = "PSP Games"), noop) }, settingsTab { }))
            }
        }
        rule.mainClock.advanceTimeBy(2000)
        shot("01-library-waves")
    }

    @Test fun libraryGrid() {
        val games = fakeGames()
        rule.setContent {
            PspProTheme(Accents[1]) {
                HomeScreen(listOf(libraryTab {
                    LibraryScreen(
                        LibraryState(games, loaded = true, scanning = true, progress = ScanProgress(2, 6, "Iron Tactics.iso")),
                        AppSettings(gamesFolder = "x", libraryView = AppSettings.VIEW_GRID), noop
                    )
                }, settingsTab { }))
            }
        }
        rule.mainClock.advanceTimeBy(2000)
        shot("02-library-grid")
    }

    @Test fun firstRun() {
        rule.setContent {
            PspProTheme { Box(Modifier.fillMaxSize()) { LibraryScreen(LibraryState(loaded = true), AppSettings(), noop) } }
        }
        rule.mainClock.advanceTimeBy(1000)
        shot("03-first-run")
    }

    @Test fun settings() {
        rule.setContent {
            PspProTheme { SettingsScreen(AppSettings(gamesFolder = "x", gamesFolderName = "PSP Games"), 6, false, SettingsActions({}, {}, {}, {}, {})) }
        }
        shot("04-settings")
    }

    @Test fun details() {
        val games = fakeGames()
        rule.setContent { PspProTheme { GameDetailsSheet(games[2], {}, noop) } }
        rule.mainClock.advanceTimeBy(1500)
        shot("05-details")
    }

    @Test fun opening() {
        rule.mainClock.autoAdvance = false
        rule.setContent { PspProTheme { OpeningScreen(Accents[0], false) {} } }
        for (t in listOf(400, 900, 1250, 1700, 2150)) {
            rule.mainClock.advanceTimeBy(if (t == 400) 400 else 0)
            shot("06-opening-$t")
            rule.mainClock.advanceTimeBy(when (t) { 400 -> 500; 900 -> 350; 1250 -> 450; 1700 -> 450; else -> 0 }.toLong())
        }
    }

    private fun controllerShot(name: String, skin: String, portrait: Boolean) {
        val cfg = uk.jj.psppro.controls.ControlsConfig(skin = skin, opacity = uk.jj.psppro.controls.Skins.all.firstOrNull { it.id == skin }?.defaultOpacity ?: 0.85f)
        rule.setContent {
            PspProTheme {
                Box(Modifier.fillMaxSize()) {
                    uk.jj.psppro.ui.controls.MockGameScreen(portrait)
                    uk.jj.psppro.controls.ControllerOverlay(cfg, portrait, uk.jj.psppro.controls.NoPad)
                }
            }
        }
        shot(name)
    }

    @Test @Config(qualifiers = "w914dp-h411dp-xxhdpi") fun padClassicLandscape() = controllerShot("10-pad-classic", "classic", false)
    @Test @Config(qualifiers = "w914dp-h411dp-xxhdpi") fun padPianoLandscape() = controllerShot("11-pad-piano", "piano", false)
    @Test @Config(qualifiers = "w914dp-h411dp-xxhdpi") fun padCarbonLandscape() = controllerShot("12-pad-carbon", "carbon", false)
    @Test @Config(qualifiers = "w914dp-h411dp-xxhdpi") fun padRacingLandscape() = controllerShot("13-pad-racing", "racing", false)
    @Test @Config(qualifiers = "w914dp-h411dp-xxhdpi") fun padMinimalLandscape() = controllerShot("14-pad-minimal", "minimal", false)
    @Test fun padMidnightPortrait() = controllerShot("15-pad-midnight-portrait", "midnight", true)

    @Test fun controllerSettings() {
        rule.setContent {
            PspProTheme { uk.jj.psppro.ui.controls.ControllerSettingsScreen(uk.jj.psppro.controls.ControlsConfig(), {}, {}, {}, {}) }
        }
        shot("16-controller-settings")
    }

    @Test @Config(qualifiers = "w914dp-h411dp-xxhdpi") fun layoutEditor() {
        rule.setContent {
            PspProTheme {
                uk.jj.psppro.ui.controls.LayoutEditorScreen(uk.jj.psppro.controls.ControlsConfig(), false, uk.jj.psppro.controls.Part.FACE, {}, {}, {})
            }
        }
        shot("17-layout-editor")
    }

    @Test fun padMapping() {
        rule.setContent { PspProTheme { uk.jj.psppro.ui.controls.PadMappingScreen(uk.jj.psppro.controls.ControlsConfig(), {}, {}, {}) } }
        shot("18-pad-mapping")
    }

    private class FakeHost(override val iconFile: File?, override val backgroundFile: File?, private val st: Int) : uk.jj.psppro.emu.GameHost {
        override val title = "Iron Tactics"
        override val hub = uk.jj.psppro.emu.InputHub({ _, _ -> }, {})
        override fun gameState() = st
        override fun bootError() = "Failed to read sector"
        override fun pause() {}
        override fun resume() {}
        override fun quit() {}
        override fun saveControls(cfg: uk.jj.psppro.controls.ControlsConfig) {}
        override fun applyOrientation(cfg: uk.jj.psppro.controls.ControlsConfig) {}
        override fun haptic() {}
        override val rewindEnabled = true
        var opts = uk.jj.psppro.data.GameOptions()
        override fun options() = opts
        override fun setOptions(o: uk.jj.psppro.data.GameOptions) { opts = o }
        override fun slots(): List<uk.jj.psppro.data.StateSlot> {
            val dir = File("build/state-test").apply { mkdirs() }
            return (0 until 10).map { i ->
                val f = File(dir, "T_$i.ppst"); val pic = File(dir, "T_$i.jpg")
                if (i < 3) { f.writeText("x"); javaClass.getResourceAsStream("/art/bg$i.png")!!.use { s0 -> pic.outputStream().use { s0.copyTo(it) } } }
                uk.jj.psppro.data.StateSlot(i, f, pic, if (f.exists()) System.currentTimeMillis() - i * 3_600_000L else 0L)
            }
        }
        override suspend fun saveState(slot: Int) = true
        override suspend fun loadState(slot: Int) = true
        override suspend fun undoLoad() = true
        override fun canUndoLoad() = true
        override fun deleteState(slot: uk.jj.psppro.data.StateSlot) {}
        override fun cheats(): uk.jj.psppro.data.CheatFile? {
            val ms = File("build/cheat-shot").apply { mkdirs() }
            return uk.jj.psppro.data.CheatFile(ms, "ULUS10041").also {
                it.import("_S ULUS-10041\n_C1 Infinite health\n_L 0x1 0x2\n_C0 Max money\n_L 0x3 0x4\n_C0 All weapons\n_L 0x5 0x6\n")
            }
        }
        override fun cheatsChanged(on: Boolean) {}
        override fun retryLink() {}
        override fun hostPlayers() = 2
        override fun linkActive() = true
        override fun lockActions() = uk.jj.psppro.ui.lock.LockActions({ uk.jj.psppro.lock.AppLock.Check.Ok }, { 0 }, 4, {}, {})
    }

    private fun overlayShot(name: String, state: Int, menu: Boolean) {
        val games = fakeGames()
        val lib = Library.get(ApplicationProvider.getApplicationContext())
        val host = FakeHost(lib.iconFile(games[2].key), lib.backgroundFile(games[2].key), state)
        val ui = uk.jj.psppro.emu.GameUiState().apply { menuOpen = menu }
        rule.setContent {
            PspProTheme {
                Box(Modifier.fillMaxSize()) {
                    uk.jj.psppro.ui.controls.MockGameScreen(false)
                    uk.jj.psppro.emu.GameOverlay(host, ui)
                }
            }
        }
        rule.mainClock.advanceTimeBy(1500)
        shot(name)
    }

    @Test @Config(qualifiers = "w914dp-h411dp-xxhdpi") fun gameLoading() = overlayShot("19-game-loading", 0, false)
    @Test @Config(qualifiers = "w914dp-h411dp-xxhdpi") fun gameMenu() = overlayShot("20-game-menu", 1, true)
    @Test @Config(qualifiers = "w914dp-h411dp-xxhdpi") fun gameError() = overlayShot("21-game-error", 3, false)

    @Test fun savesScreen() {
        val games = fakeGames()
        val save = uk.jj.psppro.data.PspSave(File("build/x/ULES01234DATA00"), "ULES01234", "Neon Drift", "Chapter 3 — The Docks", "Level 12 · 4h 21m", null, 1_200_000, System.currentTimeMillis() - 7_200_000)
        val data = uk.jj.psppro.ui.saves.SavesData(listOf(
            uk.jj.psppro.ui.saves.SaveGroup("ULES01234", games[0], "Neon Drift", listOf(save, save.copy(saveTitle = "Autosave", detail = "Level 11")), 4, 9_000_000),
            uk.jj.psppro.ui.saves.SaveGroup("ULUS10567", games[1], "Sky Ruins", emptyList(), 2, 5_000_000),
        ), loaded = true)
        rule.setContent { PspProTheme { uk.jj.psppro.ui.saves.SavesScreen(data, uk.jj.psppro.ui.saves.SavesActions({}, {}, {}, {}, {}, {})) } }
        rule.mainClock.advanceTimeBy(500)
        shot("30-saves")
    }

    @Test fun gameSettings() {
        val games = fakeGames()
        val ms = File("build/cheat-shot2").apply { mkdirs() }
        val cf = uk.jj.psppro.data.CheatFile(ms, "UCJS10089").also { it.import("_C1 Infinite health\n_L 0x1 0x2\n_C0 Max money\n_L 0x1 0x2\n") }
        rule.setContent {
            PspProTheme {
                uk.jj.psppro.ui.library.GameSettingsScreen(games[2], uk.jj.psppro.data.GameOptions(), cf, System.currentTimeMillis() - 3_600_000, 0.42f,
                    uk.jj.psppro.ui.library.GameSettingsActions({}, {}, {}, {}, {}, {}))
            }
        }
        rule.mainClock.advanceTimeBy(500)
        shot("31-game-settings")
    }

    private fun menuPage(name: String, rowY: Float) {
        val games = fakeGames()
        val lib = Library.get(ApplicationProvider.getApplicationContext())
        val host = FakeHost(lib.iconFile(games[2].key), lib.backgroundFile(games[2].key), 1)
        val ui = uk.jj.psppro.emu.GameUiState().apply { menuOpen = true }
        rule.setContent {
            PspProTheme {
                Box(Modifier.fillMaxSize()) {
                    uk.jj.psppro.ui.controls.MockGameScreen(false)
                    uk.jj.psppro.emu.GameOverlay(host, ui)
                }
            }
        }
        rule.mainClock.advanceTimeBy(800)
        rule.onNodeWithText(name).performClick()
        rule.mainClock.advanceTimeBy(1200)
        shot("32-menu-" + name.lowercase().replace(' ', '-'))
    }

    @Test @Config(qualifiers = "w914dp-h411dp-xxhdpi") fun menuStates() = menuPage("Save and load", 0f)
    @Test @Config(qualifiers = "w914dp-h411dp-xxhdpi") fun menuGraphics() = menuPage("Graphics", 0f)
    @Test @Config(qualifiers = "w914dp-h411dp-xxhdpi") fun menuCheats() = menuPage("Cheats", 0f)

    // ---- Stage 4 ------------------------------------------------------------------------------

    private val invite = uk.jj.psppro.net.Invite("UCJS10089", "Iron Tactics", "192.168.49.1", "AndroidShare_4821", "k7x2pq9mwd", "wpa2", "Jon")

    @Test fun together() {
        rule.setContent {
            PspProTheme {
                HomeScreen(listOf(
                    uk.jj.psppro.ui.home.togetherTab {
                        uk.jj.psppro.ui.together.TogetherScreen(AppSettings(playerName = "Jon"), 6, uk.jj.psppro.ui.together.TogetherActions({}, {}, {}, {}))
                    },
                    libraryTab { }, uk.jj.psppro.ui.home.savesTab { }, settingsTab { },
                ))
            }
        }
        rule.mainClock.advanceTimeBy(900)
        shot("40-together")
    }

    private fun hostActions() = uk.jj.psppro.ui.together.HostActions({}, {}, { "192.168.1.23" }, {}, { false }, { _, _ -> }, {})

    @Test fun hostPick() {
        val games = fakeGames()
        rule.setContent { PspProTheme { uk.jj.psppro.ui.together.HostScreen(games, null, "Jon", uk.jj.psppro.net.Hotspot.State.Off, hostActions()) } }
        rule.mainClock.advanceTimeBy(800)
        shot("41-host-pick")
    }

    @Test fun hostMode() {
        val games = fakeGames()
        rule.setContent { PspProTheme { uk.jj.psppro.ui.together.HostScreen(games, games[2], "Jon", uk.jj.psppro.net.Hotspot.State.Off, hostActions()) } }
        rule.mainClock.advanceTimeBy(800)
        shot("42-host-mode")
    }

    @Test fun hostReady() {
        val games = fakeGames()
        val on = uk.jj.psppro.net.Hotspot.State.On(uk.jj.psppro.net.HotspotInfo("AndroidShare_4821", "k7x2pq9mwd", "wpa2", "192.168.49.1"))
        rule.setContent { PspProTheme { uk.jj.psppro.ui.together.HostScreen(games, games[2], "Jon", on, hostActions()) } }
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithText("Make a hotspot").performClick()
        rule.mainClock.advanceTimeBy(800)
        shot("43-host-ready")
    }

    @Test fun joinFound() {
        val games = fakeGames()
        rule.setContent {
            PspProTheme {
                uk.jj.psppro.ui.together.JoinScreen(games, false, uk.jj.psppro.ui.together.JoinActions({ false }, {}, { _, _ -> }, {}), initialInvite = invite)
            }
        }
        rule.mainClock.advanceTimeBy(800)
        shot("44-join-found")
    }

    @Test fun joinScan() {
        rule.setContent {
            PspProTheme { uk.jj.psppro.ui.together.JoinScreen(emptyList(), false, uk.jj.psppro.ui.together.JoinActions({ false }, {}, { _, _ -> }, {})) }
        }
        rule.mainClock.advanceTimeBy(800)
        shot("45-join-scan")
    }

    @Test fun joinMissingGame() {
        rule.setContent {
            PspProTheme {
                uk.jj.psppro.ui.together.JoinScreen(emptyList(), false, uk.jj.psppro.ui.together.JoinActions({ false }, {}, { _, _ -> }, {}), initialInvite = invite)
            }
        }
        rule.mainClock.advanceTimeBy(800)
        shot("46-join-missing")
    }

    private fun sendActions() = uk.jj.psppro.ui.together.SendActions({}, { 8765 }, {}, { "192.168.1.23" }, {}, { false }, {}, {})

    @Test fun send() {
        rule.setContent { PspProTheme { uk.jj.psppro.ui.together.SendScreen(uk.jj.psppro.net.Hotspot.State.Off, 0, sendActions()) } }
        rule.mainClock.advanceTimeBy(800)
        shot("47-send")
    }

    @Test fun sendCode() {
        rule.mainClock.autoAdvance = false
        rule.setContent { PspProTheme { uk.jj.psppro.ui.together.SendScreen(uk.jj.psppro.net.Hotspot.State.Off, 1, sendActions()) } }
        rule.mainClock.advanceTimeBy(800)
        rule.onNodeWithText("Friend scans a code").performClick()
        rule.mainClock.advanceTimeBy(800)
        shot("48-send-code")
    }

    private val lockNoop = uk.jj.psppro.ui.lock.LockActions({ uk.jj.psppro.lock.AppLock.Check.Wrong(2) }, { 0 }, 4, {}, {})

    @Test fun lockScreen() {
        rule.setContent { PspProTheme { uk.jj.psppro.ui.lock.LockScreen(lockNoop) } }
        rule.mainClock.advanceTimeBy(600)
        rule.onNodeWithText("1").performClick()
        rule.onNodeWithText("2").performClick()
        rule.mainClock.advanceTimeBy(600)
        shot("50-lock")
    }

    @Test @Config(qualifiers = "w914dp-h411dp-xxhdpi") fun lockScreenLandscape() {
        rule.setContent { PspProTheme(Accents[1]) { uk.jj.psppro.ui.lock.LockScreen(lockNoop) } }
        rule.mainClock.advanceTimeBy(600)
        shot("51-lock-landscape")
    }

    @Test fun pinSetup() {
        rule.setContent { PspProTheme { uk.jj.psppro.ui.lock.PinSetupScreen({}, {}) } }
        rule.mainClock.advanceTimeBy(600)
        listOf("4", "8", "1", "5").forEach { rule.onNodeWithText(it).performClick() }
        rule.mainClock.advanceTimeBy(600)
        shot("52-pin-setup")
    }

    @Test fun settingsLock() {
        rule.setContent {
            PspProTheme {
                androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
                    SettingsScreen(AppSettings(gamesFolder = "x", gamesFolderName = "PSP Games", lockOn = true), 6, false, SettingsActions({}, {}, {}, {}, {}, biometricReady = true))
                }
            }
        }
        rule.onNodeWithText("Change PIN").performScrollTo()
        rule.mainClock.advanceTimeBy(500)
        shot("53-settings-lock")
    }

    @Test @Config(qualifiers = "w914dp-h411dp-xxhdpi") fun menuTwoPhones() {
        val games = fakeGames()
        val lib = Library.get(ApplicationProvider.getApplicationContext())
        val host = FakeHost(lib.iconFile(games[2].key), lib.backgroundFile(games[2].key), 1)
        val ui = uk.jj.psppro.emu.GameUiState().apply { menuOpen = true; link = uk.jj.psppro.emu.LinkUi(true, invite, uk.jj.psppro.emu.LinkUi.READY) }
        rule.setContent {
            PspProTheme {
                Box(Modifier.fillMaxSize()) {
                    uk.jj.psppro.ui.controls.MockGameScreen(false)
                    uk.jj.psppro.emu.GameOverlay(host, ui)
                }
            }
        }
        rule.mainClock.advanceTimeBy(800)
        rule.onNodeWithText("Two phones").performClick()
        rule.mainClock.advanceTimeBy(1500)
        shot("54-menu-two-phones")
    }

    @Test @Config(qualifiers = "w914dp-h411dp-xxhdpi") fun joinChip() {
        val games = fakeGames()
        val lib = Library.get(ApplicationProvider.getApplicationContext())
        val host = FakeHost(lib.iconFile(games[2].key), lib.backgroundFile(games[2].key), 1)
        val ui = uk.jj.psppro.emu.GameUiState().apply { link = uk.jj.psppro.emu.LinkUi(false, invite, uk.jj.psppro.emu.LinkUi.FAILED) }
        rule.setContent {
            PspProTheme {
                Box(Modifier.fillMaxSize()) {
                    uk.jj.psppro.ui.controls.MockGameScreen(false)
                    uk.jj.psppro.emu.GameOverlay(host, ui)
                }
            }
        }
        rule.mainClock.advanceTimeBy(1500)
        shot("55-join-chip")
    }
}
