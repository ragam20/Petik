package com.ra.petik.core.backup

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.ra.petik.core.database.PetikDatabase
import com.ra.petik.core.database.entity.PresetPreference
import com.ra.petik.core.database.entity.RestoreJournal
import com.ra.petik.core.datastore.PetikSettings
import com.ra.petik.core.datastore.SettingsStore
import com.ra.petik.core.datastore.WriteGate
import com.ra.petik.core.tuning.model.PresetDraft
import com.ra.petik.core.tuning.model.searchKey
import com.ra.petik.core.tuning.repository.TuningRepository
import com.ra.petik.core.tuning.repository.toStored
import com.ra.petik.core.tuning.repository.toTuning
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

class LocalDataChanged : Exception()
class RecoveryRequired : Exception()

@Singleton
class BackupRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val db: PetikDatabase,
    private val tunings: TuningRepository,
    private val store: SettingsStore,
    private val gate: WriteGate,
) {
    private val shared get() = File(context.cacheDir, "shared-presets")

    suspend fun startup() = withContext(Dispatchers.IO) {
        gate.mutex.withLock {
            gate.recovering = true
            recover()
            gate.recovering = false
        }
        shared.listFiles()?.forEach { it.delete() }
    }

    private suspend fun recover() {
        val journal = db.restore().journal() ?: return
        store.replace(Json.decodeFromString<PetikSettings>(journal.oldSettingsJson))
        db.restore().finish()
    }

    suspend fun read(uri: Uri): Exchange = withContext(Dispatchers.IO) {
        require(uri.scheme == "content")
        val catalog = tunings.catalog.first()
        val ids = catalog.presets.map { it.key.id }.toSet()
        val file = requireNotNull(context.contentResolver.openInputStream(uri)).use { ExchangeJson.decode(it, ids) }
        if (file is Backup) require(!catalog.limited)
        file
    }

    suspend fun write(uri: Uri, file: Exchange) = withContext(Dispatchers.IO) {
        require(uri.scheme == "content")
        val bytes = ExchangeJson.encode(file)
        requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
    }

    suspend fun share(file: SinglePreset): Uri = withContext(Dispatchers.IO) {
        val bytes = ExchangeJson.encode(file)
        shared.mkdirs()
        val target = File(shared, "petik-${UUID.randomUUID()}.json")
        target.writeBytes(bytes)
        FileProvider.getUriForFile(context, "${context.packageName}.files", target)
    }

    suspend fun proposed(draft: PresetDraft) = withContext(Dispatchers.IO) {
        draft.availableName(tunings.customPresets().first().map { searchKey(it.data.name) }.toSet())
    }

    suspend fun snapshot(): Backup = withContext(Dispatchers.IO) {
        gate.write { readSnapshot() }
    }

    private suspend fun readSnapshot(): Backup {
        check(!tunings.catalog.first().limited)
        val items = db.customPresets().observe().first().map { row ->
            val preset = row.preset
            PersonalCopy(preset.id, preset.createdAt, preset.updatedAt, row.favorite, row.toTuning().data)
        }
        val preferences = db.restore().builtins().map { BuiltinPreference(it.id, it.favorite, it.a4Hz) }
        return Backup(items, preferences, store.settings.first())
    }

    suspend fun restore(previous: Backup, replacement: Backup) = withContext(Dispatchers.IO) {
        gate.mutex.withLock {
            if (gate.recovering) throw RecoveryRequired()
            if (readSnapshot() != previous) throw LocalDataChanged()
            val rows = replacement.custom.map { it.draft.toStored(it.id, it.createdAt, it.updatedAt, it.favorite) }
            val preferences = replacement.builtinPreferences.map { PresetPreference("builtin", it.id, it.favorite, it.a4Hz) }
            // The Room commit removes the journal. Until then the original settings are authoritative.
            withContext(NonCancellable) {
                gate.recovering = true
                try {
                    db.restore().begin(RestoreJournal(oldSettingsJson = Json.encodeToString(previous.settings)))
                    store.replace(replacement.settings)
                    db.restore().replace(rows, preferences)
                    gate.recovering = false
                } catch (error: Exception) {
                    try {
                        recover()
                        gate.recovering = false
                    } catch (_: Exception) {
                        throw RecoveryRequired()
                    }
                    throw error
                }
            }
        }
    }
}
