package uk.jj.psppro.net

import android.net.Uri
import java.security.SecureRandom

/** How this phone takes part in a two-phone game. [serverIp] is the hosting phone's address. */
data class Link(val host: Boolean, val serverIp: String) {
    companion object {
        private val MAC = Regex("^[0-9a-fA-F]{2}(:[0-9a-fA-F]{2}){5}$")

        fun validMac(s: String) = MAC.matches(s) && s != "00:00:00:00:00:00"

        /** A made-up, locally administered wireless address (never a real one). */
        fun randomMac(): String {
            val b = ByteArray(6).also { SecureRandom().nextBytes(it) }
            b[0] = ((b[0].toInt() and 0xFC) or 0x02).toByte()
            return b.joinToString(":") { "%02x".format(it.toInt() and 0xFF) }
        }
    }
}

/**
 * What the hosting phone shows as a code for the other phone to scan: the game, the host's
 * address and, if the host made a hotspot, how to join it. Nothing in it ever leaves the two phones.
 */
data class Invite(
    val discId: String,
    val title: String,
    val ip: String,
    val ssid: String = "",
    val pass: String = "",
    val security: String = SEC_WPA2,
    val hostName: String = "",
) {
    val usesHotspot get() = ssid.isNotBlank()

    fun toUri(): String = Uri.Builder().scheme(SCHEME).authority("play")
        .appendQueryParameter("v", "1")
        .appendQueryParameter("id", discId)
        .appendQueryParameter("t", title.take(60))
        .appendQueryParameter("ip", ip)
        .apply {
            if (usesHotspot) {
                appendQueryParameter("s", ssid)
                appendQueryParameter("p", pass)
                appendQueryParameter("k", security)
            }
            if (hostName.isNotBlank()) appendQueryParameter("n", hostName)
        }
        .build().toString()

    companion object {
        const val SCHEME = "psppro"
        const val SEC_WPA2 = "wpa2"
        const val SEC_WPA3 = "wpa3"
        const val SEC_OPEN = "open"

        /** Reads a scanned code. Returns null for anything that isn't a PSPPro game code. */
        fun parse(text: String): Invite? {
            val u = try { Uri.parse(text.trim()) } catch (_: Exception) { return null }
            if (u.scheme != SCHEME || u.authority != "play") return null
            val ip = u.getQueryParameter("ip").orEmpty()
            val id = u.getQueryParameter("id").orEmpty()
            if (!LocalIp.isPrivateV4(ip) || id.isBlank()) return null
            return Invite(
                discId = id.take(20),
                title = u.getQueryParameter("t").orEmpty(),
                ip = ip,
                ssid = u.getQueryParameter("s").orEmpty(),
                pass = u.getQueryParameter("p").orEmpty(),
                security = u.getQueryParameter("k") ?: SEC_WPA2,
                hostName = u.getQueryParameter("n").orEmpty(),
            )
        }
    }
}

object LocalIp {
    /** True only for addresses that stay on a home network or a phone's hotspot. */
    fun isPrivateV4(ip: String): Boolean {
        val p = ip.split('.')
        if (p.size != 4) return false
        val n = p.map { it.toIntOrNull() ?: return false }
        if (n.any { it !in 0..255 }) return false
        return n[0] == 10 || (n[0] == 172 && n[1] in 16..31) || (n[0] == 192 && n[1] == 168)
    }
}
