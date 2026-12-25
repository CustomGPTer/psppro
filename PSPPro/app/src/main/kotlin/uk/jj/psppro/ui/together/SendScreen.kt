package uk.jj.psppro.ui.together

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import uk.jj.psppro.net.Hotspot
import uk.jj.psppro.net.HotspotInfo
import uk.jj.psppro.net.QrImage
import uk.jj.psppro.ui.components.GlassButton
import uk.jj.psppro.ui.components.PrimaryButton
import uk.jj.psppro.ui.components.glass
import uk.jj.psppro.ui.theme.LocalAccent
import uk.jj.psppro.ui.theme.Pal

class SendActions(
    val share: () -> Unit,
    /** Starts the page; returns its port (0 if it couldn't start). */
    val startPage: () -> Int,
    val stopPage: () -> Unit,
    val sameWifiIp: () -> String?,
    val startHotspot: () -> Unit,
    val locationOff: () -> Boolean,
    val openLocationSettings: () -> Unit,
    val close: () -> Unit,
)

/** The Wi-Fi code a phone camera understands ("join this network"). */
fun wifiCode(h: HotspotInfo): String {
    fun esc(s: String) = s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace(":", "\\:").replace("\"", "\\\"")
    val type = when (h.security) { "open" -> "nopass"; "wpa3" -> "SAE"; else -> "WPA" }
    return if (type == "nopass") "WIFI:T:nopass;S:${esc(h.ssid)};;" else "WIFI:T:$type;S:${esc(h.ssid)};P:${esc(h.pass)};;"
}

/** Send PSPPro to a friend's phone, with no internet. */
@Composable
fun SendScreen(hotspot: Hotspot.State, sentCount: Int, actions: SendActions) {
    var byCode by remember { mutableStateOf(false) }
    var port by remember { mutableStateOf(0) }
    var ip by remember { mutableStateOf<String?>(null) }
    var useHotspot by remember { mutableStateOf(false) }

    fun back() { if (byCode) { byCode = false; actions.stopPage(); useHotspot = false } else actions.close() }
    BackHandler { back() }

    LinkFrame("Send PSPPro", ::back) {
        if (!byCode) Column {
            Text("Your friend doesn't need PSPPro or the internet to get it — it comes straight from your phone.", color = Pal.Muted, fontSize = 14.sp, lineHeight = 20.sp)
            Spacer(Modifier.height(16.dp))
            BigCard(Icons.Rounded.Share, "Send the app file", "Quick Share, Bluetooth or any app on your phone that can send files", primary = true, onClick = actions.share)
            Spacer(Modifier.height(12.dp))
            BigCard(Icons.Rounded.QrCode2, "Friend scans a code", "They point their camera at your screen and download PSPPro from your phone", primary = false) {
                byCode = true; port = actions.startPage(); ip = actions.sameWifiIp()
            }
            Spacer(Modifier.height(18.dp))
            Text(
                "Their phone may ask to allow installing apps from Files, Quick Share or the browser. That's normal for apps that don't come from the Play Store.",
                color = Pal.Faint, fontSize = 12.sp, lineHeight = 17.sp
            )
        } else Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // Keep checking the address: joining a hotspot or Wi-Fi changes it.
            LaunchedEffect(useHotspot, hotspot) {
                while (true) {
                    ip = if (useHotspot) (hotspot as? Hotspot.State.On)?.info?.ip else actions.sameWifiIp()
                    delay(2000)
                }
            }
            val on = hotspot as? Hotspot.State.On
            when {
                port == 0 -> Problem("The page couldn't start. Use \"Send the app file\" instead.") {
                    PrimaryButton("Send the app file", Icons.Rounded.Share, actions.share, Modifier.fillMaxWidth())
                }
                useHotspot && on != null -> {
                    StepCode(1, "Your friend scans this to join your hotspot", wifiCode(on.info))
                    Spacer(Modifier.height(14.dp))
                    StepCode(2, "Then this to download PSPPro", "http://${on.info.ip}:$port/")
                }
                useHotspot && hotspot is Hotspot.State.Failed -> Problem(
                    if (actions.locationOff()) "Android needs Location switched on to make a hotspot (PSPPro never reads where you are)." else hotspot.reason
                ) {
                    if (actions.locationOff()) GlassButton("Location settings", null, actions.openLocationSettings, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    PrimaryButton("Try again", null, actions.startHotspot, Modifier.fillMaxWidth())
                }
                useHotspot -> Text("Making a private hotspot…", color = Pal.Muted, fontSize = 15.sp, modifier = Modifier.padding(30.dp))
                ip != null -> {
                    StepCode(null, "Your friend scans this with their camera", "http://$ip:$port/")
                    Spacer(Modifier.height(12.dp))
                    Text("Their phone must be on the same Wi-Fi as yours.", color = Pal.Muted, fontSize = 13.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    GlassButton("Not on the same Wi-Fi? Make a hotspot", Icons.Rounded.WifiTethering, { useHotspot = true; actions.startHotspot() }, Modifier.fillMaxWidth())
                }
                else -> Problem("You're not on Wi-Fi. PSPPro can make a private hotspot for your friend's phone to join — no internet goes through it.") {
                    PrimaryButton("Make a hotspot", Icons.Rounded.WifiTethering, { useHotspot = true; actions.startHotspot() }, Modifier.fillMaxWidth())
                }
            }
            if (sentCount > 0) {
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = Pal.Success, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Sent to $sentCount phone${if (sentCount == 1) "" else "s"}", color = Pal.Success, fontSize = 15.sp, fontWeight = FontWeight(600))
                }
            }
            Spacer(Modifier.height(16.dp))
            Text("The page closes when you leave this screen.", color = Pal.Faint, fontSize = 12.sp)
        }
    }
}

@Composable
private fun StepCode(step: Int?, title: String, code: String) {
    val accent = LocalAccent.current
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(26.dp), strong = true).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (step != null) {
                Box(Modifier.size(24.dp).clip(CircleShape).background(accent.main), contentAlignment = Alignment.Center) {
                    Text("$step", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight(700))
                }
                Spacer(Modifier.width(10.dp))
            }
            Text(title, color = Pal.Text, fontSize = 15.sp, fontWeight = FontWeight(700))
        }
        Spacer(Modifier.height(12.dp))
        Box(
            Modifier.widthIn(max = 230.dp).fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(18.dp)).background(Color.White).padding(10.dp),
        ) { QrImage(code, Modifier.fillMaxSize()) }
        if (code.startsWith("http")) {
            Spacer(Modifier.height(8.dp))
            Text(code, color = Pal.Muted, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
        }
    }
}
