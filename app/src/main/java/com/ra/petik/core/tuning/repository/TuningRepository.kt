package com.ra.petik.core.tuning.repository

import android.content.Context
import com.ra.petik.core.database.dao.CustomPresetDao
import com.ra.petik.core.database.dao.PresetPreferenceDao
import com.ra.petik.core.database.dao.StoredPreset
import com.ra.petik.core.database.entity.CustomPreset
import com.ra.petik.core.database.entity.CustomString
import com.ra.petik.core.database.entity.CustomTag
import com.ra.petik.core.datastore.WriteGate
import com.ra.petik.core.tuning.data.readCatalog
import com.ra.petik.core.tuning.model.*
import com.ra.petik.core.tuning.validator.InvalidPreset
import com.ra.petik.core.tuning.validator.PresetIssue
import com.ra.petik.core.tuning.validator.validated
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@Singleton
class TuningRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val gate: WriteGate,
    private val preferences: Provider<PresetPreferenceDao>,
    private val custom: Provider<CustomPresetDao>,
) {
    private val current = MutableStateFlow<TuningCatalog?>(null)
    private val loading = Mutex()
    val catalog = current.filterNotNull().onStart {
        if (current.value == null) retryCatalog()
    }

    suspend fun retryCatalog() = loading.withLock {
        if (current.value?.limited == false) return@withLock
        current.value = withContext(Dispatchers.IO) {
            readCatalog { context.assets.open("tunings.json").bufferedReader().use { it.readText() } }
        }
    }

    // Opening the favorites database is independent of starting the tuner.
    fun favorites(): Flow<Set<PresetKey>> = flow {
        emitAll(preferences.get().favorites().map { it.toSet() })
    }.flowOn(Dispatchers.IO)

    val calibrations: Flow<Map<PresetKey, Int>> = flow {
        emitAll(preferences.get().calibrated().map { rows ->
            rows.associate { PresetKey(it.kind, it.id) to checkNotNull(it.a4Hz) }
        })
    }.flowOn(Dispatchers.IO)

    suspend fun calibrate(key: PresetKey, hz: Int?) = gate.write {
        if (key.kind == "builtin") check(current.value?.presets?.any { it.key == key } == true)
        preferences.get().calibrate(key, hz)
    }

    suspend fun setFavorite(key: PresetKey, favorite: Boolean) = gate.write {
        if (key.kind != "custom") {
            val catalog = checkNotNull(current.value)
            check(!catalog.limited && catalog.presets.any { it.key == key })
        }
        preferences.get().setFavorite(key, favorite)
    }

    fun customPresets(): Flow<List<CustomTuning>> = flow {
        emitAll(custom.get().observe().map { rows -> rows.map { it.toTuning() } })
    }.flowOn(Dispatchers.IO)

    suspend fun saveCustom(existingId: String?, draft: PresetDraft): String = withContext(Dispatchers.IO) {
        val data = draft.validated()
        val id = existingId ?: UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val (preset, strings, tags) = data.toStored(id, now, now, false)
        gate.write {
            if (!custom.get().save(preset, strings, tags, data.a4Hz, existingId == null)) {
                throw InvalidPreset(PresetIssue.DuplicateName)
            }
        }
        id
    }

    suspend fun deleteCustom(id: String) = gate.write { custom.get().delete(id) }
}

internal fun PresetDraft.toStored(id: String, created: Long, updated: Long, favorite: Boolean): StoredPreset {
    val data = this
    val preset = CustomPreset(
        id = id, name = data.name, nameKey = searchKey(data.name), category = data.category,
        description = data.description, artist = data.artist, song = data.song, notes = data.notes,
        icon = data.icon, color = data.color, capo = data.capo, createdAt = created, updatedAt = updated,
    )
    val strings = data.midi.mapIndexed { index, midi -> CustomString(id, 6 - index, midi) }
    val tags = data.tags.map { label -> CustomTag(id, searchKey(label), label) }
    return StoredPreset(preset, strings, tags, favorite, a4Hz)
}

internal fun StoredPreset.toTuning() = CustomTuning(
    preset.id,
    PresetDraft(
        name = preset.name, category = preset.category, description = preset.description,
        artist = preset.artist, song = preset.song, notes = preset.notes,
        icon = preset.icon, color = preset.color, capo = preset.capo, a4Hz = a4Hz,
        midi = strings.sortedByDescending { it.stringNo }.map { it.midi },
        tags = tags.sortedBy { it.tagKey }.map { it.label },
    ),
    favorite,
)
