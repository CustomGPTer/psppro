package uk.jj.psppro.net

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import uk.jj.psppro.BuildConfig
import java.io.BufferedOutputStream
import java.io.File
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import kotlin.concurrent.thread

/**
 * Gets PSPPro onto a friend's phone without the internet: either through the phone's own share
 * list (Quick Share, Bluetooth), or as a small page served from this phone that the friend opens
 * by scanning a code. The page only answers phones on the same local network or hotspot.
 */
object AppSender {
    const val FILE_NAME = "PSPPro.apk"

    var sent by mutableIntStateOf(0)
        private set
    @Volatile var running = false
        private set
    var port = 0
        private set

    private var server: ServerSocket? = null

    /** A copy of the installed app, ready to hand over. */
    fun apkCopy(context: Context): File {
        val src = File(context.applicationInfo.sourceDir)
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        val out = File(dir, FILE_NAME)
        if (!out.exists() || out.length() != src.length() || out.lastModified() < src.lastModified()) {
            src.copyTo(out, overwrite = true)
        }
        return out
    }

    /** Opens the phone's share list (Quick Share, Bluetooth, Nearby…) with the app file. */
    fun shareIntent(context: Context): Intent {
        val f = apkCopy(context)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.share", f)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.android.package-archive"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, FILE_NAME)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, "Send PSPPro").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    /** Starts the page. Returns the port, or 0 if it couldn't start. */
    fun start(context: Context): Int {
        if (running) return port
        val apk = try { apkCopy(context) } catch (_: Exception) { return 0 }
        val ss = (PORTS.firstNotNullOfOrNull { p -> try { ServerSocket(p, 8) } catch (_: Exception) { null } }) ?: return 0
        server = ss; port = ss.localPort; running = true; sent = 0
        HotspotService.start(context.applicationContext)
        thread(name = "psppro-send", isDaemon = true) {
            while (running) {
                val s = try { ss.accept() } catch (_: SocketException) { break } catch (_: Exception) { continue }
                thread(isDaemon = true) { serve(s, apk) }
            }
        }
        return port
    }

    fun stop(context: Context? = null) {
        running = false
        try { server?.close() } catch (_: Exception) { }
        server = null
        context?.let { HotspotService.stop(it.applicationContext) }
    }

    private fun serve(s: Socket, apk: File) {
        s.use { sock ->
            sock.soTimeout = 15_000
            // Only phones on a home network or hotspot may ask; anything else is turned away.
            if (!isLocal(sock.inetAddress)) return
            val line = readLine(sock.getInputStream()) ?: return
            while (true) { val h = readLine(sock.getInputStream()) ?: break; if (h.isEmpty()) break }
            val parts = line.split(' ')
            val method = parts.getOrNull(0).orEmpty()
            val path = parts.getOrNull(1).orEmpty().substringBefore('?')
            val out = BufferedOutputStream(sock.getOutputStream(), 64 * 1024)
            when {
                method != "GET" && method != "HEAD" -> respond(out, 405, "text/plain", "Not allowed".toByteArray(), method)
                path == "/" || path == "/index.html" -> respond(out, 200, "text/html; charset=utf-8", page(apk.length()).toByteArray(), method)
                path == "/$FILE_NAME" -> {
                    out.write(header(200, "application/vnd.android.package-archive", apk.length(), "Content-Disposition: attachment; filename=\"$FILE_NAME\"\r\n"))
                    if (method == "GET") {
                        apk.inputStream().use { it.copyTo(out, 64 * 1024) }
                        out.flush()
                        sent++
                    }
                    out.flush()
                }
                else -> respond(out, 404, "text/plain", "Not found".toByteArray(), method)
            }
        }
    }

    private fun isLocal(a: InetAddress): Boolean {
        val ip = a.hostAddress?.removePrefix("::ffff:").orEmpty()
        return a.isLoopbackAddress || a.isLinkLocalAddress || a.isSiteLocalAddress || LocalIp.isPrivateV4(ip)
    }

    private fun readLine(i: InputStream): String? {
        val sb = StringBuilder()
        while (sb.length < 4096) {
            val c = i.read()
            if (c < 0) return if (sb.isEmpty()) null else sb.toString()
            if (c == '\n'.code) return sb.toString().trimEnd('\r')
            sb.append(c.toChar())
        }
        return null
    }

    private fun header(code: Int, type: String, length: Long, extra: String = ""): ByteArray {
        val reason = when (code) { 200 -> "OK"; 404 -> "Not Found"; else -> "Method Not Allowed" }
        return ("HTTP/1.1 $code $reason\r\nContent-Type: $type\r\nContent-Length: $length\r\nCache-Control: no-store\r\n" +
            "X-Content-Type-Options: nosniff\r\n${extra}Connection: close\r\n\r\n").toByteArray()
    }

    private fun respond(out: BufferedOutputStream, code: Int, type: String, body: ByteArray, method: String) {
        out.write(header(code, type, body.size.toLong()))
        if (method == "GET") out.write(body)
        out.flush()
    }

    fun page(size: Long): String {
        val mb = String.format(java.util.Locale.UK, "%.0f MB", size / 1_048_576.0)
        return """<!doctype html><html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1"><title>Get PSPPro</title>
<style>
body{margin:0;min-height:100vh;display:flex;align-items:center;justify-content:center;background:radial-gradient(ellipse at top,#0b1a3d,#03050b 70%);color:#eef2ff;font-family:system-ui,-apple-system,Segoe UI,Roboto,sans-serif}
.c{max-width:420px;margin:24px;padding:28px;border-radius:26px;background:rgba(255,255,255,.07);border:1px solid rgba(255,255,255,.14);text-align:center}
h1{margin:0 0 4px;font-size:34px;letter-spacing:.5px}h1 b{color:#6fd3ff}p{color:#8b95b2;line-height:1.5}
a.b{display:block;margin:22px 0 8px;padding:16px;border-radius:999px;background:linear-gradient(90deg,#3d8bff,#6fd3ff);color:#fff;font-weight:700;font-size:18px;text-decoration:none}
ol{text-align:left;color:#c7cfe6;line-height:1.6;padding-left:22px}small{color:#59627c}
</style></head><body><div class="c">
<h1>PSP<b>Pro</b></h1><p>A friend is sharing PSPPro with you, straight from their phone. No internet needed.</p>
<a class="b" href="/$FILE_NAME">Download PSPPro ($mb)</a>
<ol><li>Tap Download, then open the file when it finishes.</li><li>If asked, allow your browser to install apps.</li><li>Tap Install.</li></ol>
<small>Android 10 or later · version ${BuildConfig.VERSION_NAME}</small>
</div></body></html>"""
    }

    private val PORTS = listOf(8765, 8766, 8767, 0)
}
