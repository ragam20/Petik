package com.ra.petik.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.ra.petik.core.database.dao.CustomPresetDao
import com.ra.petik.core.database.dao.PresetPreferenceDao
import com.ra.petik.core.database.dao.RestoreDao
import com.ra.petik.core.database.entity.*

@Database(
    entities = [CustomPreset::class, CustomString::class, CustomTag::class, PresetPreference::class, RestoreJournal::class],
    version = 1,
    exportSchema = true,
)
abstract class PetikDatabase : RoomDatabase() {
    abstract fun customPresets(): CustomPresetDao
    abstract fun restore(): RestoreDao
    abstract fun preferences(): PresetPreferenceDao
}
