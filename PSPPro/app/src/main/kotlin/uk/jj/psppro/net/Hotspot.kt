package uk.jj.psppro.net

import android.annotation.SuppressLint
import android.content.Context
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.SoftApConfiguration
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.net.Inet4Address
import java.net.NetworkInterface

/** Details of the private hotspot this phone has made, for the other phone to join. */
data class HotspotInfo(val ssid: String, val pass: String, val security: String, val ip: String)

/**
 * A private, phone-made Wi-Fi network (Android's "local-only hotspot"). It carries no internet:
 * Android makes it purely so nearby phones can reach this one. It lasts until [stop] is called
 * or PSPPro is closed.
 */
object Hotspot {
    sealed interface State {
        data object Off : State
        data object Starting : State
        data class On(val info: HotspotInfo) : State
        data class Failed(val reason: String) : State
    }

    var state by mutableStateOf<State>(State.Off)
        private set

    private var reservation: WifiManager.LocalOnlyHotspotReservation? = null
    private val main = Handler(Looper.getMainLooper())

    /** On Android 12 and older, Android won't make a hotspot unless Location is switched on. */
    fun locationNeeded(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33) return false
        val lm = context.getSystemService(LocationManager::class.java) ?: return false
        return !lm.isLocationEnabled
    }

    @SuppressLint("MissingPermission")
    fun start(context: Context) {
        if (state is State.On || state is State.Starting) return
        val app = context.applicationContext
        val wifi = app.getSystemService(WifiManager::class.java)
        if (wifi == null) { state = State.Failed("This phone can't make a hotspot."); return }
        state = State.Starting
        HotspotService.start(app)
        try {
            wifi.startLocalOnlyHotspot(object : WifiManager.LocalOnlyHotspotCallback() {
                override fun onStarted(r: WifiManager.LocalOnlyHotspotReservation) {
                    reservation = r
                    val (ssid, pass, sec) = details(r)
                    // The hotspot's own address appears a moment after it starts.
                    waitForAddress(app, 0) { ip ->
                        state = if (ip != null && ssid.isNotBlank()) State.On(HotspotInfo(ssid, pass, sec, ip))
                        else { closeQuietly(); State.Failed("The hotspot started but its address couldn't be found. Try again.") }
                        if (state !is State.On) HotspotService.stop(app)
                    }
                }

                override fun onStopped() {
                    reservation = null
                    state = State.Off
                    HotspotService.stop(app)
                }

                override fun onFailed(reason: Int) {
                    reservation = null
                    state = State.Failed(
                        when (reason) {
                            ERROR_INCOMPATIBLE_MODE -> "Your phone's own hotspot or another app's hotspot is on. Switch it off and try again."
                            ERROR_TETHERING_DISALLOWED -> "This phone doesn't allow hotspots (it may be set by your network or work profile)."
                            ERROR_NO_CHANNEL -> "No free Wi-Fi channel right now. Try again in a moment."
                            else -> "The hotspot couldn't start. Make sure Wi-Fi is on, then try again."
                        }
                    )
                    HotspotService.stop(app)
                }
            }, main)
        } catch (e: SecurityException) {
            state = State.Failed("PSPPro needs the nearby devices permission to make a hotspot.")
            HotspotService.stop(app)
        } catch (e: IllegalStateException) {
            state = State.Failed("A hotspot is already being made. Try again in a moment.")
            HotspotService.stop(app)
        }
    }

    /** Shows a reason the hotspot can't start without trying (e.g. Location is off). */
    fun refuse(reason: String) {
        if (state !is State.On) state = State.Failed(reason)
    }

    fun stop(context: Context) {
        closeQuietly()
        state = State.Off
        HotspotService.stop(context.applicationContext)
    }

    private fun closeQuietly() {
        try { reservation?.close() } catch (_: Exception) { }
        reservation = null
    }

    @Suppress("DEPRECATION")
    private fun details(r: WifiManager.LocalOnlyHotspotReservation): Triple<String, String, String> {
        if (Build.VERSION.SDK_INT >= 30) {
            val c = r.softApConfiguration
            val ssid = (if (Build.VERSION.SDK_INT >= 33) c.wifiSsid?.toString() else c.ssid).orEmpty().trim('"')
            val sec = when (c.securityType) {
                SoftApConfiguration.SECURITY_TYPE_OPEN -> Invite.SEC_OPEN
                SoftApConfiguration.SECURITY_TYPE_WPA3_SAE -> Invite.SEC_WPA3
                else -> Invite.SEC_WPA2 // WPA2, or WPA3 "transition" which also accepts WPA2
            }
            return Triple(ssid, c.passphrase.orEmpty(), sec)
        }
        val w = r.wifiConfiguration
        return Triple(w?.SSID.orEmpty().trim('"'), w?.preSharedKey.orEmpty().trim('"'), if (w?.preSharedKey.isNullOrEmpty()) Invite.SEC_OPEN else Invite.SEC_WPA2)
    }

    private fun waitForAddress(context: Context, tries: Int, done: (String?) -> Unit) {
        val ip = NetAddrs.hotspotIp(context)
        if (ip != null || tries >= 25) { done(ip); return }
        main.postDelayed({ waitForAddress(context, tries + 1, done) }, 200)
    }
}

/** Finds this phone's addresses on local networks. */
object NetAddrs {
    private fun privateAddrs(): List<Pair<String, String>> = try {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { nif -> nif.inetAddresses.toList().filterIsInstance<Inet4Address>().map { nif.name to it.hostAddress.orEmpty() } }
            .filter { LocalIp.isPrivateV4(it.second) }
    } catch (_: Exception) { emptyList() }

    /** Interfaces Android knows as networks (Wi-Fi, mobile data, VPN): never the hotspot. */
    @Suppress("DEPRECATION")
    private fun networkIfaces(context: Context): Map<String, NetworkCapabilities?> {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return emptyMap()
        return cm.allNetworks.mapNotNull { n ->
            val name = cm.getLinkProperties(n)?.interfaceName ?: return@mapNotNull null
            name to cm.getNetworkCapabilities(n)
        }.toMap()
    }

    /** This phone's address on the Wi-Fi it is connected to, if any. */
    fun wifiIp(context: Context): String? {
        val nets = networkIfaces(context)
        val wifiIfaces = nets.filter { it.value?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true }.keys
        return privateAddrs().firstOrNull { it.first in wifiIfaces }?.second
    }

    /** This phone's address on a hotspot it is running (PSPPro's own or the phone's). */
    fun hotspotIp(context: Context): String? {
        val known = networkIfaces(context).keys
        val mobile = listOf("rmnet", "ccmni", "pdp", "v4-", "clat", "tun", "ppp", "dummy", "ims", "seth", "rev_rmnet")
        val candidates = privateAddrs().filter { (name, _) -> name !in known && mobile.none { name.startsWith(it) } }
        val preferred = listOf("ap", "swlan", "softap", "wlan", "wigig")
        return (candidates.firstOrNull { c -> preferred.any { c.first.startsWith(it) } } ?: candidates.firstOrNull())?.second
    }

    /** The address another phone on the same network (or this phone's hotspot) can reach. */
    fun sameNetworkIp(context: Context): String? = wifiIp(context) ?: hotspotIp(context)

    /** True if [ip] is on the same local network as one of this phone's addresses (same /24). */
    fun onSameNetwork(ip: String): Boolean {
        val prefix = ip.substringBeforeLast('.')
        return privateAddrs().any { it.second.substringBeforeLast('.') == prefix }
    }
}
