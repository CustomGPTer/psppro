package uk.jj.psppro.data

import android.content.Context
import org.json.JSONObject
import java.io.File

/** Picture settings and cheats for one game. Kept per game, so every game can look its best. */
data class GameOptions(
    val preset: String = PRESET_BALANCED,
    val resolution: Int = 2,      // 1x..5x the PSP's 480x272
    val texScale: Int = 1,        // 1 off, 2..4 = 2x..4x
    val aniso: Int = 2,           // 0 off, 1 2x, 2 4x, 3 8x, 4 16x
    val frameSkip: Int = 0,       // 0 off, 1, 2
    val autoSkip: Boolean = false,
    val filter: String = "",      // engine shader name, "" = none
    val showFps: Boolean = false,
    val vulkan: Boolean = true,
    val cheats: Boolean = false,
) {
    fun toJson() = JSONObject().apply {
        put("preset", preset); put("resolution", resolution); put("texScale", texScale); put("aniso", aniso)
        put("frameSkip", frameSkip); put("autoSkip", autoSkip); put("filter", filter); put("showFps", showFps)
        put("vulkan", vulkan); put("cheats", cheats)
    }

    fun withPreset(p: String): GameOptions = when (p) {
        PRESET_BATTERY -> copy(preset = p, resolution = 1, texScale = 1, aniso = 0, frameSkip = 0, autoSkip = true)
        PRESET_MAX -> copy(preset = p, resolution = 4, texScale = 3, aniso = 4, frameSkip = 0, autoSkip = false)
        PRESET_BALANCED -> copy(preset = p, resolution = 2, texScale = 1, aniso = 2, frameSkip = 0, autoSkip = false)
        else -> copy(preset = PRESET_CUSTOM)
    }

    companion object {
        const val PRESET_BATTERY = "battery"
        const val PRESET_BALANCED = "balanced"
        const val PRESET_MAX = "max"
        const val PRESET_CUSTOM = "custom"

        /** Screen filters offered (engine shader id to friendly name). */
        val filters = listOf(
            "" to "None",
            "Sharpen" to "Sharp",
            "FXAA" to "Smooth",
            "PSPProLCD" to "LCD grid",
            "CRT" to "CRT",
            "Natural" to "Natural colour",
            "PSPColor" to "PSP screen colour",
        )

        private fun file(c: Context, key: String) = File(File(c.filesDir, "games").apply { mkdirs() }, "$key.json")

        fun load(c: Context, key: String): GameOptions = try {
            val o = JSONObject(file(c, key).readText())
            GameOptions(
                preset = o.optString("preset", PRESET_BALANCED), resolution = o.optInt("resolution", 2),
                texScale = o.optInt("texScale", 1), aniso = o.optInt("aniso", 2), frameSkip = o.optInt("frameSkip", 0),
                autoSkip = o.optBoolean("autoSkip", false), filter = o.optString("filter", ""), showFps = o.optBoolean("showFps", false),
                vulkan = o.optBoolean("vulkan", true), cheats = o.optBoolean("cheats", false),
            )
        } catch (_: Exception) { GameOptions() }

        fun save(c: Context, key: String, o: GameOptions) = AtomicFiles.writeText(file(c, key), o.toJson().toString())
    }
}
