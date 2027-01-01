package com.ra.petik.core.datastore

import kotlinx.serialization.Serializable

@Serializable
data class PetikSettings(
    val a4Hz: Int = 440,
    val toleranceCents: Int = 3,
    val holdMs: Int = 500,
    val idleMinutes: Int = 2,
    val sensitivityAuto: Boolean = true,
    val sensitivity: Int = 50,
    val theme: String = "professional-audio",
    val layout: String = "headstock",
    val meter: String = "arc180",
    val detail: String = "simple",
    val visualizer: String = "waveform",
    val notation: String = "sharp",
    val language: String = "system",
    val colorFeedback: Boolean = true,
    val vibration: Boolean = true,
    val sound: Boolean = false,
    val motion: String = "normal",
    val reduceMotion: Boolean = false,
    val performance: String = "balanced",
) {
    init {
        require(a4Hz in 415..466 && toleranceCents in tolerances && holdMs in 200..1000)
        require(idleMinutes in timeouts && sensitivity in 0..100)
        require(theme in themes && layout in layouts && meter in meters && detail in details)
        require(visualizer in graphs && notation in notations && language in languages)
        require(motion in motions && performance in profiles)
    }

    companion object {
        val tolerances = listOf(1, 3, 5)
        val timeouts = listOf(0, 1, 2, 5, 10)
        val themes = listOf("professional-audio", "nebula", "midnight", "vintage", "paper")
        val layouts = listOf("headstock", "horizontal", "vertical", "buttons")
        val meters = listOf("arc180", "ring360", "needle", "horizontal", "strobe")
        val details = listOf("simple", "advanced")
        val graphs = listOf("waveform", "spectrum", "off")
        val notations = listOf("sharp", "flat")
        val languages = listOf("system", "id", "en")
        val motions = listOf("light", "normal", "full")
        val profiles = listOf("performance", "balanced", "battery-saver")
    }
}
