package com.ra.petik.core.audio.playback

import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import kotlin.math.PI
import kotlin.math.sin

class ReferencePlayer @Inject constructor(private val manager: AudioManager) {
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    suspend fun play(hz: Double) {
        val interrupted = AtomicBoolean()
        val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener { if (it < 0) interrupted.set(true) }
            .build()
        if (manager.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            throw IOException("Audio focus unavailable")
        }
        try {
            val rate = 48_000
            val channel = AudioFormat.CHANNEL_OUT_MONO
            val pcm = AudioFormat.ENCODING_PCM_16BIT
            val minimum = AudioTrack.getMinBufferSize(rate, channel, pcm)
            if (minimum <= 0) throw IOException("Audio output unavailable")
            val track = AudioTrack.Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(AudioFormat.Builder().setSampleRate(rate)
                    .setEncoding(pcm).setChannelMask(channel).build())
                .setBufferSizeInBytes(maxOf(minimum, rate / 100 * 4))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            try {
                track.play()
                val buffer = ShortArray(rate / 100)
                val step = 2 * PI * hz / rate
                var phase = 0.0
                var gain = 0.0
                val job = currentCoroutineContext()
                do {
                    val fadeOut = !job.isActive || interrupted.get()
                    val ramp = (if (fadeOut) -1.0 else 1.0) / buffer.size
                    for (i in buffer.indices) {
                        gain = (gain + ramp).coerceIn(0.0, 1.0)
                        buffer[i] = (sin(phase) * 9000.0 * gain).toInt().toShort()
                        phase += step
                        if (phase >= 2 * PI) phase -= 2 * PI
                    }
                    var written = 0
                    while (written < buffer.size) {
                        val count = track.write(buffer, written, buffer.size - written, AudioTrack.WRITE_BLOCKING)
                        if (count <= 0) throw IOException("Audio output error $count")
                        written += count
                    }
                } while (!fadeOut)
                track.stop()
            } finally {
                track.release()
            }
        } finally {
            manager.abandonAudioFocusRequest(focus)
        }
    }
}
