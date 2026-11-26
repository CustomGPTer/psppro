package uk.jj.psppro.emu

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Bundle
import android.os.Process
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import org.json.JSONObject
import org.ppsspp.ppsspp.PpssppActivity
import uk.jj.psppro.controls.ControlsConfig
import uk.jj.psppro.controls.Haptics
import uk.jj.psppro.controls.PadInput
import uk.jj.psppro.controls.Psp
import uk.jj.psppro.data.AppSettings
import uk.jj.psppro.data.CheatFile
import uk.jj.psppro.data.GameOptions
import uk.jj.psppro.data.SaveStates
import uk.jj.psppro.data.StateSlot
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.jj.psppro.data.AtomicFiles
import uk.jj.psppro.data.Library
import uk.jj.psppro.data.Sessions
import uk.jj.psppro.engine.EngineBridge
import uk.jj.psppro.engine.EngineConfig
import uk.jj.psppro.ui.theme.Accents
import uk.jj.psppro.ui.theme.PspProTheme
import java.io.File

/**
 * The game screen. Runs in its own process (":emu") so every game starts on a clean engine
 * and a crash in a game can never take the library down with it.
 */
class GameActivity : PpssppActivity(), GameHost {
    private var gameKey = ""
    private var gameTitle = ""
    private var resumedAt = 0L
    private var playedMs = 0L
    private var quitting = false

    private val ui = GameUiState()
    private var options = GameOptions()
    private var app = AppSettings()
    private var resumeRequested = false
    private var resumeDone = false
    private var fastPressedAt = 0L
    private var rewindJob: kotlinx.coroutines.Job? = null
    private val scope = kotlinx.coroutines.MainScope()
    private lateinit var haptics: Haptics
    private var invite: uk.jj.psppro.net.Invite? = null
    private var joinNet: uk.jj.psppro.net.JoinNetwork? = null
    private var heartbeat: kotlinx.coroutines.Job? = null
    private var lockPrompt: android.os.CancellationSignal? = null
    override val hub = InputHub(onAction = ::onAction, onPressed = { haptics.tap() })
    private val pad = PadInput({ ui.cfg }, hub.pad).apply { onControllerUsed = { if (!ui.padInUse) runOnUiThread { ui.padInUse = true } } }

    override val title: String get() = gameTitle.ifBlank { "Game" }
    override val iconFile: File? get() = Library.get(this).iconFile(gameKey).takeIf { it.exists() }
    override val backgroundFile: File? get() = Library.get(this).backgroundFile(gameKey).takeIf { it.exists() }

    override fun onCreate(savedInstanceState: Bundle?) {
        gameKey = intent.getStringExtra(EXTRA_KEY).orEmpty()
        gameTitle = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        ui.cfg = ControlsConfig.load(this)
        haptics = Haptics(this) { ui.cfg.haptics }
        app = AppSettings.load(this)
        options = GameOptions.load(this, gameKey)
        resumeRequested = intent.getBooleanExtra(EXTRA_RESUME, false)
        invite = intent.getStringExtra(EXTRA_INVITE)?.let { uk.jj.psppro.net.Invite.parse(it) }
        val hosting = intent.getBooleanExtra(EXTRA_HOST, false)
        val link = invite?.let { uk.jj.psppro.net.Link(hosting, it.ip) }
        if (link != null) {
            resumeRequested = false // a linked game always starts fresh on both phones
            ui.link = LinkUi(hosting, invite!!, if (hosting) LinkUi.READY else LinkUi.CONNECTING)
        }
        EngineConfig.prepare(this, ui.cfg, options, app, link)
        // Locked if PSPPro was away longer than the lock allows (or the game was restored by Android).
        ui.locked = uk.jj.psppro.lock.AppLock.shouldLock(this, app, coldOpen = false)
        applyRecentsPrivacy()
        super.onCreate(savedInstanceState)
        if (link != null && !hosting) joinFriend()
        RunningGame.write(this, gameKey)
        Sessions.started(this, gameKey)
        if (resumeRequested) scope.launch { resumeFromAutoSave() }
    }

