package com.ra.petik.core.audio.manager

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.tracing.trace
import com.ra.petik.BuildConfig
import com.ra.petik.core.audio.capture.AudioSource
import com.ra.petik.core.audio.capture.RecorderLost
import com.ra.petik.core.audio.playback.ReferencePlayer
import com.ra.petik.core.dsp.detector.Pitch
import com.ra.petik.core.dsp.detector.PitchDetector
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

// Borrowed for the duration of emit only, like the PCM blocks used by the visualizer.
class FrameTiming(val backend: String) {
    var capturedEnd = 0L
        internal set
    var received = 0L
        internal set
    var analyzed = 0L
        internal set
}

@Singleton
class AudioCoordinator @Inject constructor(
    private val sources: Provider<AudioSource>,
    private val detectors: Provider<PitchDetector>,
    private val player: ReferencePlayer,
    @param:ApplicationContext private val context: Context,
) {
    // A cancelled owner keeps the lock until both workers and hardware have stopped.
    private val device = Mutex()

    suspend fun listen(
        sensitivity: Int?,
        graph: ((ShortArray, Long) -> Unit)?,
        emit: suspend (Pitch?, Long, FrameTiming?) -> Unit,
    ) = device.withLock {
        withContext(Dispatchers.IO) {
            try {
                sources.get().use { capture(it, sensitivity, graph, emit) }
            } catch (_: RecorderLost) {
                ensureActive()
                emit(null, 0, null)
                sources.get().use { capture(it, sensitivity, graph, emit) }
            }
        }
    }

    suspend fun play(frequency: Double) = device.withLock {
        withContext(Dispatchers.IO) {
            try {
                player.play(frequency)
            } finally {
                // Keep the microphone closed through the speaker tail.
                withContext(NonCancellable) { delay(150) }
            }
        }
    }

    suspend fun confirm(vibration: Boolean, sound: Boolean) = device.withLock {
        withContext(Dispatchers.IO) {
            try {
                if (vibration) {
                    @Suppress("DEPRECATION")
                    context.getSystemService(Vibrator::class.java)?.vibrate(
                        VibrationEffect.createOneShot(28, VibrationEffect.DEFAULT_AMPLITUDE)
                    )
                }
                if (sound) withTimeoutOrNull(85) { player.play(880.0) }
            } catch (_: SecurityException) {
                // Vibration may be disabled by the device.
            } catch (_: IllegalArgumentException) {
                // The output format may be unsupported.
            } catch (_: IOException) {
                // A rejected optional cue does not invalidate a successful measurement.
            } catch (_: IllegalStateException) {
                // Audio output may disappear while the cue is starting.
            } finally {
                withContext(NonCancellable) { delay(180) }
            }
        }
    }

    private class Block(size: Int) {
        val samples = ShortArray(size)
        var index = 0L
        var endNanos = 0L
        var received = 0L
        var capturedEnd = 0L
    }

    private suspend fun capture(
        source: AudioSource,
        sensitivity: Int?,
        graph: ((ShortArray, Long) -> Unit)?,
        emit: suspend (Pitch?, Long, FrameTiming?) -> Unit,
    ) = coroutineScope {
        val rate = source.start()
        val timing = if (BuildConfig.DEBUG) FrameTiming(source.backend) else null
        val detector = detectors.get()
        detector.reset(rate, sensitivity)
        val free = Channel<Block>(26)
        val ready = Channel<Block>(26)
        repeat(26) { free.trySend(Block(rate / 100)) }
        val reader = launch(Dispatchers.IO) {
            var index = 0L
            var clock = 0L
            while (isActive) {
                // If analysis falls behind, recycle the oldest queued block. A gap resets YIN.
                val block = free.tryReceive().getOrNull() ?: ready.tryReceive().getOrNull() ?: free.receive()
                readBlock(source, block.samples)
                val now = System.nanoTime()
                if (timing != null) {
                    block.received = now
                    block.capturedEnd = source.endNanos()
                }
                // Date consecutive blocks by sample count. A stalled read can span a gap,
                // so discard that block rather than joining two partial measurements.
                clock = if (clock == 0L) now else clock + 10_000_000L
                if (now - clock > 20_000_000L) {
                    index++
                    clock = now
                    free.send(block)
                    continue
                }
                block.index = index++
                block.endNanos = clock
                ready.send(block)
            }
        }
        try {
            withContext(Dispatchers.Default) {
                var expected = 0L
                for (block in ready) {
                    ensureActive()
                    if (block.index != expected) {
                        detector.reset(rate, sensitivity)
                        graph?.invoke(block.samples, 0)
                        emit(null, 0, null)
                    }
                    expected = block.index + 1
                    val pitch = trace("Petik.YIN") { detector.process(block.samples) }
                    if (timing != null) {
                        timing.received = block.received
                        timing.capturedEnd = block.capturedEnd
                        timing.analyzed = System.nanoTime()
                    }
                    val time = block.endNanos
                    graph?.invoke(block.samples, time)
                    free.send(block)
                    if (pitch != null) emit(pitch, time, timing)
                }
            }
        } finally {
            reader.cancel()
            source.stop()
        }
    }

    private suspend fun readBlock(source: AudioSource, buffer: ShortArray) {
        var offset = 0
        var retries = 0
        while (offset < buffer.size) {
            currentCoroutineContext().ensureActive()
            val read = source.read(buffer, offset)
            if (read == 0) {
                if (++retries > 10) throw IOException("Stalled input")
                delay(10)
            } else {
                offset += read
                retries = 0
            }
        }
    }
}
