package com.ra.petik.common.views

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ra.petik.core.audio.manager.InputSession
import com.ra.petik.core.datastore.PetikSettings
import com.ra.petik.core.tuning.engine.NoteCapture
import com.ra.petik.core.tuning.engine.Reading
import com.ra.petik.core.tuning.engine.nearest
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class MicrophoneAccess { Request, Denied, Settings, Missing, Granted, Failed }

data class NoteInputState(
    val reading: Reading? = null,
    val stable: Boolean = false,
    val failed: Boolean = false,
    val idle: Boolean = false,
)

@HiltViewModel
class NoteInputViewModel @Inject constructor(private val input: InputSession) : ViewModel() {
    private val state = MutableStateFlow(NoteInputState())
    val ui = state.asStateFlow()
    private var reader: Job? = null
    private var revision = 0L

    fun start(settings: PetikSettings, capture: Boolean): Long {
        stop()
        val token = revision
        val window = if (capture) NoteCapture(settings.holdMs) else null
        input.userActivity()
        reader = viewModelScope.launch {
            try {
                input.listen(settings) { pitch, time, _ ->
                    if (token != revision || state.value.stable) return@listen
                    val note = pitch?.nearest(settings.a4Hz)
                    val stable = window?.stable(note, time, pitch?.attack == true) == true
                    state.value = NoteInputState(note, stable)
                    if (stable) reader?.cancel()
                }
                if (token == revision) state.value = NoteInputState(idle = true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (token == revision) state.value = NoteInputState(failed = true)
            }
        }
        return token
    }

    fun stop(token: Long = revision) {
        if (token != revision) return
        revision++
        reader?.cancel()
        input.suspendTimer()
        state.value = NoteInputState()
    }
}
