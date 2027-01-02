package com.ra.petik.core.audio.capture

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.util.Log
import androidx.annotation.Keep
import androidx.tracing.trace
import com.ra.petik.BuildConfig

class OboeAudioSource(private val context: Context) : AudioSource {
    private var handle = 0L
    private var fallback: Microphone? = null
    override val backend get() = fallback?.backend ?: "Oboe"

    override fun start(): Int {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            throw SecurityException()
        }
        val manager = context.getSystemService(AudioManager::class.java)
        val raw = manager.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"
        val config = IntArray(3)
        try {
            System.loadLibrary("petik_input")
            handle = trace("Petik.input.Oboe") { OboeBridge.open(raw, config) }
            if (handle != 0L) {
                if (BuildConfig.DEBUG) {
                    Log.d(TAG, "Oboe rate=${config[0]} exclusive=${config[1] == 1} lowLatency=${config[2] == 1}")
                }
                return config[0]
            }
            Log.w(TAG, "Oboe open failed (${config[0]}), falling back to AudioRecord")
        } catch (_: UnsatisfiedLinkError) {
            Log.w(TAG, "Oboe native library unavailable, falling back to AudioRecord")
        }
        val input = Microphone(context)
        fallback = input
        return input.start()
    }

    override fun read(buffer: ShortArray, offset: Int): Int {
        fallback?.let { return it.read(buffer, offset) }
        val count = trace("Petik.read") { OboeBridge.read(handle, buffer, offset) }
        if (count < 0) {
            Log.w(TAG, "Oboe stream interrupted ($count)")
            throw RecorderLost()
        }
        return count
    }

    override fun endNanos() = fallback?.endNanos() ?: OboeBridge.endNanos(handle)

    // Signal the reader first. AudioCoordinator joins it before releasing the native handle.
    override fun stop() {
        fallback?.stop()
        if (handle != 0L) OboeBridge.stop(handle)
    }

    override fun close() {
        fallback?.close()
        fallback = null
        if (handle != 0L) {
            OboeBridge.close(handle)
            handle = 0L
        }
    }

    private companion object {
        const val TAG = "Petik.audio"
    }
}

@Keep
private object OboeBridge {
    external fun open(unprocessed: Boolean, config: IntArray): Long
    external fun read(handle: Long, buffer: ShortArray, offset: Int): Int
    external fun endNanos(handle: Long): Long
    external fun stop(handle: Long)
    external fun close(handle: Long)
}
