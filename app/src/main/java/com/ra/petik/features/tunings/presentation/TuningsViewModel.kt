package com.ra.petik.features.tunings.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ra.petik.core.tuning.model.CustomTuning
import com.ra.petik.core.tuning.model.PresetKey
import com.ra.petik.core.tuning.model.TuningCatalog
import com.ra.petik.core.tuning.model.TuningCategory
import com.ra.petik.core.tuning.model.TuningPreset
import com.ra.petik.core.tuning.model.openStrings
import com.ra.petik.core.tuning.repository.TuningRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CatalogFilters(
    val query: String = "",
    val category: TuningCategory? = null,
    val favoritesOnly: Boolean = false,
    val kind: String? = null,
)

data class TuningsUiState(
    val catalog: TuningCatalog? = null,
    val custom: List<CustomTuning> = emptyList(),
    val filters: CatalogFilters = CatalogFilters(),
    val favorites: Set<PresetKey>? = null,
    val saving: Set<PresetKey> = emptySet(),
    val readFailed: Boolean = false,
    val customFailed: Boolean = false,
    val writeFailed: Boolean = false,
) {
    val canFavorite = catalog?.limited == false && !readFailed && favorites != null
    private val personal = custom.filter { it.matches(filters.query) }.map {
        TuningPreset(it.key, it.data.name, null, emptyList(), it.data.openStrings(), customCategory = it.data.category)
    }
    val results = (catalog?.search(filters.query).orEmpty() + personal).filter { preset ->
        (filters.kind == null || preset.key.kind == filters.kind) &&
            (filters.category == null || preset.category == filters.category) &&
            (!filters.favoritesOnly || preset.key in favorites.orEmpty())
    }
}

@HiltViewModel
class TuningsViewModel @Inject constructor(private val repository: TuningRepository) : ViewModel() {
    private val state = MutableStateFlow(TuningsUiState())
    val ui = state.asStateFlow()

    init {
        viewModelScope.launch {
            repository.catalog.collect { catalog -> state.update { it.copy(catalog = catalog) } }
        }
        observeCustom()
        observeFavorites()
    }

    fun filter(filters: CatalogFilters) {
        state.update { it.copy(filters = filters) }
    }

    fun retryCatalog() {
        viewModelScope.launch { repository.retryCatalog() }
    }

    private fun observeCustom() {
        viewModelScope.launch {
            repository.customPresets().catch { state.update { it.copy(customFailed = true) } }
                .collect { rows -> state.update { it.copy(custom = rows) } }
        }
    }

    fun retryFavorites() {
        if (state.value.customFailed) {
            state.update { it.copy(customFailed = false) }
            observeCustom()
        }
        if (!state.value.readFailed) return
        state.update { it.copy(readFailed = false) }
        observeFavorites()
    }

    private fun observeFavorites() {
        viewModelScope.launch {
            repository.favorites().catch {
                state.update { it.copy(readFailed = true, filters = it.filters.copy(favoritesOnly = false)) }
            }.collect { keys ->
                state.update { it.copy(favorites = keys) }
            }
        }
    }

    fun setFavorite(key: PresetKey, favorite: Boolean) {
        if (key in state.value.saving) return
        state.update { it.copy(saving = it.saving + key) }
        viewModelScope.launch {
            try {
                repository.setFavorite(key, favorite)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Only the Room flow changes the checked state, including after a failed write.
                state.update { it.copy(writeFailed = true) }
            } finally {
                state.update { it.copy(saving = it.saving - key) }
            }
        }
    }

    fun errorShown() {
        state.update { it.copy(writeFailed = false) }
    }
}
