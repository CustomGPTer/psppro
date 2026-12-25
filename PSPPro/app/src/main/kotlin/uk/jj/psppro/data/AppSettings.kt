package uk.jj.psppro.data

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * App-wide settings, kept in one small JSON file so both the library and the game screen
 * (which runs in its own process) always read the same values.
 */
data class AppSettings(
    val gamesFolder: String = "",
    val gamesFolderName: String = "",
    val libraryView: String = VIEW_WAVES,
    val accent: Int = 0,
    val openingSound: Boolean = true,
    val animatedBackground: Boolean = true,
    val previewMusic: Boolean = true,
    val rewind: Boolean = false,
    val autoSave: Boolean = true,
    // Stage 4
    val playerName: String = "",
    val lockOn: Boolean = false,
    val lockFingerprint: Boolean = true,
    val lockAfterSecs: Int = 60,
) {
    fun toJson() = JSONObject().apply {
        put("gamesFolder", gamesFolder); put("gamesFolderName", gamesFolderName)
        put("libraryView", libraryView); put("accent", accent)
        put("openingSound", openingSound); put("animatedBackground", animatedBackground)
        put("previewMusic", previewMusic); put("rewind", rewind); put("autoSave", autoSave)
        put("playerName", playerName); put("lockOn", lockOn); put("lockFingerprint", lockFingerprint); put("lockAfterSecs", lockAfterSecs)
    }

    /** The name other players see in two-phone games (3–16 letters, numbers, - or _). */
    val nickname: String get() = PlayerName.clean(playerName).ifBlank { PlayerName.DEFAULT }

    companion object {
        const val VIEW_WAVES = "waves"
        const val VIEW_GRID = "grid"

        private fun file(context: Context) = File(context.filesDir, "settings.json")

        fun load(context: Context): AppSettings = try {
            val o = JSONObject(file(context).readText())
            AppSettings(
                gamesFolder = o.optString("gamesFolder"),
                gamesFolderName = o.optString("gamesFolderName"),
                libraryView = o.optString("libraryView", VIEW_WAVES),
                accent = o.optInt("accent", 0),
                openingSound = o.optBoolean("openingSound", true),
                animatedBackground = o.optBoolean("animatedBackground", true),
                previewMusic = o.optBoolean("previewMusic", true),
                rewind = o.optBoolean("rewind", false),
                autoSave = o.optBoolean("autoSave", true),
                playerName = o.optString("playerName"),
                lockOn = o.optBoolean("lockOn", false),
                lockFingerprint = o.optBoolean("lockFingerprint", true),
                lockAfterSecs = o.optInt("lockAfterSecs", 60),
            )
        } catch (_: Exception) {
            AppSettings()
        }

        fun save(context: Context, s: AppSettings) {
            AtomicFiles.writeText(file(context), s.toJson().toString(2))
        }
    }
}

/** Writes go to a temp file first, so a file is never left half-written. */
object AtomicFiles {
    fun writeText(target: File, text: String) = writeBytes(target, text.toByteArray())

    fun writeBytes(target: File, bytes: ByteArray) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.outputStream().use { it.write(bytes); it.fd.sync() }
        if (!tmp.renameTo(target)) {
            target.delete()
            tmp.renameTo(target)
        }
    }
}

object PlayerName {
    const val DEFAULT = "PSPPro"

    /** Keeps only what the PSP allows in a name; returns "" if too short to use. */
    fun clean(raw: String): String {
        val kept = raw.trim().replace(' ', '_').filter { it.isLetterOrDigit() && it.code < 128 || it == '-' || it == '_' }.take(16)
        return if (kept.length >= 3) kept else ""
    }
}
