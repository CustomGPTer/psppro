package uk.jj.psppro.data

import java.io.File

/** One cheat from a CWCheat file. */
data class Cheat(val name: String, val enabled: Boolean, val lineIndex: Int)

/**
 * The game's cheat file (memory stick PSP/Cheats/<disc ID>.ini, CWCheat format). Nothing is downloaded:
 * the user brings their own file, and only the part for this game is kept.
 */
class CheatFile(memstick: File, discId: String) {
    private val id = discId.replace("-", "").uppercase()
    val file = File(memstick, "PSP/Cheats/$id.ini")

    fun exists() = file.exists() && list().isNotEmpty()

    fun list(): List<Cheat> {
        if (!file.exists()) return emptyList()
        return file.readLines().mapIndexedNotNull { i, l ->
            val t = l.trim()
            when {
                t.startsWith("_C1") -> Cheat(t.substring(3).trim().ifBlank { "Cheat ${i + 1}" }, true, i)
                t.startsWith("_C0") -> Cheat(t.substring(3).trim().ifBlank { "Cheat ${i + 1}" }, false, i)
                else -> null
            }
        }
    }

    fun setEnabled(cheat: Cheat, on: Boolean) {
        val lines = file.readLines().toMutableList()
        if (cheat.lineIndex !in lines.indices) return
        val l = lines[cheat.lineIndex]
        val i = l.indexOf("_C")
        if (i < 0) return
        lines[cheat.lineIndex] = l.substring(0, i) + (if (on) "_C1" else "_C0") + l.substring(i + 3)
        file.writeText(lines.joinToString("\n") + "\n")
    }

    fun delete() = file.delete()

    /**
     * Takes the text of a cheat file the user picked and keeps only this game's block.
     * Returns how many cheats were found, or 0 if the file has none for this game.
     */
    fun import(text: String): Int {
        val lines = text.replace("\r", "").lines()
        val out = StringBuilder()
        var inGame = false
        var found = 0
        var hasHeaders = false
        for (raw in lines) {
            val l = raw.trim()
            if (l.startsWith("_S")) {
                hasHeaders = true
                val gid = l.substring(2).trim().replace("-", "").uppercase()
                inGame = gid == id
                if (inGame) out.append("_S ").append(id.take(4)).append('-').append(id.drop(4)).append('\n')
                continue
            }
            if (!inGame) continue
            if (l.startsWith("_C")) found++
            if (l.isNotEmpty()) out.append(l).append('\n')
        }
        if (!hasHeaders) {
            // A file with no game headers: assume it's for this game.
            out.clear()
            out.append("_S ").append(id.take(4)).append('-').append(id.drop(4)).append('\n')
            for (raw in lines) {
                val l = raw.trim()
                if (l.startsWith("_C")) found++
                if (l.startsWith("_C") || l.startsWith("_L") || l.startsWith("_G")) out.append(l).append('\n')
            }
        }
        if (found == 0) return 0
        file.parentFile?.mkdirs()
        file.writeText(out.toString())
        return found
    }
}
