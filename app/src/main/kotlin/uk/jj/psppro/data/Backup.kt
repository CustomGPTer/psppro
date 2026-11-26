package uk.jj.psppro.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uk.jj.psppro.engine.EngineConfig
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * One backup file with everything worth keeping: game saves, save states, cheats, controller
 * layouts, settings, favourites and play time. Written to a place the user picks; never uploaded.
 */
object Backup {
    private const val MARKER = "psppro-backup.txt"

    private fun roots(c: Context): List<Pair<String, File>> {
        val ms = EngineConfig.memstick(c)
        return listOf(
            "memstick/SAVEDATA" to File(ms, "PSP/SAVEDATA"),
            "memstick/PPSSPP_STATE" to File(ms, "PSP/PPSSPP_STATE"),
            "memstick/Cheats" to File(ms, "PSP/Cheats"),
            "app/games" to File(c.filesDir, "games"),
        )
    }

    private fun singleFiles(c: Context) = listOf(
        "app/settings.json" to File(c.filesDir, "settings.json"),
        "app/controls.json" to File(c.filesDir, "controls.json"),
        "app/library/games.json" to File(c.filesDir, "library/games.json"),
    )

    /** Returns the number of files written. */
    suspend fun export(c: Context, to: Uri): Int = withContext(Dispatchers.IO) {
        var count = 0
        c.contentResolver.openOutputStream(to, "wt")!!.use { os ->
            ZipOutputStream(os.buffered()).use { zip ->
                zip.putNextEntry(ZipEntry(MARKER))
                zip.write("PSPPro backup\nMade ${java.util.Date()}\n".toByteArray())
                zip.closeEntry()
                for ((name, dir) in roots(c)) {
                    if (!dir.exists()) continue
                    dir.walkTopDown().filter { it.isFile }.forEach { f ->
                        zip.putNextEntry(ZipEntry("$name/" + f.relativeTo(dir).invariantSeparatorsPath).apply { time = f.lastModified() })
                        f.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry(); count++
                    }
                }
                for ((name, f) in singleFiles(c)) {
                    if (!f.exists()) continue
                    zip.putNextEntry(ZipEntry(name)); f.inputStream().use { it.copyTo(zip) }; zip.closeEntry(); count++
                }
            }
        }
        count
    }

    /** Puts a backup back. Files in the backup replace the ones on the phone; nothing else is removed. */
    suspend fun restore(c: Context, from: Uri): Int = withContext(Dispatchers.IO) {
        val targets = roots(c).toMap() + singleFiles(c).toMap()
        var count = 0
        var marked = false
        c.contentResolver.openInputStream(from)!!.use { ins ->
            ZipInputStream(ins.buffered()).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    if (e.isDirectory) continue
                    if (e.name == MARKER) { marked = true; continue }
                    val dest = resolve(targets, e.name) ?: continue
                    dest.parentFile?.mkdirs()
                    val tmp = File(dest.parentFile, dest.name + ".restoring")
                    tmp.outputStream().use { zip.copyTo(it) }
                    if (!tmp.renameTo(dest)) { dest.delete(); tmp.renameTo(dest) }
                    count++
                }
            }
        }
        if (!marked) throw IllegalArgumentException("That file isn't a PSPPro backup")
        count
    }

    /** Maps a name in the zip to a real file, refusing anything that tries to escape its folder. */
    private fun resolve(targets: Map<String, File>, name: String): File? {
        if (name.contains("..") || name.startsWith("/")) return null
        targets[name]?.let { return it }
        val root = targets.keys.firstOrNull { name.startsWith("$it/") } ?: return null
        val base = targets.getValue(root)
        val f = File(base, name.removePrefix("$root/"))
        return if (f.canonicalPath.startsWith(base.canonicalPath + File.separator)) f else null
    }

    /** Export one game's own save folder as a zip. */
    suspend fun exportSave(c: Context, save: PspSave, to: Uri) = withContext(Dispatchers.IO) {
        c.contentResolver.openOutputStream(to, "wt")!!.use { os ->
            ZipOutputStream(os.buffered()).use { zip ->
                save.folder.walkTopDown().filter { it.isFile }.forEach { f ->
                    zip.putNextEntry(ZipEntry(save.folder.name + "/" + f.relativeTo(save.folder).invariantSeparatorsPath))
                    f.inputStream().use { it.copyTo(zip) }; zip.closeEntry()
                }
            }
        }
    }

    /** Import a game save zip (one or more save folders). Returns folders added. */
    suspend fun importSave(c: Context, from: Uri): Int = withContext(Dispatchers.IO) {
        val base = PspSaves.dir(c).apply { mkdirs() }
        val folders = HashSet<String>()
        c.contentResolver.openInputStream(from)!!.use { ins ->
            ZipInputStream(ins.buffered()).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    if (e.isDirectory || e.name.contains("..")) continue
                    val parts = e.name.split('/').filter { it.isNotBlank() }
                    if (parts.size < 2) continue
                    val f = File(base, parts.joinToString("/"))
                    if (!f.canonicalPath.startsWith(base.canonicalPath + File.separator)) continue
                    f.parentFile?.mkdirs()
                    f.outputStream().use { zip.copyTo(it) }
                    folders += parts[0]
                }
            }
        }
        if (folders.isEmpty()) throw IllegalArgumentException("No game saves found in that file")
        folders.size
    }
}
