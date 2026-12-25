package uk.jj.psppro

import android.app.ActivityOptions
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uk.jj.psppro.data.Backup
import uk.jj.psppro.data.CheatFile
import uk.jj.psppro.data.CsoConverter
import uk.jj.psppro.data.GameOptions
import uk.jj.psppro.data.PspSave
import uk.jj.psppro.data.PspSaves
import uk.jj.psppro.data.SaveStates
import uk.jj.psppro.data.formatSize
import uk.jj.psppro.engine.EngineConfig
import uk.jj.psppro.ui.components.glass
import uk.jj.psppro.ui.home.savesTab
import uk.jj.psppro.ui.library.GameSettingsActions
import uk.jj.psppro.ui.library.GameSettingsScreen
import uk.jj.psppro.ui.library.PreviewMusic
import uk.jj.psppro.ui.saves.SaveGroup
import uk.jj.psppro.ui.saves.SavesActions
import uk.jj.psppro.ui.saves.SavesData
import uk.jj.psppro.ui.saves.SavesScreen
import android.content.pm.ActivityInfo
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.compose.BackHandler
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import uk.jj.psppro.controls.ControlsConfig
import uk.jj.psppro.controls.Part
import uk.jj.psppro.ui.controls.ControllerSettingsScreen
import uk.jj.psppro.ui.controls.LayoutEditorScreen
import uk.jj.psppro.ui.controls.PadMappingScreen
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import uk.jj.psppro.data.AppSettings
import uk.jj.psppro.data.Game
import uk.jj.psppro.data.Library
import uk.jj.psppro.emu.GameActivity
import uk.jj.psppro.emu.RunningGame
import uk.jj.psppro.ui.home.HomeScreen
import uk.jj.psppro.ui.home.libraryTab
import uk.jj.psppro.ui.home.settingsTab
import uk.jj.psppro.ui.library.GameDetailsSheet
import uk.jj.psppro.ui.library.LibraryActions
import uk.jj.psppro.ui.library.LibraryScreen
import uk.jj.psppro.ui.opening.OpeningScreen
import uk.jj.psppro.ui.settings.LicencesScreen
import uk.jj.psppro.ui.settings.SettingsActions
import uk.jj.psppro.ui.settings.SettingsScreen
import uk.jj.psppro.ui.theme.Accents
import uk.jj.psppro.ui.theme.Pal
import uk.jj.psppro.ui.theme.PspProTheme
import uk.jj.psppro.lock.AppLock
import uk.jj.psppro.net.AppSender
import uk.jj.psppro.net.Hotspot
import uk.jj.psppro.net.Invite
import uk.jj.psppro.net.NetAddrs
import uk.jj.psppro.ui.home.togetherTab
import uk.jj.psppro.ui.lock.LockActions
import uk.jj.psppro.ui.lock.LockScreen
import uk.jj.psppro.ui.lock.PinSetupScreen
import uk.jj.psppro.ui.together.HostActions
import uk.jj.psppro.ui.together.HostScreen
import uk.jj.psppro.ui.together.JoinActions
import uk.jj.psppro.ui.together.JoinScreen
import uk.jj.psppro.ui.together.SendActions
import uk.jj.psppro.ui.together.SendScreen
import uk.jj.psppro.ui.together.TogetherActions
import uk.jj.psppro.ui.together.TogetherScreen

