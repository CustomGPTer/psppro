package uk.jj.psppro.ui.opening

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** A soft two-note bell made on the phone (no sound files, nothing downloaded). */
object Chime {
    private const val RATE = 44100

    fun render(): ShortArray {
        val seconds = 1.8f
        val n = (RATE * seconds).toInt()
        val out = FloatArray(n)
        // Two bell strikes a fifth apart, each with inharmonic partials like a real bell.
        addBell(out, 0, 659.25f, 0.55f)      // E5
        addBell(out, (RATE * 0.11f).toInt(), 987.77f, 0.42f) // B5
        // Warm pad underneath.
        for (i in out.indices) {
            val tt = i / RATE.toFloat()
            val env = (tt / 0.25f).coerceAtMost(1f) * exp(-tt * 1.6f)
            out[i] += 0.06f * env * (sin(2 * PI * 329.63 * tt) + 0.6 * sin(2 * PI * 493.88 * tt)).toFloat()
        }
        var peak = 0f
        out.forEach { if (kotlin.math.abs(it) > peak) peak = kotlin.math.abs(it) }
        val gain = if (peak > 0f) 0.5f / peak else 0f
        return ShortArray(n) { i ->
            // Short fade-out at the end avoids a click.
            val tail = ((n - i) / (RATE * 0.05f)).coerceAtMost(1f)
            (out[i] * gain * tail * Short.MAX_VALUE).toInt().toShort()
        }
    }

    private fun addBell(out: FloatArray, start: Int, f: Float, level: Float) {
        val partials = floatArrayOf(1f, 2.0f, 2.76f, 4.07f, 5.4f)
        val amps = floatArrayOf(1f, 0.45f, 0.30f, 0.16f, 0.08f)
        val decays = floatArrayOf(2.2f, 3.0f, 4.2f, 5.5f, 7f)
        for (i in start until out.size) {
            val tt = (i - start) / RATE.toFloat()
            val attack = (tt / 0.004f).coerceAtMost(1f)
            var v = 0f
            for (p in partials.indices) {
                v += amps[p] * exp(-tt * decays[p]) * sin(2.0 * PI * f * partials[p] * tt).toFloat()
            }
            out[i] += level * attack * v
        }
    }

    suspend fun play(context: Context) = withContext(Dispatchers.Default) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (am.ringerMode != AudioManager.RINGER_MODE_NORMAL) return@withContext
        val pcm = render()
        try {
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(pcm.size * 2)
                .build()
            track.write(pcm, 0, pcm.size)
            track.setVolume(0.6f)
            track.play()
            kotlinx.coroutines.delay(2000)
            track.release()
        } catch (_: Throwable) {
            // Sound is a nicety; never let it stop the app opening.
        }
    }
}
