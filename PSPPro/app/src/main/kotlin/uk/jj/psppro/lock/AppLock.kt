package uk.jj.psppro.lock

import android.app.Activity
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import org.json.JSONObject
import uk.jj.psppro.data.AppSettings
import uk.jj.psppro.data.AtomicFiles
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Optional app lock: a PIN (kept only as a salted, slowed-down fingerprint of the digits, never
 * the digits themselves) and the phone's fingerprint or face unlock. Both the library and the
 * game screen (which run separately) share one "last seen" time, so moving between them never
 * locks, but leaving PSPPro for longer than the chosen time does.
 */
object AppLock {
    const val MIN_PIN = 4
    const val MAX_PIN = 8
    private const val ITERATIONS = 60_000
    private const val GRACE_MS = 3_000L
    private const val FREE_TRIES = 5

    sealed interface Check {
        data object Ok : Check
        data class Wrong(val triesLeft: Int) : Check
        data class Wait(val seconds: Int) : Check
    }

    private fun file(c: Context) = File(c.noBackupFilesDir, "lock.json")
    private fun seenFile(c: Context) = File(c.noBackupFilesDir, "lock.seen")

    private fun read(c: Context): JSONObject? = try { JSONObject(file(c).readText()) } catch (_: Exception) { null }

    fun hasPin(c: Context) = read(c)?.optString("hash").orEmpty().isNotEmpty()

    fun pinLength(c: Context) = read(c)?.optInt("len", 0) ?: 0

    /** Must not be called on the main thread (the slowing-down takes a moment by design). */
    fun setPin(c: Context, pin: String) {
        require(pin.length in MIN_PIN..MAX_PIN && pin.all { it.isDigit() })
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val o = JSONObject()
            .put("salt", hex(salt))
            .put("hash", hex(derive(pin, salt, ITERATIONS)))
            .put("iter", ITERATIONS)
            .put("len", pin.length)
            .put("fails", 0)
            .put("until", 0L)
        AtomicFiles.writeText(file(c), o.toString())
    }

    fun clear(c: Context) {
        file(c).delete()
    }

    /** Seconds left before another try is allowed (after too many wrong PINs). */
    fun waitSeconds(c: Context): Int {
        val until = read(c)?.optLong("until") ?: 0L
        val left = until - System.currentTimeMillis()
        return if (left > 0) ((left + 999) / 1000).toInt() else 0
    }

    /** Must not be called on the main thread. */
    fun check(c: Context, pin: String): Check {
        val o = read(c) ?: return Check.Ok
        waitSeconds(c).let { if (it > 0) return Check.Wait(it) }
        val salt = unhex(o.optString("salt"))
        val want = unhex(o.optString("hash"))
        val got = derive(pin, salt, o.optInt("iter", ITERATIONS))
        if (MessageDigest.isEqual(want, got)) {
            o.put("fails", 0).put("until", 0L)
            AtomicFiles.writeText(file(c), o.toString())
            return Check.Ok
        }
        val fails = o.optInt("fails") + 1
        o.put("fails", fails)
        val result: Check = if (fails >= FREE_TRIES) {
            // 30 s, then 1 min, 2, 4… up to 30 min between tries.
            val secs = (30L shl (fails - FREE_TRIES).coerceAtMost(6)).coerceAtMost(1800L)
            o.put("until", System.currentTimeMillis() + secs * 1000)
            Check.Wait(secs.toInt())
        } else Check.Wrong(FREE_TRIES - fails)
        AtomicFiles.writeText(file(c), o.toString())
        return result
    }

    fun enabled(c: Context, s: AppSettings = AppSettings.load(c)) = s.lockOn && hasPin(c)

    /** Marks PSPPro as in use right now. */
    fun touch(c: Context) {
        val f = seenFile(c)
        try {
            if (!f.exists()) f.createNewFile()
            f.setLastModified(System.currentTimeMillis())
        } catch (_: Exception) { }
    }

    fun lastSeen(c: Context): Long = seenFile(c).let { if (it.exists()) it.lastModified() else 0L }

    /** Whether to ask for the PIN now. [coldOpen]: PSPPro has just been opened afresh. */
    fun shouldLock(c: Context, s: AppSettings, coldOpen: Boolean, now: Long = System.currentTimeMillis()): Boolean {
        if (!enabled(c, s)) return false
        if (coldOpen) return true
        return away(lastSeen(c), now, s.lockAfterSecs)
    }

    /** Pure rule, kept separate so it can be tested: away for longer than allowed? */
    fun away(lastSeen: Long, now: Long, lockAfterSecs: Int): Boolean {
        if (lastSeen <= 0L) return true
        val allowed = maxOf(lockAfterSecs * 1000L, GRACE_MS)
        return now - lastSeen > allowed || now < lastSeen - 60_000L // clock moved back a lot: be safe
    }

    // ---- Fingerprint / face ---------------------------------------------------------------

    @Suppress("DEPRECATION")
    fun biometricReady(c: Context): Boolean {
        val bm = c.getSystemService(BiometricManager::class.java) ?: return false
        return if (Build.VERSION.SDK_INT >= 30) {
            bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS
        } else bm.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
    }

    /** Shows Android's own fingerprint / face prompt. Calls [onOk] only on success. */
    fun askBiometric(activity: Activity, onOk: () -> Unit): CancellationSignal? {
        if (!biometricReady(activity)) return null
        val exec = activity.mainExecutor
        val b = BiometricPrompt.Builder(activity)
            .setTitle("Unlock PSPPro")
            .setSubtitle("Use your fingerprint or face")
        if (Build.VERSION.SDK_INT >= 30) b.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
        b.setNegativeButton("Use PIN", exec) { _, _ -> }
        val cancel = CancellationSignal()
        try {
            b.build().authenticate(cancel, exec, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) = onOk()
            })
        } catch (_: Exception) { return null }
        return cancel
    }

    // ---- helpers ----------------------------------------------------------------------------

    private fun derive(pin: String, salt: ByteArray, iter: Int): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, iter, 256)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded } finally { spec.clearPassword() }
    }

    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
    private fun unhex(s: String) = ByteArray(s.length / 2) { i -> s.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
}
