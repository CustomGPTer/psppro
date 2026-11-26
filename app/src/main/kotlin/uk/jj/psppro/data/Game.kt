package uk.jj.psppro.data

import org.json.JSONObject

/** One game in the library. Everything here is read from the game file itself or recorded on the phone. */
data class Game(
    val key: String,
    val uri: String,
    val fileName: String,
    val title: String,
    val discId: String,
    val region: Int,
    val fileType: Int,
    val sizeBytes: Long,
    val modified: Long,
    val hasIcon: Boolean,
    val hasBackground: Boolean,
    val hasSound: Boolean,
    val favourite: Boolean = false,
    val lastPlayed: Long = 0L,
    val playSeconds: Long = 0L,
    val added: Long = System.currentTimeMillis(),
    val parentDoc: String = "",
) {
    val displayTitle: String get() = title.ifBlank { fileName.substringBeforeLast('.') }

    val formatLabel: String get() = when (fileName.substringAfterLast('.', "").lowercase()) {
        "iso" -> "ISO"
        "cso" -> "CSO"
        "zso" -> "ZSO"
        "chd" -> "CHD"
        "pbp" -> if (fileType == TYPE_PBP) "PSN" else "PBP"
        "elf", "prx" -> "Homebrew"
        else -> "Game"
    }

    val regionLabel: String get() = when (region) {
        0 -> "Japan"
        1 -> "USA"
        2 -> "Europe"
        3 -> "Hong Kong"
        4 -> "Asia"
        5 -> "Korea"
        6 -> "Homebrew"
        else -> ""
    }

    val regionCode: String get() = when (region) {
        0 -> "JP"; 1 -> "US"; 2 -> "EU"; 3 -> "HK"; 4 -> "AS"; 5 -> "KR"; 6 -> "HB"; else -> ""
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("key", key); put("uri", uri); put("fileName", fileName); put("title", title)
        put("discId", discId); put("region", region); put("fileType", fileType)
        put("sizeBytes", sizeBytes); put("modified", modified)
        put("hasIcon", hasIcon); put("hasBackground", hasBackground); put("hasSound", hasSound)
        put("favourite", favourite); put("lastPlayed", lastPlayed); put("playSeconds", playSeconds); put("added", added); put("parentDoc", parentDoc)
    }

    companion object {
        // IdentifiedFileType values from the engine (Core/Loaders.h).
        const val TYPE_PBP_DIRECTORY = 1
        const val TYPE_PBP = 2
        const val TYPE_ELF = 3
        const val TYPE_ISO = 4
        const val TYPE_ISO_NP = 5
        const val TYPE_DISC_DIRECTORY = 6
        const val TYPE_PS1_PBP = 10
        const val TYPE_PSX_ISO = 11
        const val TYPE_PS2_ISO = 12
        const val TYPE_PS3_ISO = 13
        const val TYPE_UMD_VIDEO = 14

        fun isPlayable(type: Int) = type in TYPE_PBP_DIRECTORY..TYPE_DISC_DIRECTORY

        fun fromJson(o: JSONObject) = Game(
            key = o.getString("key"), uri = o.getString("uri"), fileName = o.optString("fileName"),
            title = o.optString("title"), discId = o.optString("discId"), region = o.optInt("region", 7),
            fileType = o.optInt("fileType"), sizeBytes = o.optLong("sizeBytes"), modified = o.optLong("modified"),
            hasIcon = o.optBoolean("hasIcon"), hasBackground = o.optBoolean("hasBackground"), hasSound = o.optBoolean("hasSound"),
            favourite = o.optBoolean("favourite"), lastPlayed = o.optLong("lastPlayed"), playSeconds = o.optLong("playSeconds"),
            added = o.optLong("added", System.currentTimeMillis()),
            parentDoc = o.optString("parentDoc"),
        )
    }
}

fun formatPlayTime(seconds: Long): String = when {
    seconds <= 0 -> "Not played yet"
    seconds < 60 -> "Under a minute"
    seconds < 3600 -> "${seconds / 60} min"
    else -> {
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        if (m == 0L) "$h h" else "$h h $m min"
    }
}

fun formatSize(bytes: Long): String = when {
    bytes <= 0 -> ""
    bytes < 1024L * 1024 -> "${bytes / 1024} KB"
    bytes < 1024L * 1024 * 1024 -> String.format(java.util.Locale.UK, "%.0f MB", bytes / 1048576.0)
    else -> String.format(java.util.Locale.UK, "%.2f GB", bytes / 1073741824.0)
}

fun formatWhen(millis: Long, now: Long = System.currentTimeMillis()): String {
    if (millis <= 0) return "Never"
    val d = (now - millis) / 1000
    return when {
        d < 60 -> "Just now"
        d < 3600 -> "${d / 60} min ago"
        d < 86400 -> "${d / 3600} h ago"
        d < 86400 * 2 -> "Yesterday"
        d < 86400 * 7 -> "${d / 86400} days ago"
        else -> java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.UK).format(java.util.Date(millis))
    }
}
