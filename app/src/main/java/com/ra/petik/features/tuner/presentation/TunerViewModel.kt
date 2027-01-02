package com.ra.petik.features.tuner.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tracing.trace
import com.ra.petik.BuildConfig
import com.ra.petik.common.views.MicrophoneAccess
import com.ra.petik.core.audio.manager.InputSession
import com.ra.petik.core.datastore.PetikSettings
import com.ra.petik.core.datastore.SettingsStore
import com.ra.petik.core.dsp.fft.SignalGraph
import com.ra.petik.core.tuning.engine.Selection
import com.ra.petik.core.tuning.engine.TuningSession
import com.ra.petik.core.tuning.model.*
import com.ra.petik.core.tuning.repository.TuningRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@HiltViewModel
class TunerViewModel @Inject constructor(
    private val service: InputSession,
    private val repository: TuningRepository,
    private val store: SettingsStore,
) : ViewModel() {
    private val state = MutableStateFlow(TunerUiState())
    private val latency = if (BuildConfig.DEBUG) ReadingLatency() else null
    val ui = state.asStateFlow()
    private lateinit var session: TuningSession
    private var owner: AudioScreen? = null
    private var lease = 0L
    private var revision = 0L
    private var job: Job? = null
    private var custom: List<CustomTuning> = emptyList()

    init {
        viewModelScope.launch {
            combine(
                repository.catalog,
                store.settings.catch { emit(PetikSettings()) },
                repository.calibrations.catch { emit(emptyMap()) },
                repository.customPresets().map<List<CustomTuning>, List<CustomTuning>?> { it }.catch { emit(null) },
            ) { catalog, settings, overrides, personal ->
                val current = state.value
                val before = current.settings
                val active = current.setup
                val previous = custom.find { it.key == active.key }
                if (personal != null) custom = personal
                val data = custom.find { it.key == active.key }?.data
                val standard = catalog.standard.setup(overrides[TuningCatalog.standardKey] ?: settings.a4Hz)
                val setup = when {
                    !current.ready -> standard
                    active.key.kind == "builtin" -> active.copy(a4Hz = overrides[active.key] ?: settings.a4Hz)
                    personal == null -> active
                    data == null -> standard
                    else -> data.setup(active.key.id, settings.a4Hz).copy(
                        capo = if (previous?.data?.capo == data.capo) active.capo else data.capo,
                    )
                }
                state.value = current.copy(settings = settings, calibrations = overrides, fallback = catalog.limited)
                val restart = !current.ready || before.toleranceCents != settings.toleranceCents ||
                    before.holdMs != settings.holdMs
                applyPreset(setup, reset = restart)
                val inputChanged = before.sensitivity != settings.sensitivity ||
                    before.sensitivityAuto != settings.sensitivityAuto || before.idleMinutes != settings.idleMinutes
                if (!restart && inputChanged) reconcile()
                state.value = state.value.copy(ready = true)
            }.collect()
        }
    }

    // Called only by a resumed destination. An old lifecycle callback cannot stop its successor.
    fun resume(screen: AudioScreen, access: MicrophoneAccess): Long {
        owner = screen
        state.value = state.value.copy(microphone = access)
        reconcile()
        return ++lease
    }

    fun leave(token: Long) {
        if (lease != token) return
        owner = null
        reconcile()
    }

    fun permissionChanged(access: MicrophoneAccess) {
        if (owner == AudioScreen.Tuner && state.value.microphone != access) {
            state.value = state.value.copy(microphone = access)
            reconcile()
        }
    }

    fun applyPreset(setup: TuningSetup, guided: Boolean = false, reset: Boolean = false) {
        val current = state.value
        if (!reset && current.setup.sameSession(setup)) {
            if (guided && !current.session.complete) {
                session.guide(emptySet(), current.session.mode, current.session.target?.number)
                reconcile()
            }
            state.value = state.value.copy(setup = setup)
            return
        }
        session = TuningSession(setup.targets, setup.a4Hz, current.settings.toleranceCents, current.settings.holdMs)
        if (guided) {
            val changes = setup.changesFrom(current.setup).filter { it.changed }.map { it.to.number }.toSet()
            session.guide(changes, current.session.mode, current.session.target?.number)
        }
        state.value = current.copy(
            setup = setup, session = session.state, lastNeedleCents = null, showProgress = false,
            paused = current.paused.takeUnless { it == PauseReason.Finished },
        )
        reconcile()
    }

    fun restored(a4Hz: Int) {
        state.value = state.value.copy(paused = null)
        applyPreset(TuningSetup(a4Hz = a4Hz), reset = true)
    }

    fun handle(event: TunerUiEvent) {
        service.userActivity()
        when (event) {
            TunerUiEvent.ExitGuide -> session.exitGuide()
            TunerUiEvent.Auto -> {
                if (session.state.mode == Selection.Auto) return
                session.select(Selection.Auto)
            }
            TunerUiEvent.Manual -> {
                if (session.state.mode == Selection.Manual) return
                session.select(Selection.Manual, session.state.target)
            }
            is TunerUiEvent.Select -> {
                if (session.state.mode == Selection.Manual && session.state.target == event.string) return
                session.select(Selection.Manual, event.string)
            }
            TunerUiEvent.TogglePause -> {
                val pause = state.value.paused
                if (session.state.complete) session.recheck()
                state.value = state.value.copy(paused = if (pause == null) PauseReason.User else null)
            }
            TunerUiEvent.RetryInput -> state.value = state.value.copy(microphone = MicrophoneAccess.Granted)
            TunerUiEvent.RetryCatalog -> {
                viewModelScope.launch { repository.retryCatalog() }
                return
            }
            TunerUiEvent.ProgressShown -> {
                state.value = state.value.copy(showProgress = false)
                return
            }
            TunerUiEvent.Recheck -> {
                session.recheck()
                state.value = state.value.copy(paused = null, showProgress = false)
            }
            TunerUiEvent.Finish -> state.value = state.value.copy(paused = PauseReason.Finished, showProgress = false)
            is TunerUiEvent.Play -> {
                if (owner == AudioScreen.Reference) reconcile(event)
                return
            }
            TunerUiEvent.Stop -> Unit
        }
        val switching = event is TunerUiEvent.Select || event == TunerUiEvent.Auto ||
            event == TunerUiEvent.Manual || event == TunerUiEvent.ExitGuide
        reconcile(lastNeedleCents = state.value.lastNeedleCents.takeIf { switching })
    }

    private fun reconcile(tone: TunerUiEvent.Play? = null, lastNeedleCents: Double? = null) {
        val token = ++revision
        latency?.reset()
        job?.cancel()
        service.suspendTimer()
        job = null
        session.interrupt(requirePluck = tone != null)
        state.value = state.value.copy(
            session = session.state, playing = tone?.string?.number, playbackFailed = false,
            measuredHz = null, onReadingDrawn = null, lastNeedleCents = lastNeedleCents, graph = null,
        )
        val listen = owner == AudioScreen.Tuner && state.value.microphone == MicrophoneAccess.Granted &&
            state.value.paused == null && !state.value.showProgress && !session.state.complete
        if (!listen && tone == null) return

        job = viewModelScope.launch {
            try {
                if (tone != null) {
                    service.play(tone.string, tone.a4Hz)
                    if (revision == token) state.value = state.value.copy(playing = null)
                } else {
                    var graph: SignalGraph? = null
                    var points: FloatArray? = null
                    var nextDraw = 0L
                    var config: PetikSettings? = null
                    service.listen(state.value.settings, graph = { block, time ->
                        val settings = state.value.settings
                        if (config != settings) {
                            config = settings
                            graph = if (settings.detail != "advanced" || settings.visualizer == "off") null
                            else SignalGraph(settings.visualizer == "spectrum", when (settings.performance) {
                                "performance" -> 60
                                "battery-saver" -> 15
                                else -> 30
                            })
                            points = null
                        }
                        if (time == 0L) points = null
                        graph?.let { renderer ->
                            trace("Petik.graph") { renderer.process(block, time) }?.let { points = it }
                        }
                    }) { pitch, time, timing ->
                        if (revision != token) return@listen
                        val previous = session.state
                        val rechecking = previous.rechecking
                        trace("Petik.score") {
                            if (pitch == null) session.interrupt() else session.accept(pitch, time)
                        }
                        val result = session.state
                        val onDraw = latency?.frame(pitch, timing, result)
                        val summary = result.complete || result.rechecking != rechecking
                        val passed = result.first != previous.first || result.second != previous.second
                        val options = state.value.settings
                        // Publish transitions immediately. Intermediate paints can be coalesced after scoring.
                        val transition = passed || pitch == null || pitch.attack || previous.target != result.target ||
                            previous.indication != result.indication || previous.measuredMidi != result.measuredMidi ||
                            previous.needleHeld != result.needleHeld ||
                            (previous.needleCents == null && result.needleCents != null)
                        if (!transition && time < nextDraw) return@listen
                        val fps = when (options.performance) {
                            "performance" -> 60
                            "battery-saver" -> 30
                            else -> if (result.target != null) 60 else 30
                        }
                        val period = 1_000_000_000L / fps
                        nextDraw = if (transition || time - nextDraw > period) time + period else nextDraw + period
                        val feedback = passed && (options.vibration || options.sound)
                        // The last analyzed sample may have been skipped by the UI throttle.
                        val displayed = if (result.needleHeld) {
                            result.copy(needleCents = state.value.lastNeedleCents)
                        } else result
                        val needle = if (summary) null else displayed.needleCents ?: state.value.lastNeedleCents
                        state.value = state.value.copy(
                            session = displayed, measuredHz = if (result.measuredMidi != null) pitch?.hz else null,
                            onReadingDrawn = onDraw,
                            lastNeedleCents = needle, graph = points,
                            showProgress = summary && !feedback,
                            paused = if (result.complete) PauseReason.Finished else null,
                        )
                        if (feedback) {
                            val cue = ++revision
                            job?.cancel()
                            service.suspendTimer()
                            session.interrupt(requirePluck = true)
                            job = viewModelScope.launch {
                                service.confirm(options)
                                if (cue == revision) {
                                    state.value = state.value.copy(showProgress = summary)
                                    reconcile(lastNeedleCents = needle)
                                }
                            }
                        } else if (summary) reconcile()
                    }
                    if (revision == token) {
                        state.value = state.value.copy(paused = PauseReason.Idle)
                        reconcile()
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (error !is IOException && error !is SecurityException && error !is IllegalStateException &&
                    error !is IllegalArgumentException) throw error
                if (revision != token) return@launch
                service.suspendTimer()
                session.interrupt()
                latency?.finish()
                state.value = if (tone != null) {
                    state.value.copy(playing = null, playbackFailed = true)
                } else state.value.copy(
                    session = session.state, measuredHz = null, lastNeedleCents = null, graph = null,
                    onReadingDrawn = null,
                    microphone = if (error is SecurityException) MicrophoneAccess.Request else MicrophoneAccess.Failed,
                )
            }
        }
    }
}
