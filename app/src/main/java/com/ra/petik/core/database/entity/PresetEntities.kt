package com.ra.petik.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "custom_preset",
    indices = [Index("nameKey", unique = true), Index("updatedAt")],
)
data class CustomPreset(
    @PrimaryKey val id: String,
    val name: String,
    val nameKey: String,
    val category: String = "Personal",
    val description: String = "",
    val song: String = "",
    val artist: String = "",
    val notes: String = "",
    val icon: String = "guitar",
    val color: String = "#FF974F",
    val capo: Int = 0,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "custom_string",
    primaryKeys = ["presetId", "stringNo"],
    foreignKeys = [ForeignKey(
        entity = CustomPreset::class, parentColumns = ["id"], childColumns = ["presetId"],
        onDelete = ForeignKey.CASCADE,
    )],
)
data class CustomString(val presetId: String, val stringNo: Int, val midi: Int)

@Entity(
    tableName = "custom_tag",
    primaryKeys = ["presetId", "tagKey"],
    indices = [Index("tagKey")],
    foreignKeys = [ForeignKey(
        entity = CustomPreset::class, parentColumns = ["id"], childColumns = ["presetId"],
        onDelete = ForeignKey.CASCADE,
    )],
)
data class CustomTag(val presetId: String, val tagKey: String, val label: String)

@Entity(tableName = "preset_pref", primaryKeys = ["kind", "id"])
data class PresetPreference(val kind: String, val id: String, val favorite: Boolean, val a4Hz: Int?)

@Entity(tableName = "restore_journal")
data class RestoreJournal(@PrimaryKey val id: Int = 1, val oldSettingsJson: String)
