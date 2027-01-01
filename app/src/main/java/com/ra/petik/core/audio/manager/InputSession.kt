package com.ra.petik.core.audio.manager

import android.os.SystemClock
import com.ra.petik.core.datastore.PetikSettings
import com.ra.petik.core.dsp.detector.Pitch
import com.ra.petik.core.dsp.detector.Signal
import com.ra.petik.core.tuning.model.StringTarget
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class InputSession @Inject constructor(private val audio: AudioCoordinator) {
    private var timeoutMs = 120_000L
    private var remainingMs = timeoutMs
    private var deadlineMs: Long? = null

    fun userActivity() {
        remainingMs = timeoutMs
        if (deadlineMs != null) deadlineMs = SystemClock.elapsedRealtime() + timeoutMs
    }

    fun suspendTimer() {
        deadlineMs?.let { remainingMs = (it - SystemClock.elapsedRealtime()).coerceAtLeast(0) }
        deadlineMs = null
    }

    // Returning normally means the idle deadline expired. Cancelling the caller stops both jobs.
    suspend fun listen(
        settings: PetikSettings,
        graph: ((ShortArray, Long) -> Unit)? = null,
        onFrame: (Pitch?, Long, FrameTiming?) -> Unit,
    ) = coroutineScope {
        val timeout = settings.idleMinutes * 60_000L
        if (timeoutMs != timeout) remainingMs = timeout
        timeoutMs = timeout
        deadlineMs = if (timeout == 0L) null else SystemClock.elapsedRealtime() + remainingMs
        var awaitingNote = true
        val input = launch {
            audio.listen(settings.sensitivity.takeUnless { settings.sensitivityAuto }, graph) { pitch, time, timing ->
                withContext(Dispatchers.Main.immediate) {
                    if (pitch == null || pitch.signal == Signal.Quiet || pitch.attack) awaitingNote = true
                    if (awaitingNote && pitch?.signal == Signal.Periodic) {
                        userActivity()
                        awaitingNote = false
                    }
                    onFrame(pitch, time, timing)
                }
            }
        }
        if (timeout == 0L) input.join()
        while (true) {
            val left = (deadlineMs ?: break) - SystemClock.elapsedRealtime()
            if (left <= 0) break
            delay(left)
        }
        input.cancelAndJoin()
    }

    suspend fun play(target: StringTarget, a4Hz: Int) = audio.play(target.frequency(a4Hz))

    suspend fun confirm(settings: PetikSettings) = audio.confirm(settings.vibration, settings.sound)
}
