package com.ra.petik.features.settings.presentation

import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ra.petik.core.datastore.PetikSettings
import com.ra.petik.core.datastore.SettingsStore
import com.ra.petik.core.tuning.model.PresetKey
import com.ra.petik.core.tuning.repository.TuningRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val store: SettingsStore,
    private val repository: TuningRepository,
) : ViewModel() {
    private var lastLanguage: String? = null
    private val error = MutableStateFlow(false)
    val failed = error.asStateFlow()

    fun syncLanguage(language: String, restored: Boolean) {
        val current = AppCompatDelegate.getApplicationLocales()
        val desired = LocaleListCompat.forLanguageTags(if (language == "system") "" else language)
        val fromSystem = Build.VERSION.SDK_INT >= 33 && !restored &&
            (lastLanguage == null || lastLanguage == language)
        lastLanguage = language
        if (current == desired) return
        if (fromSystem) {
            val selected = when (if (current.isEmpty) null else current[0]?.language) {
                "in", "id" -> "id"
                "en" -> "en"
                else -> "system"
            }
            if (selected != language) update { it.copy(language = selected) }
        } else AppCompatDelegate.setApplicationLocales(desired)
    }

    fun dismiss() { error.value = false }

    fun update(change: (PetikSettings) -> PetikSettings) = write { store.update(change) }

    fun calibrate(key: PresetKey, hz: Int?) = write { repository.calibrate(key, hz) }

    private fun write(action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error.value = true
            }
        }
    }
}