    /** Joins the host's hotspot for this game (Android asks the player once). */
    private fun joinFriend() {
        val inv = invite ?: return
        val net = joinNet ?: uk.jj.psppro.net.JoinNetwork(this).also { joinNet = it }
        net.connect(inv) { st ->
            val l = ui.link ?: return@connect
            ui.link = l.copy(status = when (st) {
                uk.jj.psppro.net.JoinNetwork.State.CONNECTING -> LinkUi.CONNECTING
                uk.jj.psppro.net.JoinNetwork.State.LINKED, uk.jj.psppro.net.JoinNetwork.State.NOT_NEEDED -> LinkUi.READY
                uk.jj.psppro.net.JoinNetwork.State.FAILED -> LinkUi.FAILED
                uk.jj.psppro.net.JoinNetwork.State.LOST -> LinkUi.LOST
            })
            if (st == uk.jj.psppro.net.JoinNetwork.State.LINKED) ui.toast = "Joined ${inv.hostName.ifBlank { "your friend" }}'s hotspot"
        }
    }

    override fun retryLink() { if (ui.link?.host == false) joinFriend() }

    override fun hostPlayers(): Int = try { EngineBridge.hostPlayers() } catch (_: Throwable) { 0 }
    override fun linkActive(): Boolean = try { EngineBridge.linkActive() } catch (_: Throwable) { false }

    // ---- App lock ---------------------------------------------------------------------------

    private fun applyRecentsPrivacy() {
        if (android.os.Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!uk.jj.psppro.lock.AppLock.enabled(this, app))
    }

    override fun onStart() {
        super.onStart()
        if (!ui.locked && uk.jj.psppro.lock.AppLock.shouldLock(this, app, coldOpen = false)) ui.locked = true
    }

    override fun onStop() {
        if (!ui.locked) uk.jj.psppro.lock.AppLock.touch(this)
        super.onStop()
    }

    override fun lockActions() = uk.jj.psppro.ui.lock.LockActions(
        check = { uk.jj.psppro.lock.AppLock.check(this, it) },
        waitSeconds = { uk.jj.psppro.lock.AppLock.waitSeconds(this) },
        pinLength = uk.jj.psppro.lock.AppLock.pinLength(this),
        biometric = if (app.lockFingerprint && uk.jj.psppro.lock.AppLock.biometricReady(this)) ({
            lockPrompt?.cancel()
            lockPrompt = uk.jj.psppro.lock.AppLock.askBiometric(this) { unlock() }
        }) else null,
        unlocked = ::unlock,
    )

    private fun unlock() {
        ui.locked = false
        uk.jj.psppro.lock.AppLock.touch(this)
    }

    /** "Continue": once the game is up, put the player back exactly where they quit. */
    private suspend fun resumeFromAutoSave() {
        while (gameState() == 0) kotlinx.coroutines.delay(100)
        if (gameState() != 1 || resumeDone) return
        resumeDone = true
        kotlinx.coroutines.delay(400)
        val slot = SaveStates.slot(this, statePrefixSafe(), SaveStates.AUTO_SLOT)
        if (!slot.exists) return
        ui.busy = "Picking up where you left off…"
        val ok = withContext(kotlinx.coroutines.Dispatchers.IO) { EngineBridge.await(EngineBridge.loadSlot(SaveStates.AUTO_SLOT)) }
        ui.busy = null
        ui.toast = if (ok) "Carried on from where you left off" else "Couldn't load your last place — started fresh"
    }

    private fun statePrefixSafe(): String = try { EngineBridge.statePrefix() } catch (_: Throwable) { "" }

    /** The engine sets its surface as the whole window; PSPPro's controls and menus sit on top. */
    override fun setContentView(view: View?) {
        val root = FrameLayout(this)
        (view?.parent as? ViewGroup)?.removeView(view)
        root.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val accent = Accents[AppSettings.load(this).accent.coerceIn(0, Accents.lastIndex)]
        val overlay = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent { PspProTheme(accent) { GameOverlay(this@GameActivity, ui) } }
        }
        root.addView(overlay, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        super.setContentView(root)
    }

    override fun onNewIntent(intent: Intent) {
        // Same game asked for again: just carry on. The library never sends a different game
        // while this one is open (it closes this one first).
        setIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        resumedAt = SystemClock.elapsedRealtime()
        heartbeat?.cancel()
        heartbeat = scope.launch {
            while (true) {
                if (!ui.locked) uk.jj.psppro.lock.AppLock.touch(this@GameActivity)
                kotlinx.coroutines.delay(15_000)
            }
        }
    }

