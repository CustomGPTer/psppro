package uk.jj.psppro.engine

import android.app.Activity

/** Game details read by the engine straight from the game file. */
class GameDetails(
    val title: String,
    val discId: String,
    val region: Int,
    val fileType: Int,
    val icon: ByteArray?,
    val background: ByteArray?,
    val sound: ByteArray?,
    val sizeOnDisk: Long,
)

/** Calls into the PSPPro native bridge (android/jni/psppro_bridge.cpp). */
object EngineBridge {
    @Volatile private var loaded = false

    fun ensureLoaded(): Boolean {
        if (loaded) return true
        return try {
            System.loadLibrary("ppsspp_jni"); loaded = true; true
        } catch (_: Throwable) { false }
    }

    @JvmStatic private external fun queryGame(activity: Activity, path: String, wantSound: Boolean): Array<Any?>
    @JvmStatic external fun blockedNetworkAttempts(): Int

    // Game screen (only valid in the game process, where the engine is running).
    @JvmStatic external fun setButtons(down: Int, up: Int)
    @JvmStatic external fun setAnalog(x: Float, y: Float)
    @JvmStatic external fun pauseGame()
    @JvmStatic external fun resumeGame()
    /** 0 starting, 1 running, 2 paused, 3 failed to start. */
    @JvmStatic external fun gameState(): Int
    @JvmStatic external fun bootError(): String

    // Save states, speed, graphics, cheats.
    @JvmStatic external fun statePrefix(): String
    @JvmStatic external fun saveSlot(slot: Int): Int
    @JvmStatic external fun loadSlot(slot: Int): Int
    @JvmStatic external fun undoLoad(): Int
    @JvmStatic external fun hasUndoLoad(): Boolean
    /** 0 still working, 1 done, 2 failed. */
    @JvmStatic external fun opResult(seq: Int): Int
    @JvmStatic external fun setFastForward(on: Boolean)
    @JvmStatic external fun rewind(): Int
    @JvmStatic external fun applyGraphics(resolution: Int, texScale: Int, aniso: Int, frameSkip: Int, autoSkip: Boolean, shader: String, showFps: Boolean)
    @JvmStatic external fun setCheats(on: Boolean)
    @JvmStatic private external fun decodeTune(data: ByteArray): ShortArray?

    // Two-phone play.
    @JvmStatic external fun linkActive(): Boolean
    @JvmStatic external fun hostPlayers(): Int

    /** A game's preview tune as 16-bit stereo, with its sample rate. */
    fun tune(data: ByteArray): Pair<Int, ShortArray>? {
        if (!ensureLoaded()) return null
        val raw = try { decodeTune(data) } catch (_: Throwable) { null } ?: return null
        if (raw.size < 2) return null
        return (raw[0].toInt() * 10) to raw.copyOfRange(1, raw.size)
    }

    /** Waits (off the main thread) for a save-state job to finish. */
    suspend fun await(seq: Int, timeoutMs: Long = 15_000): Boolean {
        if (seq < 0) return false
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            when (opResult(seq)) { 1 -> return true; 2 -> return false }
            kotlinx.coroutines.delay(40)
        }
        return false
    }

    /** Must not be called on the main thread: big CHD files can take a moment. */
    fun details(activity: Activity, path: String): GameDetails? {
        if (!ensureLoaded()) return null
        val r = try { queryGame(activity, path, true) } catch (_: Throwable) { return null }
        return GameDetails(
            title = (r[0] as? String).orEmpty().trim(),
            discId = (r[1] as? String).orEmpty().trim(),
            region = (r[2] as? Int) ?: 7,
            fileType = (r[3] as? Int) ?: 0,
            icon = r[4] as? ByteArray,
            background = r[5] as? ByteArray,
            sound = r[6] as? ByteArray,
            sizeOnDisk = (r[7] as? Long) ?: 0L,
        )
    }
}
