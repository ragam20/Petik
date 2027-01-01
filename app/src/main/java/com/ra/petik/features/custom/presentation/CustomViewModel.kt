package com.ra.petik.features.custom.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ra.petik.R
import com.ra.petik.core.audio.manager.AudioCoordinator
import com.ra.petik.core.tuning.model.*
import com.ra.petik.core.tuning.repository.TuningRepository
import com.ra.petik.core.tuning.validator.InvalidPreset
import com.ra.petik.core.tuning.validator.PresetIssue
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class PresetEditor(
    val id: String?,
    val initial: PresetDraft,
    val draft: PresetDraft = initial,
    val issue: PresetIssue? = null,
    val invalidString: Int? = null,
)

data class CustomUiState(
    val presets: List<CustomTuning>? = null,
    val catalog: TuningCatalog? = null,
    val query: String = "",
    val selectedId: String? = null,
    val editor: PresetEditor? = null,
    val playing: Int? = null,
    val busy: Boolean = false,
    val readFailed: Boolean = false,
    val message: Int? = null,
) {
    val selected get() = presets?.find { it.id == selectedId }
}

@HiltViewModel
class CustomViewModel @Inject constructor(
    private val repository: TuningRepository,
    private val audio: AudioCoordinator,
) : ViewModel() {
    private val state = MutableStateFlow(CustomUiState())
    val ui = state.asStateFlow()
    private var playback: Job? = null

    init {
        viewModelScope.launch {
            repository.catalog.collect { catalog -> state.update { it.copy(catalog = catalog) } }
        }
        observe()
    }

    private fun observe() {
        viewModelScope.launch {
            repository.customPresets().catch {
                state.update { it.copy(readFailed = true) }
            }.collect { presets -> state.update { it.copy(presets = presets) } }
        }
    }

    fun retry() {
        if (!state.value.readFailed) return
        state.update { it.copy(readFailed = false) }
        observe()
    }

    fun search(query: String) = state.update { it.copy(query = query) }

    fun select(id: String?) = state.update { it.copy(selectedId = id) }

    fun create() = state.update { it.copy(editor = PresetEditor(null, PresetDraft())) }

    fun edit(preset: CustomTuning) = state.update {
        it.copy(editor = PresetEditor(preset.id, preset.data))
    }

    fun duplicate(data: PresetDraft) = state.update {
        it.copy(editor = PresetEditor(null, data.copy(name = "")))
    }

    fun copyBuiltIn(preset: TuningPreset, a4: Int? = null) {
        duplicate(PresetDraft(midi = preset.strings.map { it.midi }, a4Hz = a4))
    }

    fun change(draft: PresetDraft) {
        val editor = state.value.editor ?: return
        if (state.value.busy) return
        if (draft.midi != editor.draft.midi || draft.capo != editor.draft.capo || draft.a4Hz != editor.draft.a4Hz) {
            stopPreview()
        }
        state.update { it.copy(editor = editor.copy(draft = draft, issue = null, invalidString = null)) }
    }

    fun discard() {
        stopPreview()
        state.update { it.copy(editor = null) }
    }

    fun save() {
        val editor = state.value.editor ?: return
        stopPreview()
        write {
            val draft = editor.draft.copy(tags = editor.draft.tags.filterNot { it.isBlank() })
            val id = repository.saveCustom(editor.id, draft)
            state.update { it.copy(editor = null, selectedId = id) }
        }
    }

    fun saveCapo(id: String, fret: Int, saved: () -> Unit) = write {
        val preset = repository.customPresets().first().single { it.id == id }
        repository.saveCustom(id, preset.data.copy(capo = fret))
        saved()
    }

    fun delete(preset: CustomTuning) = write {
        repository.deleteCustom(preset.id)
        state.update { it.copy(selectedId = null) }
    }

    fun favorite(preset: CustomTuning) = write {
        repository.setFavorite(preset.key, !preset.favorite)
    }

    private fun write(action: suspend () -> Unit) {
        if (state.value.busy) return
        state.update { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                action()
            } catch (error: InvalidPreset) {
                state.update { it.copy(editor = it.editor?.copy(issue = error.issue, invalidString = error.stringNo)) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                state.update { it.copy(message = R.string.custom_write_failed) }
            } finally {
                state.update { it.copy(busy = false) }
            }
        }
    }

    fun preview(index: Int, globalA4: Int) {
        val editor = state.value.editor ?: return
        val same = state.value.playing == index
        stopPreview()
        if (same || state.value.busy) return
        state.update { it.copy(playing = index) }
        playback = viewModelScope.launch {
            try {
                withTimeoutOrNull(2_000) { audio.play(editor.draft.frequency(index, globalA4)) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                state.update { it.copy(message = R.string.playback_error) }
            } finally {
                if (playback == coroutineContext[Job]) state.update { it.copy(playing = null) }
            }
        }
    }

    fun stopPreview() {
        playback?.cancel()
        playback = null
        state.update { it.copy(playing = null) }
    }

    fun messageShown() = state.update { it.copy(message = null) }
}
