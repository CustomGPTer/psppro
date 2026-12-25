package uk.jj.psppro.net

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import uk.jj.psppro.MainActivity
import uk.jj.psppro.R

/**
 * Keeps PSPPro's library side running while its hotspot (or the app-sending page) is in use,
 * so Android can't close it in the middle of a two-phone game. Shows a notification with Stop.
 */
class HotspotService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            Hotspot.stop(this)
            AppSender.stop()
            stopSelf()
            return START_NOT_STICKY
        }
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Two phones", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shown while PSPPro's hotspot is on for another phone"
                setShowBadge(false)
            })
        }
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, HotspotService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_link)
            .setContentTitle("PSPPro hotspot is on")
            .setContentText("For your friend's phone. No internet goes through it.")
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Stop", stop).build())
            .build()
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            else startForeground(ID, n)
        } catch (_: Exception) {
            // Android refused (rare): the hotspot still works while PSPPro is on screen.
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        stopSelf()
    }

    companion object {
        private const val CHANNEL = "two_phones"
        private const val ID = 4401
        private const val ACTION_STOP = "uk.jj.psppro.STOP_HOTSPOT"

        fun start(context: Context) {
            try { context.startForegroundService(Intent(context, HotspotService::class.java)) } catch (_: Exception) { }
        }

        fun stop(context: Context) {
            if (Hotspot.state is Hotspot.State.On || Hotspot.state is Hotspot.State.Starting || AppSender.running) return
            try { context.stopService(Intent(context, HotspotService::class.java)) } catch (_: Exception) { }
        }
    }
}
