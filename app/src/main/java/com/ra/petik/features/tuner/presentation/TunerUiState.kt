package com.ra.petik.features.tuner.presentation

import com.ra.petik.common.views.MicrophoneAccess
import com.ra.petik.core.datastore.PetikSettings
import com.ra.petik.core.tuning.engine.SessionState
import com.ra.petik.core.tuning.model.PresetKey
import com.ra.petik.core.tuning.model.StringTarget
import com.ra.petik.core.tuning.model.TuningSetup

enum class PauseReason { User, Idle, Finished }
enum class AudioScreen { Tuner, Reference }

data class TunerUiState(
    val ready: Boolean = false,
    val settings: PetikSettings = PetikSettings(),
    val calibrations: Map<PresetKey, Int> = emptyMap(),
    val fallback: Boolean = false,
    val setup: TuningSetup = TuningSetup(),
    val session: SessionState = SessionState(),
    val microphone: MicrophoneAccess = MicrophoneAccess.Request,
    val paused: PauseReason? = null,
    val playing: Int? = null,
    val playbackFailed: Boolean = false,
    val measuredHz: Double? = null,
    val onReadingDrawn: (() -> Unit)? = null,
    val lastNeedleCents: Double? = null,
    val graph: FloatArray? = null,
    val showProgress: Boolean = false,
) {
    val targets get() = setup.targets
}

sealed interface TunerUiEvent {
    data object ExitGuide : TunerUiEvent
    data object Auto : TunerUiEvent
    data object Manual : TunerUiEvent
    data class Select(val string: StringTarget) : TunerUiEvent
    data object TogglePause : TunerUiEvent
    data object RetryInput : TunerUiEvent
    data object RetryCatalog : TunerUiEvent
    data object ProgressShown : TunerUiEvent
    data object Recheck : TunerUiEvent
    data object Finish : TunerUiEvent
    data class Play(val string: StringTarget, val a4Hz: Int) : TunerUiEvent
    data object Stop : TunerUiEvent
}