    override fun onPause() {
        heartbeat?.cancel(); heartbeat = null
        if (!ui.locked) uk.jj.psppro.lock.AppLock.touch(this)
        if (resumedAt > 0) playedMs += SystemClock.elapsedRealtime() - resumedAt
        resumedAt = 0
        flushPlayTime()
        pad.releaseAll()
        hub.releaseAll()
        super.onPause()
    }

    private fun flushPlayTime() {
        val secs = playedMs / 1000
        if (secs > 0) {
            Sessions.record(this, gameKey, secs)
            playedMs -= secs * 1000
        }
    }

    // ---- Physical controllers -------------------------------------------------------------

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (pad.onKey(event)) return true
        // Keyboard Escape behaves like Back: it opens PSPPro's menu, never the engine's.
        if (event.keyCode == KeyEvent.KEYCODE_ESCAPE) {
            if (event.action == KeyEvent.ACTION_UP) onBackPressedDispatcher.onBackPressed()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (pad.onMotion(event)) return true
        return super.onGenericMotionEvent(event)
    }

    private fun onAction(action: Int, pressed: Boolean) {
        runOnUiThread {
            when (action) {
                Psp.ACTION_MENU -> if (pressed && !ui.editing) ui.menuOpen = !ui.menuOpen
                // Fast forward: a quick tap switches it on or off; holding it speeds up only while held.
                Psp.ACTION_FAST -> if (ui.link != null) { if (pressed) ui.toast = "Speed stays normal while the phones are linked" } else if (pressed) {
                    fastPressedAt = SystemClock.elapsedRealtime()
                    if (!ui.fastOn) setFast(true) else fastPressedAt = -1L
                } else {
                    val held = fastPressedAt > 0 && SystemClock.elapsedRealtime() - fastPressedAt > 350
                    if (fastPressedAt == -1L || held) setFast(false)
                    fastPressedAt = 0L
                }
                Psp.ACTION_REWIND -> if (pressed && app.rewind) {
                    rewindJob?.cancel()
                    rewindJob = scope.launch {
                        while (true) {
                            val seq = try { EngineBridge.rewind() } catch (_: Throwable) { -1 }
                            if (seq < 0) { ui.toast = "Nothing further back yet"; break }
                            withContext(kotlinx.coroutines.Dispatchers.IO) { EngineBridge.await(seq, 3000) }
                            kotlinx.coroutines.delay(250)
                        }
                    }
                } else if (!pressed) { rewindJob?.cancel(); rewindJob = null }
            }
        }
    }

    private fun setFast(on: Boolean) {
        ui.fastOn = on
        try { EngineBridge.setFastForward(on) } catch (_: Throwable) { }
    }

    // ---- GameHost --------------------------------------------------------------------------

    override fun gameState(): Int = try { EngineBridge.gameState() } catch (_: Throwable) { 0 }
    override fun bootError(): String = try { EngineBridge.bootError() } catch (_: Throwable) { "" }
    override fun pause() { try { EngineBridge.pauseGame() } catch (_: Throwable) { } }
    override fun resume() { try { EngineBridge.resumeGame() } catch (_: Throwable) { } }
    override fun haptic() = haptics.tap()

    override val rewindEnabled: Boolean get() = app.rewind && ui.link == null

    override fun options() = options

    override fun setOptions(o: GameOptions) {
        val vulkanChanged = o.vulkan != options.vulkan
        options = o
        GameOptions.save(this, gameKey, o)
        try {
            EngineBridge.applyGraphics(o.resolution, o.texScale, o.aniso, o.frameSkip, o.autoSkip, o.filter, o.showFps)
        } catch (_: Throwable) { }
        if (vulkanChanged) ui.toast = "Graphics engine changes next time you start the game"
    }

    override fun slots(): List<StateSlot> {
        val p = statePrefixSafe()
        return if (p.isBlank()) emptyList() else SaveStates.all(this, p)
    }

    override suspend fun saveState(slot: Int) = withContext(kotlinx.coroutines.Dispatchers.IO) { EngineBridge.await(EngineBridge.saveSlot(slot)) }
    override suspend fun loadState(slot: Int) = withContext(kotlinx.coroutines.Dispatchers.IO) { EngineBridge.await(EngineBridge.loadSlot(slot)) }
    override suspend fun undoLoad() = withContext(kotlinx.coroutines.Dispatchers.IO) { EngineBridge.await(EngineBridge.undoLoad()) }
    override fun canUndoLoad() = try { EngineBridge.hasUndoLoad() } catch (_: Throwable) { false }
    override fun deleteState(slot: StateSlot) = SaveStates.delete(slot)

