package uk.jj.psppro.net

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uk.jj.psppro.data.PlayerName
import uk.jj.psppro.lock.AppLock
import uk.jj.psppro.ui.together.wifiCode
import java.net.HttpURLConnection
import java.net.URL

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LinkTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test fun inviteRoundTrip() {
        val a = Invite("ULUS10391", "Monster Hunter Freedom Unite & More", "192.168.49.1", "AndroidShare_4821", "p@ss;word:1", "wpa2", "Jon")
        val b = Invite.parse(a.toUri())
        assertEquals(a.copy(title = a.title.take(60)), b)
        val wifi = Invite("ULES01234", "Neon", "10.0.0.7")
        val c = Invite.parse(wifi.toUri())!!
        assertFalse(c.usesHotspot)
        assertEquals("10.0.0.7", c.ip)
    }

    @Test fun inviteRejectsAnythingElse() {
        assertNull(Invite.parse("https://example.com/play?ip=192.168.1.2&id=X"))
        assertNull(Invite.parse("psppro://play?v=1&id=ULUS10391&ip=8.8.8.8"))      // internet address
        assertNull(Invite.parse("psppro://play?v=1&id=ULUS10391&ip=192.168.1"))    // malformed
        assertNull(Invite.parse("psppro://play?v=1&ip=192.168.1.4"))              // no game
        assertNull(Invite.parse("WIFI:T:WPA;S:x;P:y;;"))
        assertNull(Invite.parse(""))
    }

    @Test fun privateAddresses() {
        listOf("192.168.0.1", "10.1.2.3", "172.16.0.9", "172.31.255.254").forEach { assertTrue(it, LocalIp.isPrivateV4(it)) }
        listOf("8.8.8.8", "172.32.0.1", "100.64.0.1", "192.169.0.1", "256.1.1.1", "1.2.3", "a.b.c.d", "127.0.0.1").forEach { assertFalse(it, LocalIp.isPrivateV4(it)) }
    }

    @Test fun names() {
        assertEquals("Jon_J", PlayerName.clean("Jon J"))
        assertEquals("", PlayerName.clean("Jo"))
        assertEquals("ABCDEFGHIJKLMNOP", PlayerName.clean("ABCDEFGHIJKLMNOPQRS"))
        assertEquals("Zoe", PlayerName.clean("Zoë!e").take(3))
    }

    @Test fun macs() {
        repeat(50) {
            val m = Link.randomMac()
            assertTrue(m, Link.validMac(m))
            val first = m.substring(0, 2).toInt(16)
            assertEquals("locally administered, unicast", 0x02, first and 0x03)
        }
        assertFalse(Link.validMac("00:00:00:00:00:00"))
        assertFalse(Link.validMac("zz:00:00:00:00:00"))
    }

    @Test fun wifiCodes() {
        assertEquals("WIFI:T:WPA;S:Android\\;Share;P:a\\:b\\,c;;", wifiCode(HotspotInfo("Android;Share", "a:b,c", "wpa2", "192.168.49.1")))
        assertEquals("WIFI:T:nopass;S:Open;;", wifiCode(HotspotInfo("Open", "", "open", "192.168.49.1")))
        assertEquals("WIFI:T:SAE;S:X;P:y;;", wifiCode(HotspotInfo("X", "y", "wpa3", "192.168.49.1")))
    }

    @Test fun lockAwayRule() {
        val t = 1_000_000_000L
        assertFalse(AppLock.away(t, t + 59_000, 60))
        assertTrue(AppLock.away(t, t + 61_000, 60))
        assertFalse("grace for app <-> game", AppLock.away(t, t + 2_000, 0))
        assertTrue(AppLock.away(t, t + 4_000, 0))
        assertTrue("never seen", AppLock.away(0, t, 300))
        assertTrue("clock went back", AppLock.away(t, t - 3_600_000, 300))
    }

    @Test fun pinCheckAndThrottle() {
        AppLock.setPin(ctx, "4815")
        assertTrue(AppLock.hasPin(ctx))
        assertEquals(4, AppLock.pinLength(ctx))
        assertEquals(AppLock.Check.Ok, AppLock.check(ctx, "4815"))
        assertEquals(AppLock.Check.Wrong(4), AppLock.check(ctx, "0000"))
        repeat(3) { AppLock.check(ctx, "1111") }
        val r = AppLock.check(ctx, "2222")
        assertTrue(r is AppLock.Check.Wait && r.seconds == 30)
        // Even the right PIN waits now.
        assertTrue(AppLock.check(ctx, "4815") is AppLock.Check.Wait)
        assertFalse(java.io.File(ctx.noBackupFilesDir, "lock.json").readText().contains("4815"))
        AppLock.clear(ctx)
        assertFalse(AppLock.hasPin(ctx))
    }

    @Test fun sendPage() {
        val port = AppSender.start(ctx)
        try {
            assertTrue(port > 0)
            val apk = AppSender.apkCopy(ctx)
            val page = URL("http://127.0.0.1:$port/").openConnection() as HttpURLConnection
            assertEquals(200, page.responseCode)
            val html = page.inputStream.readBytes().toString(Charsets.UTF_8)
            assertTrue(html.contains("Download PSPPro"))
            val file = URL("http://127.0.0.1:$port/PSPPro.apk").openConnection() as HttpURLConnection
            assertEquals(200, file.responseCode)
            assertEquals("application/vnd.android.package-archive", file.contentType)
            assertTrue(file.inputStream.readBytes().contentEquals(apk.readBytes()))
            val nope = URL("http://127.0.0.1:$port/../etc/passwd").openConnection() as HttpURLConnection
            assertEquals(404, nope.responseCode)
            Thread.sleep(200)
            assertEquals(1, AppSender.sent)
        } finally { AppSender.stop(ctx) }
    }
}
