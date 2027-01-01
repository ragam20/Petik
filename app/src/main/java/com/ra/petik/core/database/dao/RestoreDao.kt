package com.ra.petik.core.database.dao

import androidx.room.*
import com.ra.petik.core.database.entity.*

@Dao
abstract class RestoreDao {
    @Query("SELECT * FROM restore_journal WHERE id = 1")
    abstract suspend fun journal(): RestoreJournal?

    @Insert
    abstract suspend fun begin(row: RestoreJournal)

    @Query("DELETE FROM restore_journal")
    abstract suspend fun finish()

    @Query("SELECT * FROM preset_pref WHERE kind = 'builtin' ORDER BY id")
    abstract suspend fun builtins(): List<PresetPreference>

    @Query("DELETE FROM preset_pref")
    protected abstract suspend fun clearPreferences()

    @Query("DELETE FROM custom_preset")
    protected abstract suspend fun clearPresets()

    @Insert
    protected abstract suspend fun insertPresets(rows: List<CustomPreset>)

    @Insert
    protected abstract suspend fun insertStrings(rows: List<CustomString>)

    @Insert
    protected abstract suspend fun insertTags(rows: List<CustomTag>)

    @Insert
    protected abstract suspend fun insertPreferences(rows: List<PresetPreference>)

    @Query("SELECT COUNT(*) FROM custom_preset")
    protected abstract suspend fun presetCount(): Int

    @Query("SELECT COUNT(*) FROM custom_string")
    protected abstract suspend fun stringCount(): Int

    @Query("SELECT COUNT(*) FROM custom_tag")
    protected abstract suspend fun tagCount(): Int

    @Query("SELECT COUNT(*) FROM preset_pref")
    protected abstract suspend fun preferenceCount(): Int

    @Transaction
    open suspend fun replace(items: List<StoredPreset>, builtins: List<PresetPreference>) {
        check(journal() != null)
        clearPreferences()
        clearPresets()
        insertPresets(items.map { it.preset })
        insertStrings(items.flatMap { it.strings })
        val tags = items.flatMap { it.tags }
        insertTags(tags)
        val prefs = builtins + items.map { PresetPreference("custom", it.preset.id, it.favorite, it.a4Hz) }
        val saved = prefs.filter { it.favorite || it.a4Hz != null }
        insertPreferences(saved)
        check(presetCount() == items.size && stringCount() == items.size * 6)
        check(tagCount() == tags.size && preferenceCount() == saved.size)
        finish()
    }
}
