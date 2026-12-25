package uk.jj.psppro.emu

import uk.jj.psppro.controls.PadSink
import uk.jj.psppro.engine.EngineBridge

/**
 * Merges the on-screen controller and physical controllers, so pressing a button on one never
 * releases the same button held on the other.
 */
class InputHub(
    private val onAction: (action: Int, pressed: Boolean) -> Unit,
    private val onPressed: () -> Unit,
) {
    private val masks = IntArray(2)
    private var sent = 0
    @Volatile var enabled = true

    private fun send() {
        val m = if (enabled) masks[0] or masks[1] else 0
        if (m != sent) {
            try { EngineBridge.setButtons(m and sent.inv(), sent and m.inv()) } catch (_: Throwable) { }
            sent = m
        }
    }

    private inner class Source(private val i: Int, private val feedback: Boolean) : PadSink {
        override fun buttons(down: Int, up: Int) {
            synchronized(this@InputHub) {
                masks[i] = (masks[i] or down) and up.inv()
                send()
            }
        }
        override fun analog(x: Float, y: Float) {
            if (!enabled) return
            try { EngineBridge.setAnalog(x, y) } catch (_: Throwable) { }
        }
        override fun action(action: Int, pressed: Boolean) = onAction(action, pressed)
        override fun pressedFeedback() { if (feedback) onPressed() }
    }

    val touch: PadSink = Source(0, feedback = true)
    val pad: PadSink = Source(1, feedback = false)

    /** Lets go of everything (used when the menu opens). */
    fun releaseAll() = synchronized(this) {
        masks[0] = 0; masks[1] = 0
        send()
        try { EngineBridge.setAnalog(0f, 0f) } catch (_: Throwable) { }
    }
}
