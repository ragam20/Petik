package com.ra.petik.features.settings.presentation

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ra.petik.R
import com.ra.petik.core.backup.*
import com.ra.petik.core.tuning.model.PresetDraft
import com.ra.petik.core.tuning.repository.TuningRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class StorageState { Starting, Ready, Restoring, Recovery }
enum class Transfer { Export, Share, Import, Restore, Backup }

data class Preview(val action: Transfer, val file: Exchange, val previous: Backup? = null)
data class DataState(
    val storage: StorageState = StorageState.Starting,
    val busy: Boolean = false,
    val preview: Preview? = null,
    val shareUri: Uri? = null,
    val imported: String? = null,
    val message: Int? = null,
    val restored: Backup? = null,
)

@HiltViewModel
class DataViewModel @Inject constructor(
    private val repository: BackupRepository,
    private val tunings: TuningRepository,
) : ViewModel() {
    private val state = MutableStateFlow(DataState())
    val ui = state.asStateFlow()
    private var pending: Exchange? = null

    init { startup() }

    fun startup() {
        state.value = DataState()
        viewModelScope.launch {
            try {
                repository.startup()
                state.value = DataState(storage = StorageState.Ready)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                state.value = DataState(storage = StorageState.Recovery)
            }
        }
    }

    fun dismiss() {
        if (state.value.busy) return
        state.update { it.copy(message = null, shareUri = null, imported = null, restored = null) }
    }

    fun cancel() {
        if (!state.value.busy) state.update { it.copy(preview = null) }
    }

    fun export(draft: PresetDraft, global: Int, share: Boolean) {
        val file = SinglePreset(draft.copy(a4Hz = draft.a4Hz ?: global))
        state.update { it.copy(preview = Preview(if (share) Transfer.Share else Transfer.Export, file)) }
    }

    fun backup() = run {
        val file = repository.snapshot()
        state.update { it.copy(preview = Preview(Transfer.Backup, file)) }
    }

    fun open(uri: Uri?) {
        if (uri == null) return
        run(R.string.invalid_document) {
            val preview = when (val file = repository.read(uri)) {
                is SinglePreset -> Preview(Transfer.Import, SinglePreset(repository.proposed(file.draft)))
                is Backup -> Preview(Transfer.Restore, file, repository.snapshot())
            }
            state.update { it.copy(preview = preview) }
        }
    }

    fun confirm(preview: Preview, create: (String) -> Unit) {
        if (preview != state.value.preview || state.value.busy) return
        when (preview.action) {
            Transfer.Export, Transfer.Backup -> {
                pending = preview.file
                create(if (pending is Backup) "petik-backup.json" else "petik-preset.json")
            }
            Transfer.Share -> run {
                val uri = repository.share(preview.file as SinglePreset)
                state.update { it.copy(preview = null, shareUri = uri) }
            }
            Transfer.Import -> run {
                val draft = (preview.file as SinglePreset).draft
                val proposal = repository.proposed(draft)
                if (draft != proposal) {
                    state.update { it.copy(preview = preview.copy(file = SinglePreset(proposal)), message = R.string.review_again) }
                } else {
                    val id = tunings.saveCustom(null, draft)
                    state.update { it.copy(preview = null, imported = id, message = R.string.loaded) }
                }
            }
            Transfer.Restore -> run {
                val replacement = preview.file as Backup
                state.update { it.copy(storage = StorageState.Restoring) }
                try {
                    repository.restore(checkNotNull(preview.previous), replacement)
                    state.value = DataState(StorageState.Ready, restored = replacement, message = R.string.restored)
                } catch (_: LocalDataChanged) {
                    val fresh = repository.snapshot()
                    state.value = DataState(StorageState.Ready, preview = preview.copy(previous = fresh), message = R.string.review_again)
                }
            }
        }
    }

    fun saveCurrentFirst(create: (String) -> Unit) {
        pending = state.value.preview?.previous ?: return
        create("petik-backup.json")
    }

    fun write(uri: Uri?) {
        val file = pending ?: return
        pending = null
        if (uri == null) return
        run {
            repository.write(uri, file)
            state.update { it.copy(preview = it.preview?.takeIf { p -> p.action == Transfer.Restore }, message = R.string.exported) }
        }
    }

    private fun run(error: Int = R.string.file_failed, action: suspend () -> Unit) {
        if (state.value.busy) return
        state.update { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: RecoveryRequired) {
                state.value = DataState(StorageState.Recovery)
            } catch (_: Exception) {
                state.update { it.copy(storage = StorageState.Ready, message = error) }
            } finally {
                state.update { it.copy(busy = false) }
            }
        }
    }
}
