package com.ra.petik.core.audio.di

import android.content.Context
import android.media.AudioManager
import com.ra.petik.core.audio.capture.AudioSource
import com.ra.petik.core.audio.capture.OboeAudioSource
import com.ra.petik.core.dsp.detector.PitchDetector
import com.ra.petik.core.dsp.detector.YinPitchDetector
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object AudioModule {
    @Provides
    fun input(@ApplicationContext context: Context): AudioSource = OboeAudioSource(context)

    @Provides
    fun detector(): PitchDetector = YinPitchDetector()

    @Provides
    fun manager(@ApplicationContext context: Context): AudioManager =
        context.getSystemService(AudioManager::class.java)
}