class MainActivity : ComponentActivity() {
    private val library by lazy { Library.get(this) }
    private var settings by mutableStateOf(AppSettings())
    private var controls by mutableStateOf(ControlsConfig())
    private var keyCapture: ((Int) -> Unit)? = null
    private var locked by mutableStateOf(false)
    private var heartbeat: kotlinx.coroutines.Job? = null
    private var lockPrompt: android.os.CancellationSignal? = null
    private var cameraGranted by mutableStateOf(false)
    private var pendingHotspot = false
    private lateinit var hotspotPermLauncher: androidx.activity.result.ActivityResultLauncher<Array<String>>
    private lateinit var cameraPermLauncher: androidx.activity.result.ActivityResultLauncher<String>

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Pal.Bar.toArgb()),
        )
        super.onCreate(savedInstanceState)
        settings = AppSettings.load(this)
        controls = ControlsConfig.load(this)
        // Opened afresh: ask for the PIN (if the lock is on). Brought back: only if away too long.
        locked = AppLock.shouldLock(this, settings, coldOpen = savedInstanceState == null)
        applyRecentsPrivacy()
        cameraGranted = checkSelfPermission(android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED
        hotspotPermLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
            if (pendingHotspot) {
                pendingHotspot = false
                if (hotspotPermitted()) startHotspotNow()
                else Hotspot.refuse("PSPPro needs the ${if (android.os.Build.VERSION.SDK_INT >= 33) "Nearby devices" else "Location"} permission to make a hotspot. Android asks for it for any app that makes one; PSPPro never reads where you are.")
            }
        }
        cameraPermLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { cameraGranted = it }
        lifecycleScope.launch {
            library.load()
            if (settings.gamesFolder.isNotBlank()) scan()
        }
        setContent { App() }
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch { library.refreshPlayTime() }
        heartbeat?.cancel()
        heartbeat = lifecycleScope.launch {
            while (true) {
                if (!locked) AppLock.touch(this@MainActivity)
                kotlinx.coroutines.delay(15_000)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (!locked && AppLock.shouldLock(this, settings, coldOpen = false)) locked = true
    }

    override fun onStop() {
        if (!locked) AppLock.touch(this)
        super.onStop()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) {
            AppSender.stop(this)
            Hotspot.stop(this)
        }
    }

    // ---- App lock -------------------------------------------------------------------------

    private fun applyRecentsPrivacy() {
        if (android.os.Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!AppLock.enabled(this, settings))
    }

    private fun unlock() {
        locked = false
        AppLock.touch(this)
    }

    private fun lockActions() = LockActions(
        check = { AppLock.check(this, it) },
        waitSeconds = { AppLock.waitSeconds(this) },
        pinLength = AppLock.pinLength(this),
        biometric = if (settings.lockFingerprint && AppLock.biometricReady(this)) ({
            lockPrompt?.cancel()
            lockPrompt = AppLock.askBiometric(this) { unlock() }
        }) else null,
        unlocked = ::unlock,
    )

    // ---- Two phones -----------------------------------------------------------------------

    private fun hotspotPermissions(): Array<String> =
        if (android.os.Build.VERSION.SDK_INT >= 33) arrayOf(android.Manifest.permission.NEARBY_WIFI_DEVICES)
        else arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION)

    private fun hotspotPermitted(): Boolean {
        val needed = if (android.os.Build.VERSION.SDK_INT >= 33) android.Manifest.permission.NEARBY_WIFI_DEVICES else android.Manifest.permission.ACCESS_FINE_LOCATION
        return checkSelfPermission(needed) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    private fun startHotspot() {
        if (Hotspot.state is Hotspot.State.On) return
        if (!hotspotPermitted()) { pendingHotspot = true; hotspotPermLauncher.launch(hotspotPermissions()); return }
        startHotspotNow()
    }

    private fun startHotspotNow() {
        if (Hotspot.locationNeeded(this)) {
            Hotspot.refuse("Android needs Location switched on to make a hotspot (PSPPro never reads where you are). Switch it on, then try again.")
            return
        }
        Hotspot.start(this)
    }

    private fun openLocationSettings() {
        try { startActivity(Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)) } catch (_: Exception) { }
    }

    /** Starts a two-phone game. Any game already open is closed first, so both phones start clean. */
    private fun launchLinked(game: Game, invite: Invite, host: Boolean) {
        PreviewMusic.stop()
        RunningGame.stop(this)
        val opts = ActivityOptions.makeCustomAnimation(this, android.R.anim.fade_in, android.R.anim.fade_out).toBundle()
        startActivity(GameActivity.intent(this, game.uri, game.key, game.displayTitle, invite = invite, host = host), opts)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val cap = keyCapture
        if (cap != null && event.keyCode != KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) cap(event.keyCode)
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        // Analogue triggers while mapping: treat them as the L2/R2 buttons.
        val cap = keyCapture
        if (cap != null && event.source and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK) {
            if (event.getAxisValue(MotionEvent.AXIS_LTRIGGER) > 0.6f || event.getAxisValue(MotionEvent.AXIS_BRAKE) > 0.6f) { cap(KeyEvent.KEYCODE_BUTTON_L2); return true }
            if (event.getAxisValue(MotionEvent.AXIS_RTRIGGER) > 0.6f || event.getAxisValue(MotionEvent.AXIS_GAS) > 0.6f) { cap(KeyEvent.KEYCODE_BUTTON_R2); return true }
        }
        return super.onGenericMotionEvent(event)
    }

    private fun updateControls(c: ControlsConfig) {
        controls = c
        ControlsConfig.save(this, c)
    }

    /** The layout editor shows the real screen shape: lock the turn and hide the bars. */
    private fun setEditorMode(portrait: Boolean?) {
        val ctl = WindowInsetsControllerCompat(window, window.decorView)
        if (portrait == null) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            ctl.show(WindowInsetsCompat.Type.systemBars())
        } else {
            requestedOrientation = if (portrait) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            ctl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            ctl.hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun updateSettings(s: AppSettings) {
        settings = s
        AppSettings.save(this, s)
    }

    private fun scan() {
        val uri = settings.gamesFolder.takeIf { it.isNotBlank() }?.let(Uri::parse) ?: return
        lifecycleScope.launch { library.scan(this@MainActivity, uri) }
    }

    private fun onFolderChosen(uri: Uri?) {
        uri ?: return
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try { contentResolver.takePersistableUriPermission(uri, flags) } catch (_: SecurityException) {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        // Let go of the old folder so the app only holds the one it uses.
        val old = settings.gamesFolder
        if (old.isNotBlank() && old != uri.toString()) {
            try { contentResolver.releasePersistableUriPermission(Uri.parse(old), flags) } catch (_: Exception) { }
        }
        val name = DocumentFile.fromTreeUri(this, uri)?.name.orEmpty()
        updateSettings(settings.copy(gamesFolder = uri.toString(), gamesFolderName = name))
        scan()
    }

    private fun launch(game: Game, resume: Boolean = false) {
        PreviewMusic.stop()
        val opts = ActivityOptions.makeCustomAnimation(this, android.R.anim.fade_in, android.R.anim.fade_out).toBundle()
        startActivity(GameActivity.intent(this, game.uri, game.key, game.displayTitle, resume), opts)
    }

    override fun onPause() {
        super.onPause()
        PreviewMusic.stop()
    }

    /** Where each game was left (automatic save on quit), by game key. */
    private fun places(games: List<Game>): Map<String, Long> =
        games.mapNotNull { g -> SaveStates.autoSaveFor(this, g.discId)?.let { g.key to it.modified } }.toMap()

    private fun loadSaves(games: List<Game>): SavesData {
        val byId = games.filter { it.discId.isNotBlank() }.associateBy { it.discId }
        val saves = PspSaves.all(this).groupBy { it.gameId }
        val stateFiles = SaveStates.dir(this).listFiles { f -> f.name.endsWith(".ppst") }?.toList().orEmpty()
        val stateIds = stateFiles.groupBy { it.name.take(9) }
        val ids = (saves.keys + stateIds.keys).toSortedSet()
        val groups = ids.map { id ->
            val g = byId[id]
            val list = saves[id].orEmpty()
            val states = stateIds[id].orEmpty()
            SaveGroup(
                gameId = id, game = g,
                title = g?.displayTitle ?: list.firstOrNull()?.title?.ifBlank { null } ?: id,
                saves = list,
                stateCount = states.size,
                stateBytes = states.sumOf { it.length() } + states.sumOf { java.io.File(it.path.removeSuffix(".ppst") + ".jpg").length() },
            )
        }.sortedByDescending { grp -> (grp.saves.maxOfOrNull { it.modified } ?: 0L) }
        return SavesData(groups, loaded = true)
    }

    @Composable
    private fun App() {
        val accent = Accents[settings.accent.coerceIn(0, Accents.lastIndex)]
        PspProTheme(accent) {
            val state by library.state.collectAsState()
            var opening by rememberSaveable { mutableStateOf(true) }
            var details by remember { mutableStateOf<Game?>(null) }
            var switchTo by remember { mutableStateOf<Pair<Game, String>?>(null) }
            var licences by rememberSaveable { mutableStateOf(false) }
            var controllerOpen by rememberSaveable { mutableStateOf(false) }
            var mappingOpen by rememberSaveable { mutableStateOf(false) }
            var editing by rememberSaveable { mutableStateOf<Boolean?>(null) }
            var selectedPart by remember { mutableStateOf<Part?>(null) }
            val scope = rememberCoroutineScope()
            val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { onFolderChosen(it) }
            var placesMap by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
            var savesData by remember { mutableStateOf(SavesData()) }
            var savesVersion by remember { mutableIntStateOf(0) }
            var settingsFor by remember { mutableStateOf<Game?>(null) }
            var gameOptions by remember { mutableStateOf(GameOptions()) }
            var cheatsVersion by remember { mutableIntStateOf(0) }
            var shrinking by remember { mutableStateOf<Pair<String, Float>?>(null) }
            var notice by remember { mutableStateOf<String?>(null) }
            var deleteOriginal by remember { mutableStateOf<Pair<Game, CsoConverter.Result>?>(null) }
            var exportTarget by remember { mutableStateOf<PspSave?>(null) }
            var hostOpen by rememberSaveable { mutableStateOf(false) }
            var hostPreset by remember { mutableStateOf<Game?>(null) }
            var joinOpen by rememberSaveable { mutableStateOf(false) }
            var sendOpen by rememberSaveable { mutableStateOf(false) }
            var pinSetup by remember { mutableStateOf(false) }
            LaunchedEffect(state.games, savesVersion) {
                val g = state.games
                placesMap = withContext(Dispatchers.IO) { places(g) }
                savesData = withContext(Dispatchers.IO) { loadSaves(g) }
            }
            androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { savesVersion++; onPauseOrDispose { } }

            fun toast(msg: String) { notice = msg }
            // Nothing stays open over the lock.
            LaunchedEffect(locked) { if (locked) { details = null; switchTo = null; deleteOriginal = null } }

            val backupPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
                uri ?: return@rememberLauncherForActivityResult
                scope.launch {
                    val n = try { Backup.export(this@MainActivity, uri) } catch (_: Exception) { -1 }
                    toast(if (n >= 0) "Backed up $n files" else "Couldn't make the backup")
                }
            }
            val restorePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                uri ?: return@rememberLauncherForActivityResult
                scope.launch {
                    val msg = try {
                        val n = Backup.restore(this@MainActivity, uri)
                        settings = AppSettings.load(this@MainActivity); controls = ControlsConfig.load(this@MainActivity)
                        library.reloadIndex()
                        "Restored $n files"
                    } catch (e: IllegalArgumentException) { e.message ?: "Couldn't restore" } catch (_: Exception) { "Couldn't restore that file" }
                    savesVersion++; toast(msg)
                }
            }
            val importSavePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                uri ?: return@rememberLauncherForActivityResult
                scope.launch {
                    val msg = try { "Added ${Backup.importSave(this@MainActivity, uri)} game save(s)" } catch (e: IllegalArgumentException) { e.message ?: "Couldn't add that save" } catch (_: Exception) { "Couldn't add that save" }
                    savesVersion++; toast(msg)
                }
            }
            val exportSavePicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
                val s0 = exportTarget ?: return@rememberLauncherForActivityResult
                uri ?: return@rememberLauncherForActivityResult
                scope.launch {
                    try { Backup.exportSave(this@MainActivity, s0, uri); toast("Save copied") } catch (_: Exception) { toast("Couldn't copy that save") }
                }
            }
            val cheatPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                val g = settingsFor ?: return@rememberLauncherForActivityResult
                uri ?: return@rememberLauncherForActivityResult
                scope.launch {
                    val n = withContext(Dispatchers.IO) {
                        try {
                            val text = contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }
                            CheatFile(EngineConfig.memstick(this@MainActivity), g.discId).import(text)
                        } catch (_: Exception) { -1 }
                    }
                    cheatsVersion++
                    toast(when {
                        n > 0 -> "Found $n cheats for ${g.displayTitle}"
                        n == 0 -> "That file has no cheats for ${g.discId}"
                        else -> "Couldn't read that file"
                    })
                }
            }

            fun play(game: Game) {
                val running = RunningGame.current(this@MainActivity)
                if (running != null && running.first != game.key) {
                    val title = state.games.firstOrNull { it.key == running.first }?.displayTitle ?: "the game that's open"
                    switchTo = game to title
                } else launch(game)
            }

            val libActions = LibraryActions(
                play = ::play,
                resume = { g ->
                    val running = RunningGame.current(this@MainActivity)
                    if (running != null && running.first != g.key) play(g) else launch(g, resume = true)
                },
                openSettings = { g -> settingsFor = g; gameOptions = GameOptions.load(this@MainActivity, g.key) },
                toggleFavourite = { g -> scope.launch { library.setFavourite(g.key, !g.favourite) } },
                showDetails = { details = it },
                chooseFolder = { picker.launch(null) },
                setView = { updateSettings(settings.copy(libraryView = it)) },
                playWithFriend = { g -> hostPreset = g; hostOpen = true },
            )
            val setActions = SettingsActions(
                update = ::updateSettings,
                chooseFolder = { picker.launch(null) },
                rescan = ::scan,
                showLicences = { licences = true },
                openController = { controllerOpen = true },
                openSend = { sendOpen = true },
                setLock = { on ->
                    if (on) pinSetup = true
                    else {
                        AppLock.clear(this@MainActivity)
                        updateSettings(settings.copy(lockOn = false)); applyRecentsPrivacy()
                        toast("App lock is off")
                    }
                },
                changePin = { pinSetup = true },
                biometricReady = AppLock.biometricReady(this@MainActivity),
                openWeb = { page ->
                    try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://customgpter.github.io/psppro/$page"))) } catch (_: Exception) { toast("No browser found") }
                },
            )
            val togetherActions = TogetherActions(
                host = { hostPreset = null; hostOpen = true },
                join = { joinOpen = true },
                send = { sendOpen = true },
                setName = { updateSettings(settings.copy(playerName = it)) },
            )

            Box(Modifier.fillMaxSize().background(Pal.Void)) {
                HomeScreen(
                    listOf(
                        libraryTab { LibraryScreen(state, settings, libActions, placesMap) },
                        togetherTab { TogetherScreen(settings, state.games.size, togetherActions) },
                        savesTab {
                            SavesScreen(savesData, SavesActions(
                                backup = { backupPicker.launch("PSPPro backup ${java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.UK).format(java.util.Date())}.zip") },
                                restore = { restorePicker.launch(arrayOf("application/zip", "application/octet-stream")) },
                                importSave = { importSavePicker.launch(arrayOf("application/zip", "application/octet-stream")) },
                                exportSave = { s0 -> exportTarget = s0; exportSavePicker.launch("${s0.folder.name}.zip") },
                                deleteSave = { s0 -> scope.launch { withContext(Dispatchers.IO) { s0.folder.deleteRecursively() }; savesVersion++; toast("Save deleted") } },
                                deleteStates = { g -> scope.launch { withContext(Dispatchers.IO) { SaveStates.filesFor(this@MainActivity, g.gameId).forEach { it.delete() } }; savesVersion++; toast("Save states cleared") } },
                            ))
                        },
                        settingsTab { SettingsScreen(settings, state.games.size, state.scanning, setActions) },
                    )
                )
                AnimatedVisibility(opening, enter = fadeIn(), exit = fadeOut(tween(450))) {
                    OpeningScreen(accent, settings.openingSound) { opening = false }
                }
                if (licences) LicencesScreen { licences = false }
                settingsFor?.let { g0 ->
                    val g = state.games.firstOrNull { it.key == g0.key } ?: g0
                    val cheats = remember(g.key, cheatsVersion) { if (g.discId.isBlank()) null else CheatFile(EngineConfig.memstick(this@MainActivity), g.discId) }
                    GameSettingsScreen(
                        g, gameOptions, cheats, placesMap[g.key] ?: 0L,
                        shrinkProgress = shrinking?.takeIf { it.first == g.key }?.second,
                        actions = GameSettingsActions(
                            setOptions = { o -> gameOptions = o; GameOptions.save(this@MainActivity, g.key, o) },
                            importCheats = { cheatPicker.launch(arrayOf("*/*")) },
                            removeCheats = { cheats?.delete(); cheatsVersion++ },
                            shrink = {
                                val tree = settings.gamesFolder.takeIf { it.isNotBlank() }?.let(Uri::parse)
                                if (tree != null && shrinking == null) scope.launch {
                                    window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                                    shrinking = g.key to 0f
                                    try {
                                        val r = CsoConverter.convert(this@MainActivity, g, tree) { p -> runOnUiThread { shrinking = g.key to p } }
                                        deleteOriginal = g to r
                                    } catch (e: Exception) {
                                        toast(e.message ?: "Couldn't shrink this game")
                                    } finally {
                                        shrinking = null
                                        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                                    }
                                }
                            },
                            forgetPlace = {
                                SaveStates.autoSaveFor(this@MainActivity, g.discId)?.let { SaveStates.delete(it) }
                                savesVersion++
                            },
                            close = { settingsFor = null },
                        )
                    )
                }
                if (controllerOpen) ControllerSettingsScreen(
                    controls, ::updateControls,
                    onEditLayout = { p -> editing = p; selectedPart = null; setEditorMode(p) },
                    onMapping = { mappingOpen = true },
                    onClose = { controllerOpen = false },
                )
                if (mappingOpen) PadMappingScreen(
                    controls, ::updateControls,
                    capture = { keyCapture = it },
                    onClose = { keyCapture = null; mappingOpen = false },
                )
                if (hostOpen) HostScreen(
                    state.games, hostPreset, settings.nickname, Hotspot.state,
                    HostActions(
                        startHotspot = ::startHotspot,
                        stopHotspot = { Hotspot.stop(this@MainActivity) },
                        sameWifiIp = { NetAddrs.sameNetworkIp(this@MainActivity) },
                        openLocationSettings = ::openLocationSettings,
                        locationOff = { Hotspot.locationNeeded(this@MainActivity) },
                        play = { g, inv -> launchLinked(g, inv, host = true) },
                        close = { Hotspot.stop(this@MainActivity); hostOpen = false; hostPreset = null },
                    )
                )
                if (joinOpen) JoinScreen(
                    state.games, cameraGranted,
                    JoinActions(
                        cameraAllowed = { cameraGranted },
                        askCamera = { cameraPermLauncher.launch(android.Manifest.permission.CAMERA) },
                        play = { g, inv -> joinOpen = false; launchLinked(g, inv, host = false) },
                        close = { joinOpen = false },
                    )
                )
                if (sendOpen) SendScreen(
                    Hotspot.state, AppSender.sent,
                    SendActions(
                        share = {
                            try { startActivity(AppSender.shareIntent(this@MainActivity)) } catch (_: Exception) { toast("Couldn't open the share list") }
                        },
                        startPage = { AppSender.start(this@MainActivity) },
                        stopPage = { AppSender.stop(this@MainActivity); Hotspot.stop(this@MainActivity) },
                        sameWifiIp = { NetAddrs.sameNetworkIp(this@MainActivity) },
                        startHotspot = ::startHotspot,
                        locationOff = { Hotspot.locationNeeded(this@MainActivity) },
                        openLocationSettings = ::openLocationSettings,
                        close = { AppSender.stop(this@MainActivity); Hotspot.stop(this@MainActivity); sendOpen = false },
                    )
                )
                if (pinSetup) PinSetupScreen(
                    onDone = { pin ->
                        scope.launch {
                            withContext(Dispatchers.Default) { AppLock.setPin(this@MainActivity, pin) }
                            val first = !settings.lockOn
                            updateSettings(settings.copy(lockOn = true)); applyRecentsPrivacy()
                            AppLock.touch(this@MainActivity)
                            pinSetup = false
                            toast(if (first) "App lock is on" else "PIN changed")
                        }
                    },
                    onCancel = { pinSetup = false },
                )
                editing?.let { p ->
                    BackHandler { editing = null; setEditorMode(null) }
                    LayoutEditorScreen(
                        controls, p, selectedPart, { selectedPart = it }, ::updateControls,
                        onDone = { editing = null; setEditorMode(null) },
                    )
                }
            }

            details?.let { d ->
                val live = state.games.firstOrNull { it.key == d.key } ?: d
                GameDetailsSheet(live, { details = null }, libActions, placesMap[live.key] ?: 0L)
            }
            deleteOriginal?.let { (g, r) ->
                AlertDialog(
                    onDismissRequest = { },
                    containerColor = Pal.Deep,
                    title = { Text("Shrunk and checked") },
                    text = { Text("${g.displayTitle} went from ${formatSize(r.oldSize)} to ${formatSize(r.newSize)}, and the new copy matches the original exactly. Delete the original ISO to free the space?") },
                    confirmButton = {
                        TextButton({
                            deleteOriginal = null
                            scope.launch {
                                val gone = withContext(Dispatchers.IO) { CsoConverter.deleteOriginal(this@MainActivity, g) }
                                scan()
                                kotlinx.coroutines.delay(1500)
                                val newKey = Library.keyFor(r.uri.toString())
                                library.carryOver(g.key, newKey)
                                settingsFor = null
                                toast(if (gone) "Original deleted — the CSO is in your library" else "Couldn't delete the original")
                            }
                        }) { Text("Delete original") }
                    },
                    dismissButton = { TextButton({ deleteOriginal = null; scan(); toast("Kept both files") }) { Text("Keep both") } }
                )
            }
            notice?.let { n ->
                LaunchedEffect(n) { kotlinx.coroutines.delay(2600); if (notice == n) notice = null }
                Box(Modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.TopCenter) {
                    Text(n, color = Pal.Text, modifier = Modifier.padding(top = 12.dp).glass(RoundedCornerShape(50), strong = true).padding(horizontal = 18.dp, vertical = 10.dp))
                }
            }
            if (locked && !opening) LockScreen(remember { lockActions() })
            switchTo?.let { (game, openTitle) ->
                AlertDialog(
                    onDismissRequest = { switchTo = null },
                    containerColor = Pal.Deep,
                    title = { Text("Close $openTitle?") },
                    text = { Text("$openTitle is still open. Close it and start ${game.displayTitle}? Anything not saved in the game will be lost.") },
                    confirmButton = {
                        TextButton({ switchTo = null; RunningGame.stop(this@MainActivity); launch(game) }) { Text("Close and start") }
                    },
                    dismissButton = { TextButton({ switchTo = null }) { Text("Cancel") } }
                )
            }
        }
    }
}
