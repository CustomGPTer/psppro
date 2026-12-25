package uk.jj.psppro.data

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import uk.jj.psppro.engine.EngineBridge
import java.io.File
import java.security.MessageDigest

data class ScanProgress(val done: Int, val total: Int, val current: String)

data class LibraryState(
    val games: List<Game> = emptyList(),
    val loaded: Boolean = false,
    val scanning: Boolean = false,
    val progress: ScanProgress? = null,
    val notPsp: List<String> = emptyList(),
    val folderMissing: Boolean = false,
)

/**
 * The game library. Games stay where they are in the folder the user chose: nothing is copied.
 * Art and details are cached on the phone so the library opens instantly.
 */
class Library(private val context: Context) {
    private val dir = File(context.filesDir, "library").apply { mkdirs() }
    private val artDir = File(dir, "art").apply { mkdirs() }
    private val indexFile = File(dir, "games.json")
    private val sessionsDir = File(context.filesDir, "sessions").apply { mkdirs() }
    private val lock = Mutex()

    private val _state = MutableStateFlow(LibraryState())
    val state: StateFlow<LibraryState> = _state.asStateFlow()

    fun iconFile(key: String) = File(artDir, "${key}_icon.png")
    fun backgroundFile(key: String) = File(artDir, "${key}_bg.png")
    fun soundFile(key: String) = File(artDir, "${key}_snd.at3")

    suspend fun load() = withContext(Dispatchers.IO) {
        lock.withLock {
            val games = readIndex()
            val merged = mergeSessions(games)
            if (merged !== games) writeIndex(merged)
            _state.update { it.copy(games = merged, loaded = true) }
        }
    }

    /** Pick up play time written by the game screen when a game was closed. */
    suspend fun refreshPlayTime() = withContext(Dispatchers.IO) {
        lock.withLock {
            val games = _state.value.games
            val merged = mergeSessions(games)
            if (merged !== games) {
                writeIndex(merged)
                _state.update { it.copy(games = merged) }
            }
        }
    }

    suspend fun setFavourite(key: String, fav: Boolean) = edit(key) { it.copy(favourite = fav) }

    /** Moves favourite, play time and per-game settings from one file to another (after shrinking to CSO). */
    suspend fun carryOver(fromKey: String, toKey: String) = withContext(Dispatchers.IO) {
        lock.withLock {
            val from = _state.value.games.firstOrNull { it.key == fromKey } ?: return@withLock
            val games = _state.value.games.map {
                if (it.key == toKey) it.copy(favourite = from.favourite, playSeconds = from.playSeconds + it.playSeconds, lastPlayed = maxOf(from.lastPlayed, it.lastPlayed)) else it
            }
            writeIndex(games)
            _state.update { it.copy(games = games) }
            val opts = java.io.File(context.filesDir, "games/$fromKey.json")
            if (opts.exists()) opts.copyTo(java.io.File(context.filesDir, "games/$toKey.json"), overwrite = true)
        }
    }

    /** Called after a restore from backup, so favourites and play time come back. */
    suspend fun reloadIndex() = withContext(Dispatchers.IO) {
        lock.withLock { _state.update { it.copy(games = readIndex()) } }
    }

    private suspend fun edit(key: String, change: (Game) -> Game) = withContext(Dispatchers.IO) {
        lock.withLock {
            val games = _state.value.games.map { if (it.key == key) change(it) else it }
            writeIndex(games)
            _state.update { it.copy(games = games) }
        }
    }

    /** Looks through the chosen folder (and folders inside it) for PSP games. */
    suspend fun scan(activity: Activity, treeUri: Uri) = withContext(Dispatchers.IO) {
        if (_state.value.scanning) return@withContext
        _state.update { it.copy(scanning = true, progress = null, folderMissing = false) }
        try {
            val found = try {
                listGameFiles(treeUri)
            } catch (_: Exception) {
                _state.update { it.copy(folderMissing = true) }
                return@withContext
            }
            val existing = _state.value.games.associateBy { it.key }
            val result = ArrayList<Game>()
            val notPsp = ArrayList<String>()
            found.forEachIndexed { i, f ->
                _state.update { it.copy(progress = ScanProgress(i, found.size, f.name)) }
                val key = keyFor(f.uri.toString())
                val old = existing[key]
                if (old != null && old.sizeBytes == f.size && old.modified == f.modified && old.title.isNotBlank()) {
                    result.add(old.copy(parentDoc = f.parent))
                    return@forEachIndexed
                }
                val d = EngineBridge.details(activity, f.uri.toString())
                if (d == null) {
                    // Engine could not read it at all: list it by name so the user still sees it.
                    result.add(old ?: Game(key, f.uri.toString(), f.name, "", "", 7, 0, f.size, f.modified, false, false, false, parentDoc = f.parent))
                    return@forEachIndexed
                }
                if (!Game.isPlayable(d.fileType)) {
                    notPsp.add(f.name)
                    return@forEachIndexed
                }
                d.icon?.let { AtomicFiles.writeBytes(iconFile(key), it) }
                d.background?.let { AtomicFiles.writeBytes(backgroundFile(key), it) }
                d.sound?.let { AtomicFiles.writeBytes(soundFile(key), it) }
                result.add(
                    Game(
                        key = key, uri = f.uri.toString(), fileName = f.name, title = d.title, discId = d.discId,
                        region = d.region, fileType = d.fileType, sizeBytes = f.size, modified = f.modified,
                        hasIcon = d.icon != null, hasBackground = d.background != null, hasSound = d.sound != null,
                        favourite = old?.favourite ?: false, lastPlayed = old?.lastPlayed ?: 0L,
                        playSeconds = old?.playSeconds ?: 0L, added = old?.added ?: System.currentTimeMillis(),
                        parentDoc = f.parent,
                    )
                )
            }
            // Forget art for games that are no longer in the folder.
            val keep = result.map { it.key }.toSet()
            artDir.listFiles()?.forEach { if (it.name.substringBefore('_') !in keep) it.delete() }
            val sorted = result.sortedBy { it.displayTitle.lowercase() }
            lock.withLock {
                writeIndex(sorted)
                _state.update { it.copy(games = sorted, notPsp = notPsp) }
            }
        } finally {
            _state.update { it.copy(scanning = false, progress = null) }
        }
    }

