package com.ra.petik.core.database.di

import android.content.Context
import androidx.room.Room
import com.ra.petik.core.database.PetikDatabase
import com.ra.petik.core.database.dao.CustomPresetDao
import com.ra.petik.core.database.dao.PresetPreferenceDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): PetikDatabase =
        Room.databaseBuilder(context, PetikDatabase::class.java, "petik.db").build()

    @Provides
    fun preferences(database: PetikDatabase): PresetPreferenceDao = database.preferences()

    @Provides
    fun customPresets(database: PetikDatabase): CustomPresetDao = database.customPresets()
}
