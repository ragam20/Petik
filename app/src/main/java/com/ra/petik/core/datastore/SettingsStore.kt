package com.ra.petik.core.datastore

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val Context.preferences by preferencesDataStore("petik_settings")

@Singleton
class WriteGate @Inject constructor() {
    internal val mutex = Mutex()
    internal var recovering = false

    suspend fun <T> write(action: suspend () -> T): T = mutex.withLock {
        check(!recovering)
        action()
    }
}

@Singleton
class SettingsStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val gate: WriteGate,
) {
    val settings = context.preferences.data.map { it.toSettings() }.distinctUntilChanged()

    suspend fun update(change: (PetikSettings) -> PetikSettings) = gate.write {
        context.preferences.edit { it.write(change(it.toSettings())) }
    }

    // The restore operation holds the same write lock across both stores.
    internal suspend fun replace(settings: PetikSettings) {
        context.preferences.edit { it.write(settings) }
    }
}

private fun Preferences.toSettings(): PetikSettings {
    val defaults = PetikSettings()
    return PetikSettings(
        a4Hz = this[intPreferencesKey("a4Hz")] ?: defaults.a4Hz,
        toleranceCents = this[intPreferencesKey("toleranceCents")] ?: defaults.toleranceCents,
        holdMs = this[intPreferencesKey("holdMs")] ?: defaults.holdMs,
        idleMinutes = this[intPreferencesKey("idleMinutes")] ?: defaults.idleMinutes,
        sensitivityAuto = this[booleanPreferencesKey("sensitivityAuto")] ?: defaults.sensitivityAuto,
        sensitivity = this[intPreferencesKey("sensitivity")] ?: defaults.sensitivity,
        theme = this[stringPreferencesKey("theme")] ?: defaults.theme,
        layout = this[stringPreferencesKey("layout")] ?: defaults.layout,
        meter = this[stringPreferencesKey("meter")] ?: defaults.meter,
        detail = this[stringPreferencesKey("detail")] ?: defaults.detail,
        visualizer = this[stringPreferencesKey("visualizer")] ?: defaults.visualizer,
        notation = this[stringPreferencesKey("notation")] ?: defaults.notation,
        language = this[stringPreferencesKey("language")] ?: defaults.language,
        colorFeedback = this[booleanPreferencesKey("colorFeedback")] ?: defaults.colorFeedback,
        vibration = this[booleanPreferencesKey("vibration")] ?: defaults.vibration,
        sound = this[booleanPreferencesKey("sound")] ?: defaults.sound,
        motion = this[stringPreferencesKey("motion")] ?: defaults.motion,
        reduceMotion = this[booleanPreferencesKey("reduceMotion")] ?: defaults.reduceMotion,
        performance = this[stringPreferencesKey("performance")] ?: defaults.performance,
    )
}

private fun MutablePreferences.write(value: PetikSettings) {
    this[intPreferencesKey("a4Hz")] = value.a4Hz
    this[intPreferencesKey("toleranceCents")] = value.toleranceCents
    this[intPreferencesKey("holdMs")] = value.holdMs
    this[intPreferencesKey("idleMinutes")] = value.idleMinutes
    this[booleanPreferencesKey("sensitivityAuto")] = value.sensitivityAuto
    this[intPreferencesKey("sensitivity")] = value.sensitivity
    this[stringPreferencesKey("theme")] = value.theme
    this[stringPreferencesKey("layout")] = value.layout
    this[stringPreferencesKey("meter")] = value.meter
    this[stringPreferencesKey("detail")] = value.detail
    this[stringPreferencesKey("visualizer")] = value.visualizer
    this[stringPreferencesKey("notation")] = value.notation
    this[stringPreferencesKey("language")] = value.language
    this[booleanPreferencesKey("colorFeedback")] = value.colorFeedback
    this[booleanPreferencesKey("vibration")] = value.vibration
    this[booleanPreferencesKey("sound")] = value.sound
    this[stringPreferencesKey("motion")] = value.motion
    this[booleanPreferencesKey("reduceMotion")] = value.reduceMotion
    this[stringPreferencesKey("performance")] = value.performance
}
