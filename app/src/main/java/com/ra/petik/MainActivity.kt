package com.ra.petik

import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ra.petik.core.designsystem.theme.PetikTheme
import com.ra.petik.features.settings.presentation.DataViewModel
import com.ra.petik.features.settings.presentation.StorageState
import com.ra.petik.features.tuner.presentation.TunerViewModel
import com.ra.petik.navigation.PetikNavigation
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    private val data: DataViewModel by viewModels()
    private val tuner: TunerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        val dark = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = dark, navigationBarStyle = dark)
        splash.setKeepOnScreenCondition {
            val storage = data.ui.value.storage
            storage == StorageState.Starting || (storage == StorageState.Ready && !tuner.ui.value.ready)
        }
        setContent {
            val transfer by data.ui.collectAsStateWithLifecycle()
            if (transfer.storage != StorageState.Ready) {
                PetikTheme {
                    Surface(Modifier.fillMaxSize()) {
                        Box(Modifier.safeDrawingPadding(), contentAlignment = Alignment.Center) {
                            when (transfer.storage) {
                                StorageState.Recovery -> Column {
                                    Text(stringResource(R.string.recover))
                                    Button(data::startup) { Text(stringResource(R.string.retry)) }
                                }
                                StorageState.Restoring -> Text(stringResource(R.string.restoring))
                                else -> Unit
                            }
                        }
                    }
                }
                return@setContent
            }
            val state = tuner.ui.collectAsStateWithLifecycle()
            LaunchedEffect(transfer.restored) {
                transfer.restored?.let { file ->
                    val a4 = file.builtinPreferences.find { it.id == "e-standard" }?.a4Hz ?: file.settings.a4Hz
                    tuner.restored(a4)
                }
            }
            val settings by remember { derivedStateOf { state.value.settings } }
            LaunchedEffect(settings.theme) {
                val style = if (settings.theme == "paper") SystemBarStyle.light(0, 0) else dark
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            PetikTheme(settings) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val ready by remember { derivedStateOf { state.value.ready } }
                    // The activity-scoped session survives rotation but a fresh process starts on Tuner.
                    if (ready) key(tuner) {
                        PetikNavigation(tuner, data, Modifier.safeDrawingPadding())
                    }
                }
            }
        }
    }
}
