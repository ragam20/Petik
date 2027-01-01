package com.ra.petik.core.database.dao

import androidx.room.*
import com.ra.petik.core.database.entity.*
import kotlinx.coroutines.flow.Flow

data class StoredPreset(
    @Embedded val preset: CustomPreset,
    @Relation(parentColumn = "id", entityColumn = "presetId") val strings: List<CustomString>,
    @Relation(parentColumn = "id", entityColumn = "presetId") val tags: List<CustomTag>,
    val favorite: Boolean,
    val a4Hz: Int?,
)

@Dao
abstract class CustomPresetDao {
    @Transaction
    @Query("""
        SELECT p.*, COALESCE(pref.favorite, 0) AS favorite, pref.a4Hz
        FROM custom_preset p
        LEFT JOIN preset_pref pref ON pref.kind = 'custom' AND pref.id = p.id
        ORDER BY p.updatedAt DESC, p.nameKey
    """)
    abstract fun observe(): Flow<List<StoredPreset>>

    @Query("SELECT EXISTS(SELECT 1 FROM custom_preset WHERE nameKey = :nameKey AND id != :id)")
    protected abstract suspend fun nameTaken(nameKey: String, id: String): Boolean

    @Query("SELECT createdAt FROM custom_preset WHERE id = :id")
    protected abstract suspend fun createdAt(id: String): Long?

    @Insert
    protected abstract suspend fun insert(preset: CustomPreset)

    @Update
    protected abstract suspend fun update(preset: CustomPreset)

    @Query("DELETE FROM custom_string WHERE presetId = :id")
    protected abstract suspend fun clearStrings(id: String)

    @Query("DELETE FROM custom_tag WHERE presetId = :id")
    protected abstract suspend fun clearTags(id: String)

    @Insert
    protected abstract suspend fun insertStrings(strings: List<CustomString>)

    @Insert
    protected abstract suspend fun insertTags(tags: List<CustomTag>)

    @Query("SELECT favorite FROM preset_pref WHERE kind = 'custom' AND id = :id")
    protected abstract suspend fun favorite(id: String): Boolean?

    @Upsert
    protected abstract suspend fun savePreference(pref: PresetPreference)

    @Query("DELETE FROM preset_pref WHERE kind = 'custom' AND id = :id")
    protected abstract suspend fun clearPreference(id: String)

    @Query("DELETE FROM custom_preset WHERE id = :id")
    protected abstract suspend fun deletePreset(id: String)

    @Transaction
    open suspend fun save(
        preset: CustomPreset,
        strings: List<CustomString>,
        tags: List<CustomTag>,
        a4Hz: Int?,
        isNew: Boolean,
    ): Boolean {
        val id = preset.id
        if (nameTaken(preset.nameKey, id)) return false
        if (isNew) {
            insert(preset)
        } else {
            val created = checkNotNull(createdAt(id))
            update(preset.copy(createdAt = created, updatedAt = maxOf(created, preset.updatedAt)))
            clearStrings(id)
            clearTags(id)
        }
        insertStrings(strings)
        insertTags(tags)
        val starred = !isNew && favorite(id) == true
        if (starred || a4Hz != null) savePreference(PresetPreference("custom", id, starred, a4Hz))
        else clearPreference(id)
        return true
    }

    @Transaction
    open suspend fun delete(id: String) {
        clearPreference(id)
        deletePreset(id)
    }
}
