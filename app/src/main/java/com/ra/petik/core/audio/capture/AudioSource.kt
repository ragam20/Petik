package com.ra.petik.core.audio.capture

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioRecordingConfiguration
import android.media.AudioRouting
import android.media.AudioTimestamp
import android.media.MediaRecorder.AudioSource as Source
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.tracing.trace
import java.io.Closeable
import java.io.IOException

interface AudioSource : Closeable {
    val backend: String
    fun start(): Int
    fun read(buffer: ShortArray, offset: Int): Int
    // Monotonic timestamp just past the last frame read, or zero when unavailable.
    fun endNanos(): Long
    fun stop()
}

class RecorderLost : IOException()

class Microphone(private val context: Context) : AudioSource {
    override val backend = "AudioRecord"
    private var recorder: AudioRecord? = null
    private val stamp = AudioTimestamp()
    private var framesRead = 0L
    private var route: Int? = null
    @Volatile private var routeChanged = false
    @Volatile private var silenced = false
    private val routeListener = AudioRouting.OnRoutingChangedListener {
        val current = it.routedDevice?.id
        if (route != null && route != current) routeChanged = true
        route = current
    }
    private val recordingCallback = object : AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(configs: List<AudioRecordingConfiguration>) {
            if (Build.VERSION.SDK_INT >= 29) silenced = configs.any { it.isClientSilenced }
        }
    }

    override fun start(): Int {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            throw SecurityException()
        }
        val manager = context.getSystemService(AudioManager::class.java)
        val sources = buildList {
            if (manager.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true") {
                add(Source.UNPROCESSED)
            }
            add(Source.VOICE_RECOGNITION)
            add(Source.MIC)
        }
        val channel = AudioFormat.CHANNEL_IN_MONO
        val format = AudioFormat.ENCODING_PCM_16BIT
        for (rate in intArrayOf(48_000, 44_100)) {
            val minimum = AudioRecord.getMinBufferSize(rate, channel, format)
            if (minimum <= 0) continue
            val bytes = maxOf((minimum + 1) / 2, 4 * (rate / 100)) * 2
            for (source in sources) {
                val input = try {
                    AudioRecord(source, rate, channel, format, bytes)
                } catch (_: IllegalArgumentException) {
                    continue
                }
                var watching = false
                try {
                    if (input.state != AudioRecord.STATE_INITIALIZED || input.sampleRate != rate) continue
                    if (Build.VERSION.SDK_INT >= 29) {
                        input.registerAudioRecordingCallback(context.mainExecutor, recordingCallback)
                        watching = true
                    }
                    trace("Petik.input.$source.$rate") { input.startRecording() }
                    if (input.recordingState != AudioRecord.RECORDSTATE_RECORDING) continue
                    route = input.routedDevice?.id
                    input.addOnRoutingChangedListener(routeListener, Handler(Looper.getMainLooper()))
                    recorder = input
                    framesRead = 0L
                    return input.sampleRate
                } catch (_: IllegalStateException) {
                    // Try the next source only after releasing this one.
                } finally {
                    if (recorder == null) {
                        if (Build.VERSION.SDK_INT >= 29 && watching) input.unregisterAudioRecordingCallback(recordingCallback)
                        input.release()
                    }
                }
            }
        }
        throw IOException("Audio input unavailable")
    }

    override fun read(buffer: ShortArray, offset: Int): Int {
        val input = checkNotNull(recorder)
        if (routeChanged) throw RecorderLost()
        if (silenced) throw IOException("Audio input silenced")
        val count = trace("Petik.read") { input.read(buffer, offset, buffer.size - offset, AudioRecord.READ_BLOCKING) }
        if (count == AudioRecord.ERROR_DEAD_OBJECT) throw RecorderLost()
        if (count < 0) throw IOException("Audio input error $count")
        framesRead += count
        return count
    }

    override fun endNanos(): Long {
        val input = checkNotNull(recorder)
        if (input.getTimestamp(stamp, AudioTimestamp.TIMEBASE_MONOTONIC) != AudioRecord.SUCCESS) return 0L
        return stamp.nanoTime + (framesRead - stamp.framePosition) * 1_000_000_000L / input.sampleRate
    }

    override fun stop() {
        val input = recorder ?: return
        if (input.recordingState == AudioRecord.RECORDSTATE_RECORDING) input.stop()
    }

    override fun close() {
        val input = recorder ?: return
        recorder = null
        try {
            input.removeOnRoutingChangedListener(routeListener)
            if (Build.VERSION.SDK_INT >= 29) input.unregisterAudioRecordingCallback(recordingCallback)
        } finally {
            input.release()
        }
    }
}
