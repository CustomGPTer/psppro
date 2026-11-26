package uk.jj.psppro.data

import android.content.Context
import uk.jj.psppro.engine.EngineConfig
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** One save-state slot on the memory stick (PSP/PPSSPP_STATE/<prefix>_<slot>.ppst + .jpg picture). */
data class StateSlot(val slot: Int, val file: File, val picture: File, val modified: Long) {
    val exists get() = file.exists()
}

object SaveStates {
    const val SLOTS = 10
    const val AUTO_SLOT = 10

    fun dir(c: Context) = File(EngineConfig.memstick(c), "PSP/PPSSPP_STATE")

    fun slot(c: Context, prefix: String, slot: Int): StateSlot {
        val f = File(dir(c), "${prefix}_$slot.ppst")
        return StateSlot(slot, f, File(dir(c), "${prefix}_$slot.jpg"), if (f.exists()) f.lastModified() else 0L)
    }

    fun all(c: Context, prefix: String) = (0 until SLOTS).map { slot(c, prefix, it) }

    /** The automatic save made when a game is quit, found by disc ID (any game version). */
    fun autoSaveFor(c: Context, discId: String): StateSlot? {
        if (discId.isBlank()) return null
        val files = dir(c).listFiles { f -> f.name.startsWith(discId) && f.name.endsWith("_$AUTO_SLOT.ppst") } ?: return null
        val f = files.maxByOrNull { it.lastModified() } ?: return null
        return StateSlot(AUTO_SLOT, f, File(f.path.removeSuffix(".ppst") + ".jpg"), f.lastModified())
    }

    fun delete(s: StateSlot) {
        s.file.delete(); s.picture.delete()
        File(s.file.path + ".undo").delete()
    }

    /** All save-state files for a disc ID (any slot). */
    fun filesFor(c: Context, discId: String): List<File> =
        dir(c).listFiles { f -> discId.isNotBlank() && f.name.startsWith(discId) }?.toList().orEmpty()
}

/** A game's own save (PSP/SAVEDATA/<folder>), as made by the game itself. */
data class PspSave(
    val folder: File,
    val gameId: String,
    val title: String,
    val saveTitle: String,
    val detail: String,
    val icon: File?,
    val sizeBytes: Long,
    val modified: Long,
)

object PspSaves {
    fun dir(c: Context) = File(EngineConfig.memstick(c), "PSP/SAVEDATA")

    fun all(c: Context): List<PspSave> = dir(c).listFiles { f -> f.isDirectory }?.mapNotNull { read(it) }
        ?.sortedByDescending { it.modified }.orEmpty()

    fun read(folder: File): PspSave? {
        val sfo = File(folder, "PARAM.SFO")
        val params = if (sfo.exists()) ParamSfo.parse(sfo.readBytes()) else emptyMap()
        val files = folder.walkTopDown().filter { it.isFile }.toList()
        if (files.isEmpty()) return null
        return PspSave(
            folder = folder,
            gameId = folder.name.take(9),
            title = params["TITLE"].orEmpty().trim(),
            saveTitle = params["SAVEDATA_TITLE"].orEmpty().trim(),
            detail = params["SAVEDATA_DETAIL"].orEmpty().trim(),
            icon = File(folder, "ICON0.PNG").takeIf { it.exists() },
            sizeBytes = files.sumOf { it.length() },
            modified = files.maxOf { it.lastModified() },
        )
    }
}

/** Reads the PSP's PARAM.SFO key/value format. */
object ParamSfo {
    fun parse(data: ByteArray): Map<String, String> {
        if (data.size < 20) return emptyMap()
        val b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        if (b.getInt(0) != 0x46535000) return emptyMap()
        val keyTable = b.getInt(8)
        val dataTable = b.getInt(12)
        val count = b.getInt(16)
        val out = HashMap<String, String>()
        for (i in 0 until count.coerceAtMost(256)) {
            val e = 20 + i * 16
            if (e + 16 > data.size) break
            val keyOff = b.getShort(e).toInt() and 0xFFFF
            val fmt = b.getShort(e + 2).toInt() and 0xFFFF
            val len = b.getInt(e + 4)
            val dataOff = b.getInt(e + 12)
            val key = cString(data, keyTable + keyOff, 64)
            val start = dataTable + dataOff
            if (start < 0 || start >= data.size) continue
            out[key] = if (fmt == 0x0404) b.getInt(start).toString()
            else String(data, start, len.coerceAtMost(data.size - start).coerceAtLeast(0), Charsets.UTF_8).trimEnd('\u0000')
        }
        return out
    }

    private fun cString(d: ByteArray, off: Int, max: Int): String {
        var end = off
        while (end < d.size && end - off < max && d[end] != 0.toByte()) end++
        return if (off in d.indices) String(d, off, end - off, Charsets.US_ASCII) else ""
    }
}
