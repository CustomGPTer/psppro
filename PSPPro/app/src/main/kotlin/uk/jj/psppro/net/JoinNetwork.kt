package uk.jj.psppro.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiNetworkSpecifier
import android.os.Handler
import android.os.Looper

/**
 * Joins the host phone's hotspot for this game only. Android asks the player once to allow it;
 * the phone's normal Wi-Fi and mobile data are left alone, and only the game uses the hotspot.
 */
class JoinNetwork(context: Context) {
    enum class State { CONNECTING, LINKED, FAILED, LOST, NOT_NEEDED }

    private val cm = context.applicationContext.getSystemService(ConnectivityManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private var callback: ConnectivityManager.NetworkCallback? = null

    fun connect(invite: Invite, onState: (State) -> Unit) {
        release()
        if (!invite.usesHotspot || NetAddrs.onSameNetwork(invite.ip)) { onState(State.NOT_NEEDED); return }
        val spec = WifiNetworkSpecifier.Builder().setSsid(invite.ssid).apply {
            when (invite.security) {
                Invite.SEC_OPEN -> Unit
                Invite.SEC_WPA3 -> setWpa3Passphrase(invite.pass)
                else -> setWpa2Passphrase(invite.pass)
            }
        }.build()
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .setNetworkSpecifier(spec)
            .build()
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                // Every connection the game makes from now on goes over the friend's hotspot.
                cm.bindProcessToNetwork(network)
                main.post { onState(State.LINKED) }
            }

            override fun onUnavailable() { main.post { onState(State.FAILED) } }

            override fun onLost(network: Network) {
                cm.bindProcessToNetwork(null)
                main.post { onState(State.LOST) }
            }
        }
        callback = cb
        onState(State.CONNECTING)
        try {
            cm.requestNetwork(request, cb, 60_000)
        } catch (_: Exception) {
            callback = null
            onState(State.FAILED)
        }
    }

    fun release() {
        callback?.let { try { cm.unregisterNetworkCallback(it) } catch (_: Exception) { } }
        callback = null
        try { cm.bindProcessToNetwork(null) } catch (_: Exception) { }
    }
}
