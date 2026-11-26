package uk.jj.psppro.engine

import android.content.Context
import uk.jj.psppro.controls.ControlsConfig
import uk.jj.psppro.data.AppSettings
import uk.jj.psppro.data.GameOptions
import uk.jj.psppro.net.Link
import java.io.File

/**
 * Prepares the engine before a game starts: where saves live, and the settings PSPPro controls.
 * Settings that would reach the internet are always forced off here.
 */
object EngineConfig {
    fun memstick(context: Context): File =
        File(context.getExternalFilesDir(null) ?: context.filesDir, "memstick").apply { mkdirs() }

    fun iniFile(context: Context) = File(memstick(context), "PSP/SYSTEM/ppsspp.ini")

    fun prepare(context: Context, controls: ControlsConfig, options: GameOptions, app: AppSettings, link: Link? = null) {
        val ms = memstick(context)
        File(ms, "PSP/SYSTEM").mkdirs()
        File(ms, "PSP/SAVEDATA").mkdirs()
        File(ms, "PSP/PPSSPP_STATE").mkdirs()
        // Tell the engine where its memory stick is, so it never asks.
        File(context.filesDir, "memstick_dir.txt").writeText(ms.absolutePath)

        val ini = IniFile(iniFile(context))
        // Private by design: nothing that phones home.
        ini.set("General", "FirstRun", "False")
        ini.set("General", "CheckForNewVersion", "False")
        ini.set("General", "DiscordRichPresence", "False")
        ini.set("General", "RemoteShareOnStartup", "False")
        ini.set("General", "RemoteDebuggerOnStartup", "False")
        ini.set("General", "AutoLoadSaveState", "0")
        ini.set("Achievements", "AchievementsEnable", "False")
        // Two-phone play: the PSP's wireless is switched on only for a game started with a friend,
        // and then only ever talks to the other phone (the network guard refuses anything else).
        ini.set("Network", "EnableWlan", if (link != null) "True" else "False")
        ini.set("Network", "EnableAdhocServer", if (link?.host == true) "True" else "False")
        ini.set("Network", "proAdhocServer", link?.serverIp ?: "127.0.0.1")
        ini.set("Network", "AdhocServerRelayMode", "2")
        ini.set("Network", "AdhocServerListUrl", "")
        ini.set("Network", "PrimaryDNSServer", "127.0.0.1")
        ini.set("Network", "EnableUPnP", "False")
        ini.set("Network", "InfrastructureAutoDNS", "False")
        ini.set("Network", "EnableNetworkChat", "False")
        ini.set("Network", "ForcedFirstConnect", "False")
        ini.set("SystemParam", "NickName", app.nickname)
        // Each phone needs its own made-up wireless address, kept for good once made.
        val mac = ini.get("SystemParam", "MacAddress").orEmpty()
        if (!Link.validMac(mac)) ini.set("SystemParam", "MacAddress", Link.randomMac())
        // PSPPro draws its own controller; the engine's is never shown.
        ini.set("Control", "ShowTouchControls", "False")
        ini.set("General", "ScreenRotation", when (controls.orientation) {
            ControlsConfig.ORIENT_LANDSCAPE -> "5"
            ControlsConfig.ORIENT_PORTRAIT -> "2"
            else -> "0"
        })
        ini.set("General", "PauseOnLostFocus", "False")
        // Upright: the game sits near the top with the controller underneath.
        val dm = context.resources.displayMetrics
        val shortSide = minOf(dm.widthPixels, dm.heightPixels).toFloat()
        val longSide = maxOf(dm.widthPixels, dm.heightPixels).toFloat()
        val gameH = shortSide * 272f / 480f
        val offsetY = ((longSide * 0.06f + gameH / 2f) / longSide).coerceIn(0.1f, 0.5f)
        ini.set("DisplayLayout.Portrait", "DisplayOffsetX", "0.500000")
        ini.set("DisplayLayout.Portrait", "DisplayOffsetY", String.format(java.util.Locale.US, "%.6f", offsetY))
        ini.set("DisplayLayout.Portrait", "DisplayScale", "1.000000")
        ini.set("DisplayLayout.Portrait", "DisplayStretch", "False")
        // This game's picture settings.
        ini.set("Graphics", "InternalResolution", options.resolution.toString())
        ini.set("Graphics", "TexScalingLevel", options.texScale.toString())
        ini.set("Graphics", "TexScalingType", "0")
        ini.set("Graphics", "AnisotropyLevel", options.aniso.toString())
        ini.set("Graphics", "FrameSkip", options.frameSkip.toString())
        ini.set("Graphics", "AutoFrameSkip", if (options.autoSkip) "True" else "False")
        ini.set("Graphics", "GraphicsBackend", if (options.vulkan) "3 (VULKAN)" else "0 (OPENGL)")
        ini.set("Graphics", "iShowStatusFlags", if (options.showFps) "2" else "0")
        ini.set("PostShaderList", "PostShader1", options.filter.ifBlank { "Off" })
        // Save states: 10 slots for the player plus one for the automatic save on quit.
        ini.set("General", "SaveStateSlotCount", "11")
        ini.set("General", "EnableStateUndo", "True")
        ini.set("General", "RewindSnapshotInterval", if (app.rewind) "1" else "0")
        ini.set("General", "EnableCheats", if (options.cheats) "True" else "False")
        ini.save()
    }
}
