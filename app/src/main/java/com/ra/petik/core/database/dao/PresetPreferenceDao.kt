package com.ra.petik.core.database.dao

import androidx.room.*
import com.ra.petik.core.database.entity.PresetPreference
import com.ra.petik.core.tuning.model.PresetKey
import kotlinx.coroutines.flow.Flow

@Dao
abstract class PresetPreferenceDao {
    @Query("SELECT kind, id FROM preset_pref WHERE favorite = 1")
    abstract fun favorites(): Flow<List<PresetKey>>

    @Query("SELECT * FROM preset_pref WHERE kind = :kind AND id = :id")
    protected abstract suspend fun preference(kind: String, id: String): PresetPreference?

    @Upsert
    protected abstract suspend fun save(preference: PresetPreference)

    @Delete
    protected abstract suspend fun delete(preference: PresetPreference)

    @Query("SELECT EXISTS(SELECT 1 FROM custom_preset WHERE id = :id)")
    protected abstract suspend fun customExists(id: String): Boolean

    @Query("SELECT * FROM preset_pref WHERE a4Hz IS NOT NULL")
    abstract fun calibrated(): Flow<List<PresetPreference>>

    @Transaction
    open suspend fun calibrate(key: PresetKey, hz: Int?) {
        require(hz == null || hz in 415..466)
        if (key.kind == "custom") check(customExists(key.id))
        val previous = preference(key.kind, key.id)
        if (previous?.favorite != true && hz == null) {
            if (previous != null) delete(previous)
        } else save(PresetPreference(key.kind, key.id, previous?.favorite == true, hz))
    }

    @Transaction
    open suspend fun setFavorite(key: PresetKey, favorite: Boolean) {
        if (key.kind == "custom") check(customExists(key.id))
        val previous = preference(key.kind, key.id)
        if (!favorite && previous?.a4Hz == null) {
            if (previous != null) delete(previous)
        } else {
            save(PresetPreference(key.kind, key.id, favorite, previous?.a4Hz))
        }
    }
}