    override fun cheats(): CheatFile? {
        val id = statePrefixSafe().substringBefore('_')
        return if (id.isBlank()) null else CheatFile(EngineConfig.memstick(this), id)
    }

    override fun cheatsChanged(on: Boolean) {
        try { EngineBridge.setCheats(on) } catch (_: Throwable) { }
    }

    override fun saveControls(cfg: ControlsConfig) {
        ControlsConfig.save(this, cfg)
    }

    override fun applyOrientation(cfg: ControlsConfig) {
        requestedOrientation = orientationFor(cfg)
    }

    override fun overrideOrientation(): Int = orientationFor(ui.cfg)

    private fun orientationFor(cfg: ControlsConfig) = when (cfg.orientation) {
        ControlsConfig.ORIENT_LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        ControlsConfig.ORIENT_PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        else -> ActivityInfo.SCREEN_ORIENTATION_FULL_USER
    }

    override fun quit() = runOnUiThread { quitWithSave() }

    /** Quit, first saving the exact moment so "Continue" can carry on from here. */
    private fun quitWithSave() {
        if (quitting) return
        if (!app.autoSave || ui.link != null || gameState() !in 1..2) { quitGame(); return }
        quitting = true
        ui.menuOpen = false
        ui.busy = "Saving your place…"
        scope.launch {
            withContext(kotlinx.coroutines.Dispatchers.IO) { EngineBridge.await(EngineBridge.saveSlot(SaveStates.AUTO_SLOT), 10_000) }
            quitting = false
            quitGame()
        }
    }

    private fun quitGame() {
        if (quitting) return
        quitting = true
        RunningGame.clear(this)
        finish()
    }

    override fun processCommand(command: String, params: String): Boolean {
        if (command == "finish") {
            // The game itself asked to exit (or the engine wanted its own menu).
            runOnUiThread { quitGame() }
            return true
        }
        return super.processCommand(command, params)
    }

    override fun onDestroy() {
        joinNet?.release()
        lockPrompt?.cancel()
        super.onDestroy()
        if (isFinishing) {
            RunningGame.clear(this)
            // A fresh engine for the next game.
            Process.killProcess(Process.myPid())
        }
    }

    companion object {
        const val EXTRA_KEY = "uk.jj.psppro.KEY"
        const val EXTRA_TITLE = "uk.jj.psppro.TITLE"
        const val EXTRA_RESUME = "uk.jj.psppro.RESUME"
        const val EXTRA_INVITE = "uk.jj.psppro.INVITE"
        const val EXTRA_HOST = "uk.jj.psppro.HOST"

        fun intent(context: Context, uri: String, key: String, title: String, resume: Boolean = false, invite: uk.jj.psppro.net.Invite? = null, host: Boolean = false) =
            Intent(context, GameActivity::class.java).apply {
                data = Uri.parse(uri)
                putExtra(EXTRA_KEY, key)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_RESUME, resume)
                if (invite != null) { putExtra(EXTRA_INVITE, invite.toUri()); putExtra(EXTRA_HOST, host) }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
    }
}

/** Which game is open in the game process, so the library can offer to switch safely. */
object RunningGame {
    private fun file(c: Context) = File(c.filesDir, "running.json")

    fun write(c: Context, key: String) =
        AtomicFiles.writeText(file(c), JSONObject().put("key", key).put("pid", Process.myPid()).toString())

    fun clear(c: Context) { file(c).delete() }

    /** Returns (key, pid) if a game process is really still alive. */
    fun current(c: Context): Pair<String, Int>? {
        val o = try { JSONObject(file(c).readText()) } catch (_: Exception) { return null }
        val pid = o.optInt("pid")
        val am = c.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
        val alive = am.runningAppProcesses?.any { it.pid == pid && it.processName.endsWith(":emu") } == true
        if (!alive) { clear(c); return null }
        return o.optString("key") to pid
    }

    fun stop(c: Context) {
        current(c)?.let { Process.killProcess(it.second) }
        clear(c)
    }
}
