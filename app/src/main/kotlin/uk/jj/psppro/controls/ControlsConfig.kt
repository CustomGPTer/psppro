package uk.jj.psppro.controls

import android.content.Context
import android.view.KeyEvent
import org.json.JSONArray
import org.json.JSONObject
import uk.jj.psppro.data.AtomicFiles
import java.io.File

/** PSP button bits, as the engine expects them (Core/HLE/sceCtrl.h). */
object Psp {
    const val SELECT = 0x0001
    const val START = 0x0008
    const val UP = 0x0010
    const val RIGHT = 0x0020
    const val DOWN = 0x0040
    const val LEFT = 0x0080
    const val L = 0x0100
    const val R = 0x0200
    const val TRIANGLE = 0x1000
    const val CIRCLE = 0x2000
    const val CROSS = 0x4000
    const val SQUARE = 0x8000

    /** Extra actions that are not PSP buttons. */
    const val ACTION_MENU = 0x100000
    const val ACTION_FAST = 0x200000
    const val ACTION_REWIND = 0x400000

    val mappable = listOf(
        CROSS to "Cross", CIRCLE to "Circle", SQUARE to "Square", TRIANGLE to "Triangle",
        UP to "Up", DOWN to "Down", LEFT to "Left", RIGHT to "Right",
        L to "L", R to "R", START to "Start", SELECT to "Select",
        ACTION_MENU to "Open menu", ACTION_FAST to "Fast forward (hold)", ACTION_REWIND to "Rewind (hold)",
    )
}

/** On-screen control pieces. */
enum class Part(val label: String) {
    DPAD("D-pad"), STICK("Stick"), FACE("Buttons"), L("L"), R("R"), SELECT("Select"), START("Start"), MENU("Menu"), FAST("Fast forward"), REWIND("Rewind")
}

data class Placement(val x: Float, val y: Float, val scale: Float = 1f, val visible: Boolean = true) {
    fun toJson() = JSONObject().put("x", x.toDouble()).put("y", y.toDouble()).put("s", scale.toDouble()).put("v", visible)
    companion object {
        fun fromJson(o: JSONObject) = Placement(o.optDouble("x").toFloat(), o.optDouble("y").toFloat(), o.optDouble("s", 1.0).toFloat(), o.optBoolean("v", true))
    }
}

object Layouts {
    val landscape: Map<Part, Placement> = mapOf(
        Part.L to Placement(0.075f, 0.13f),
        Part.R to Placement(0.925f, 0.13f),
        Part.DPAD to Placement(0.115f, 0.50f),
        Part.STICK to Placement(0.205f, 0.80f),
        Part.FACE to Placement(0.885f, 0.56f),
        Part.SELECT to Placement(0.43f, 0.93f),
        Part.START to Placement(0.57f, 0.93f),
        Part.MENU to Placement(0.5f, 0.07f),
        Part.FAST to Placement(0.635f, 0.07f),
        Part.REWIND to Placement(0.365f, 0.07f),
    )
    val portrait: Map<Part, Placement> = mapOf(
        Part.L to Placement(0.13f, 0.375f),
        Part.R to Placement(0.87f, 0.375f),
        Part.MENU to Placement(0.5f, 0.375f),
        Part.DPAD to Placement(0.24f, 0.565f),
        Part.FACE to Placement(0.76f, 0.57f),
        Part.STICK to Placement(0.27f, 0.795f),
        Part.SELECT to Placement(0.40f, 0.935f),
        Part.START to Placement(0.60f, 0.935f),
        Part.FAST to Placement(0.65f, 0.375f),
        Part.REWIND to Placement(0.35f, 0.375f),
    )
}

