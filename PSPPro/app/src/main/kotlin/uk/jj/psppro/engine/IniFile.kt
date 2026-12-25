package uk.jj.psppro.engine

import java.io.File

/** Minimal INI editor that keeps every line it doesn't touch, so the engine's own settings survive. */
class IniFile(private val file: File) {
    private val lines: MutableList<String> = if (file.exists()) file.readLines().toMutableList() else mutableListOf()

    fun set(section: String, key: String, value: String) {
        val header = "[$section]"
        var secStart = lines.indexOfFirst { it.trim().equals(header, ignoreCase = true) }
        if (secStart < 0) {
            if (lines.isNotEmpty() && lines.last().isNotBlank()) lines.add("")
            lines.add(header)
            lines.add("$key = $value")
            return
        }
        var i = secStart + 1
        while (i < lines.size && !lines[i].trim().startsWith("[")) {
            val l = lines[i]
            val eq = l.indexOf('=')
            if (eq > 0 && l.substring(0, eq).trim().equals(key, ignoreCase = true)) {
                lines[i] = "$key = $value"
                return
            }
            i++
        }
        // Insert at the end of the section (before trailing blank lines).
        var insertAt = i
        while (insertAt - 1 > secStart && lines[insertAt - 1].isBlank()) insertAt--
        lines.add(insertAt, "$key = $value")
    }

    fun get(section: String, key: String): String? {
        val header = "[$section]"
        var inSec = false
        for (l in lines) {
            val t = l.trim()
            if (t.startsWith("[")) { inSec = t.equals(header, ignoreCase = true); continue }
            if (!inSec) continue
            val eq = t.indexOf('=')
            if (eq > 0 && t.substring(0, eq).trim().equals(key, ignoreCase = true)) return t.substring(eq + 1).trim()
        }
        return null
    }

    fun save() {
        file.parentFile?.mkdirs()
        file.writeText(lines.joinToString("\n") + "\n")
    }
}
