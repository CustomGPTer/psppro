package uk.jj.psppro.controls

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import kotlin.math.abs

/** Vibration on button presses, at the strength the user chose. */
class Haptics(context: Context, private val level: () -> Int) {
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION") context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    fun tap() {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        val effect = when (level()) {
            ControlsConfig.HAPTIC_LIGHT -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
            ControlsConfig.HAPTIC_MEDIUM -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
            ControlsConfig.HAPTIC_STRONG -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
            else -> return
        }
        try { v.vibrate(effect) } catch (_: Throwable) { }
    }
}

/**
 * Bluetooth and USB game controllers. Buttons go through the user's own mapping; the left stick
 * drives the PSP stick and the hat/D-pad drives the D-pad. Returns true when an event was used.
 */
class PadInput(private val config: () -> ControlsConfig, private val sink: PadSink) {
    private var keyMask = 0
    private var hatMask = 0
    private var triggerMask = 0
    private var lastSent = 0
    /** What is holding each menu/speed/rewind action now (a key, or a trigger axis). Many pads report one trigger pull both ways. */
    private val actionSources = HashMap<Int, MutableSet<String>>()

    private fun actionInput(bit: Int, source: String, down: Boolean) {
        val held = actionSources.getOrPut(bit) { HashSet() }
        val was = held.isNotEmpty()
        if (down) held.add(source) else held.remove(source)
        val now = held.isNotEmpty()
        if (now != was) sink.action(bit, now)
    }

    var onControllerUsed: () -> Unit = {}

    fun isPad(e: KeyEvent): Boolean {
        val src = e.source
        if (src and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD) return true
        if (src and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK) return true
        // D-pad keys from a controller (not the phone's own keys).
        return src and InputDevice.SOURCE_DPAD == InputDevice.SOURCE_DPAD && e.device?.isVirtual == false && KeyEvent.isGamepadButton(e.keyCode).not() &&
            e.keyCode in listOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_CENTER)
    }

    fun onKey(e: KeyEvent): Boolean {
        if (!isPad(e)) return false
        if (e.action != KeyEvent.ACTION_DOWN && e.action != KeyEvent.ACTION_UP) return true
        val down = e.action == KeyEvent.ACTION_DOWN
        if (down && e.repeatCount > 0) return true
        var used = false
        for ((bit, codes) in config().padMap) {
            if (e.keyCode !in codes) continue
            used = true
            if (bit >= Psp.ACTION_MENU) {
                actionInput(bit, "key${e.keyCode}", down)
            } else {
                keyMask = if (down) keyMask or bit else keyMask and bit.inv()
            }
        }
        if (used) { onControllerUsed(); flush() }
        return true  // Never let controller keys reach the engine's own mapping or the system.
    }

    fun onMotion(e: MotionEvent): Boolean {
        val src = e.source
        if (src and InputDevice.SOURCE_JOYSTICK != InputDevice.SOURCE_JOYSTICK && src and InputDevice.SOURCE_GAMEPAD != InputDevice.SOURCE_GAMEPAD) return false
        if (e.action != MotionEvent.ACTION_MOVE) return true
        val dev = e.device
        val x = centred(e, dev, MotionEvent.AXIS_X)
        val y = centred(e, dev, MotionEvent.AXIS_Y)
        sink.analog(x, -y)
        val hx = e.getAxisValue(MotionEvent.AXIS_HAT_X)
        val hy = e.getAxisValue(MotionEvent.AXIS_HAT_Y)
        var h = 0
        if (hx < -0.5f) h = h or Psp.LEFT
        if (hx > 0.5f) h = h or Psp.RIGHT
        if (hy < -0.5f) h = h or Psp.UP
        if (hy > 0.5f) h = h or Psp.DOWN
        hatMask = h
        // Analogue triggers act like the L2/R2 buttons so they can be mapped.
        val lt = maxOf(e.getAxisValue(MotionEvent.AXIS_LTRIGGER), e.getAxisValue(MotionEvent.AXIS_BRAKE))
        val rt = maxOf(e.getAxisValue(MotionEvent.AXIS_RTRIGGER), e.getAxisValue(MotionEvent.AXIS_GAS))
        triggerAs(KeyEvent.KEYCODE_BUTTON_L2, lt > 0.5f)
        triggerAs(KeyEvent.KEYCODE_BUTTON_R2, rt > 0.5f)
        if (abs(x) > 0.2f || abs(y) > 0.2f || h != 0 || lt > 0.5f || rt > 0.5f) onControllerUsed()
        flush()
        return true
    }

    private val triggerState = HashMap<Int, Boolean>()

    private fun triggerAs(code: Int, on: Boolean) {
        if (triggerState[code] == on) return
        triggerState[code] = on
        var m = 0
        for ((bit, codes) in config().padMap) {
            if (code !in codes) continue
            if (bit >= Psp.ACTION_MENU) actionInput(bit, "axis$code", on) else m = m or bit
        }
        triggerMask = if (on) triggerMask or m else triggerMask and m.inv()
    }

    private fun centred(e: MotionEvent, dev: InputDevice?, axis: Int): Float {
        val v = e.getAxisValue(axis)
        val flat = dev?.getMotionRange(axis, e.source)?.flat ?: 0.1f
        return if (abs(v) <= maxOf(flat, 0.12f)) 0f else v.coerceIn(-1f, 1f)
    }

    private fun flush() {
        val mask = keyMask or hatMask or triggerMask
        if (mask != lastSent) {
            sink.buttons(mask and lastSent.inv(), lastSent and mask.inv())
            lastSent = mask
        }
    }

    fun releaseAll() {
        if (lastSent != 0) sink.buttons(0, lastSent)
        keyMask = 0; hatMask = 0; triggerMask = 0; lastSent = 0
        sink.analog(0f, 0f)
        for ((bit, held) in actionSources) if (held.isNotEmpty()) sink.action(bit, false)
        actionSources.clear(); triggerState.clear()
    }

    companion object {
        fun connectedControllers(): List<String> = InputDevice.getDeviceIds().toList().mapNotNull { id: Int ->
            val d = InputDevice.getDevice(id) ?: return@mapNotNull null
            val s = d.sources
            if (!d.isVirtual && (s and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD || s and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK)) d.name else null
        }.distinct()
    }
}