/** Everything about how the game is controlled. Shared by the library and the game screen. */
data class ControlsConfig(
    val skin: String = Skins.CLASSIC.id,
    val customColour: Int = 0xFF3D8BFF.toInt(),
    val opacity: Float = 0.85f,
    val size: Float = 1f,
    val floatingStick: Boolean = false,
    val haptics: Int = HAPTIC_LIGHT,
    val orientation: Int = ORIENT_AUTO,
    val hideWithController: Boolean = true,
    val landscape: Map<Part, Placement> = Layouts.landscape,
    val portrait: Map<Part, Placement> = Layouts.portrait,
    /** PSP button bit -> Android key codes that press it. */
    val padMap: Map<Int, List<Int>> = DEFAULT_PAD,
) {
    fun layout(portraitMode: Boolean) = if (portraitMode) portrait else landscape

    fun withLayout(portraitMode: Boolean, layout: Map<Part, Placement>) =
        if (portraitMode) copy(portrait = layout) else copy(landscape = layout)

    fun toJson(): JSONObject = JSONObject().apply {
        put("skin", skin); put("customColour", customColour); put("opacity", opacity.toDouble()); put("size", size.toDouble())
        put("floatingStick", floatingStick); put("haptics", haptics); put("orientation", orientation)
        put("hideWithController", hideWithController)
        put("landscape", JSONObject().apply { landscape.forEach { (k, v) -> put(k.name, v.toJson()) } })
        put("portrait", JSONObject().apply { portrait.forEach { (k, v) -> put(k.name, v.toJson()) } })
        put("padMap", JSONObject().apply { padMap.forEach { (k, v) -> put(k.toString(), JSONArray(v)) } })
    }

    companion object {
        const val HAPTIC_OFF = 0
        const val HAPTIC_LIGHT = 1
        const val HAPTIC_MEDIUM = 2
        const val HAPTIC_STRONG = 3

        const val ORIENT_AUTO = 0
        const val ORIENT_LANDSCAPE = 1
        const val ORIENT_PORTRAIT = 2

        val DEFAULT_PAD: Map<Int, List<Int>> = mapOf(
            Psp.CROSS to listOf(KeyEvent.KEYCODE_BUTTON_A),
            Psp.CIRCLE to listOf(KeyEvent.KEYCODE_BUTTON_B),
            Psp.SQUARE to listOf(KeyEvent.KEYCODE_BUTTON_X),
            Psp.TRIANGLE to listOf(KeyEvent.KEYCODE_BUTTON_Y),
            Psp.UP to listOf(KeyEvent.KEYCODE_DPAD_UP),
            Psp.DOWN to listOf(KeyEvent.KEYCODE_DPAD_DOWN),
            Psp.LEFT to listOf(KeyEvent.KEYCODE_DPAD_LEFT),
            Psp.RIGHT to listOf(KeyEvent.KEYCODE_DPAD_RIGHT),
            Psp.L to listOf(KeyEvent.KEYCODE_BUTTON_L1),
            Psp.R to listOf(KeyEvent.KEYCODE_BUTTON_R1),
            Psp.START to listOf(KeyEvent.KEYCODE_BUTTON_START),
            Psp.SELECT to listOf(KeyEvent.KEYCODE_BUTTON_SELECT),
            Psp.ACTION_MENU to listOf(KeyEvent.KEYCODE_BUTTON_MODE),
            Psp.ACTION_FAST to listOf(KeyEvent.KEYCODE_BUTTON_R2),
        )

        private fun file(c: Context) = File(c.filesDir, "controls.json")

        private fun parts(o: JSONObject?, defaults: Map<Part, Placement>): Map<Part, Placement> {
            if (o == null) return defaults
            return Part.entries.associateWith { p -> o.optJSONObject(p.name)?.let(Placement::fromJson) ?: defaults.getValue(p) }
        }

        fun load(c: Context): ControlsConfig = try {
            val o = JSONObject(file(c).readText())
            val pad = o.optJSONObject("padMap")?.let { m ->
                val out = DEFAULT_PAD.toMutableMap()
                m.keys().forEach { k ->
                    val arr = m.getJSONArray(k)
                    out[k.toInt()] = List(arr.length()) { arr.getInt(it) }
                }
                out
            } ?: DEFAULT_PAD
            ControlsConfig(
                skin = o.optString("skin", Skins.CLASSIC.id),
                customColour = o.optInt("customColour", 0xFF3D8BFF.toInt()),
                opacity = o.optDouble("opacity", 0.85).toFloat(),
                size = o.optDouble("size", 1.0).toFloat(),
                floatingStick = o.optBoolean("floatingStick", false),
                haptics = o.optInt("haptics", HAPTIC_LIGHT),
                orientation = o.optInt("orientation", ORIENT_AUTO),
                hideWithController = o.optBoolean("hideWithController", true),
                landscape = parts(o.optJSONObject("landscape"), Layouts.landscape),
                portrait = parts(o.optJSONObject("portrait"), Layouts.portrait),
                padMap = pad,
            )
        } catch (_: Exception) {
            ControlsConfig()
        }

        fun save(c: Context, cfg: ControlsConfig) = AtomicFiles.writeText(file(c), cfg.toJson().toString())

        fun keyName(code: Int): String {
            val raw = KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_")
            return when {
                raw.startsWith("BUTTON_") -> raw.removePrefix("BUTTON_").let {
                    when (it) { "MODE" -> "Home / Guide"; "START" -> "Start"; "SELECT" -> "Select"; else -> it }
                }
                raw.startsWith("DPAD_") -> "D-pad " + raw.removePrefix("DPAD_").lowercase()
                else -> raw.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }
            }
        }
    }
}
