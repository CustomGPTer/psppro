package uk.jj.psppro.ui.library

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.util.LruCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.jj.psppro.data.Game
import uk.jj.psppro.data.Library
import uk.jj.psppro.engine.EngineBridge

/**
 * Plays the highlighted game's own preview tune (its SND0), quietly, the way the PSP menu did.
 * Never plays when the phone is on silent or vibrate.
 */
object PreviewMusic {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val cache = LruCache<String, Pair<Int, ShortArray>>(3)
    private var job: Job? = null
    private var track: AudioTrack? = null
    private var playingKey: String? = null
    private const val VOLUME = 0.32f

    fun play(context: Context, game: Game?) {
        if (game?.key == playingKey) return
        stop()
        if (game == null || !game.hasSound) return
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (am.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        playingKey = game.key
        val app = context.applicationContext
        job = scope.launch {
            delay(650)  // Only when the user settles on a game, not while sweeping past.
            val pcm = withContext(Dispatchers.Default) {
                cache.get(game.key) ?: run {
                    val f = Library.get(app).soundFile(game.key)
                    if (!f.exists()) return@run null
                    EngineBridge.tune(f.readBytes())?.also { cache.put(game.key, it) }
                }
            } ?: return@launch
            val (rate, samples) = pcm
            val t = withContext(Dispatchers.Default) {
                try {
                    AudioTrack.Builder()
                        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                        .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .setBufferSizeInBytes(samples.size * 2)
                        .build().also {
                            it.write(samples, 0, samples.size)
                            it.setLoopPoints(0, samples.size / 2, -1)
                        }
                } catch (_: Throwable) { null }
            } ?: return@launch
            track = t
            t.setVolume(0f)
            t.play()
            // Fade in.
            for (i in 1..20) { t.setVolume(VOLUME * i / 20f); delay(40) }
        }
    }

    fun stop() {
        job?.cancel(); job = null
        playingKey = null
        val t = track ?: return
        track = null
        scope.launch {
            try {
                for (i in 19 downTo 0) { t.setVolume(VOLUME * i / 20f); delay(20) }
                t.stop()
            } catch (_: Throwable) { }
            t.release()
        }
    }
}