    private data class FoundFile(val uri: Uri, val name: String, val size: Long, val modified: Long, val parent: String)

    private fun listGameFiles(treeUri: Uri): List<FoundFile> {
        val out = ArrayList<FoundFile>()
        val rootId = DocumentsContract.getTreeDocumentId(treeUri)
        walk(treeUri, rootId, 0, out)
        return out
    }

    private fun walk(treeUri: Uri, docId: String, depth: Int, out: MutableList<FoundFile>) {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
        val cols = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
        val c = context.contentResolver.query(children, cols, null, null, null) ?: throw IllegalStateException("Folder unavailable")
        c.use {
            while (it.moveToNext()) {
                val id = it.getString(0) ?: continue
                val name = it.getString(1) ?: continue
                val mime = it.getString(2) ?: ""
                if (name.startsWith(".")) continue
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    if (depth < 5) walk(treeUri, id, depth + 1, out)
                    continue
                }
                val ext = name.substringAfterLast('.', "").lowercase()
                if (ext in GAME_EXTENSIONS) {
                    out.add(FoundFile(DocumentsContract.buildDocumentUriUsingTree(treeUri, id), name, it.getLong(3), it.getLong(4), docId))
                }
            }
        }
    }

    private fun readIndex(): List<Game> = try {
        val arr = JSONArray(indexFile.readText())
        List(arr.length()) { Game.fromJson(arr.getJSONObject(it)) }
    } catch (_: Exception) { emptyList() }

    private fun writeIndex(games: List<Game>) {
        val arr = JSONArray()
        games.forEach { arr.put(it.toJson()) }
        AtomicFiles.writeText(indexFile, arr.toString())
    }

    private fun mergeSessions(games: List<Game>): List<Game> {
        val files = sessionsDir.listFiles { f -> f.name.endsWith(".json") } ?: return games
        if (files.isEmpty()) return games
        val add = HashMap<String, Pair<Long, Long>>() // key -> (seconds, lastPlayed)
        files.forEach { f ->
            try {
                val o = JSONObject(f.readText())
                val k = o.getString("key")
                val prev = add[k] ?: (0L to 0L)
                add[k] = (prev.first + o.optLong("seconds")) to maxOf(prev.second, o.optLong("ended"))
            } catch (_: Exception) { }
            f.delete()
        }
        return games.map { g ->
            val a = add[g.key] ?: return@map g
            g.copy(playSeconds = g.playSeconds + a.first, lastPlayed = maxOf(g.lastPlayed, a.second))
        }
    }

    companion object {
        val GAME_EXTENSIONS = setOf("iso", "cso", "zso", "chd", "pbp", "elf")

        fun keyFor(uri: String): String {
            val md = MessageDigest.getInstance("SHA-1").digest(uri.toByteArray())
            return md.take(8).joinToString("") { "%02x".format(it) }
        }

        @Volatile private var instance: Library? = null
        fun get(context: Context): Library = instance ?: synchronized(this) {
            instance ?: Library(context.applicationContext).also { instance = it }
        }
    }
}

/** Written by the game screen when a game closes; picked up by [Library.refreshPlayTime]. */
object Sessions {
    fun record(context: Context, key: String, seconds: Long) {
        if (seconds <= 0) return
        val dir = File(context.filesDir, "sessions").apply { mkdirs() }
        val now = System.currentTimeMillis()
        val o = JSONObject().put("key", key).put("seconds", seconds).put("ended", now)
        AtomicFiles.writeText(File(dir, "$key-$now.json"), o.toString())
    }

    /** Also marks a game as just started, so "Continue" is right even if the game screen is killed. */
    fun started(context: Context, key: String) {
        val dir = File(context.filesDir, "sessions").apply { mkdirs() }
        val now = System.currentTimeMillis()
        AtomicFiles.writeText(File(dir, "$key-$now-start.json"), JSONObject().put("key", key).put("seconds", 0).put("ended", now).toString())
    }
}
