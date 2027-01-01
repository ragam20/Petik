package com.ra.petik.navigation

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.ra.petik.R
import com.ra.petik.common.views.*
import com.ra.petik.core.tuning.model.*
import com.ra.petik.features.custom.presentation.CaptureScreen
import com.ra.petik.features.custom.presentation.CustomRoute
import com.ra.petik.features.custom.presentation.CustomViewModel
import com.ra.petik.features.settings.presentation.*
import com.ra.petik.features.tools.presentation.*
import com.ra.petik.features.tuner.presentation.*
import com.ra.petik.features.tunings.presentation.PresetScreen
import com.ra.petik.features.tunings.presentation.TuningsScreen
import com.ra.petik.features.tunings.presentation.TuningsViewModel

private const val TUNER = "tuner"
private const val TUNINGS = "tunings"
private const val CUSTOM = "custom"
private const val PROGRESS = "progress"
private const val REFERENCE = "reference"
private const val MIC = Manifest.permission.RECORD_AUDIO

@Composable
fun PetikNavigation(tuner: TunerViewModel, data: DataViewModel, modifier: Modifier = Modifier) {
    val nav = rememberNavController()
    val activity = checkNotNull(LocalActivity.current)
    val activityOwner = checkNotNull(LocalViewModelStoreOwner.current)
    val tunings = viewModel<TuningsViewModel>(viewModelStoreOwner = activityOwner)
    val custom = viewModel<CustomViewModel>(viewModelStoreOwner = activityOwner)
    val settings = viewModel<SettingsViewModel>(viewModelStoreOwner = activityOwner)
    val currentState = tuner.ui.collectAsStateWithLifecycle()
    val prefs by remember { derivedStateOf { currentState.value.settings } }
    val overrides by remember { derivedStateOf { currentState.value.calibrations } }
    val active by remember { derivedStateOf { currentState.value.setup } }
    val failed by settings.failed.collectAsStateWithLifecycle()
    if (failed) AlertDialog(
        onDismissRequest = settings::dismiss,
        title = { Text(stringResource(R.string.custom_write_failed)) },
        confirmButton = { TextButton(settings::dismiss) { Text(stringResource(R.string.back)) } },
    )
    var calibration by remember { mutableStateOf<TuningSetup?>(null) }
    calibration?.let { preset ->
        CalibrationDialog(active, preset, prefs.a4Hz, overrides, { calibration = null }) {
            settings.calibrate(preset.key, it)
            calibration = null
        }
    }
    val openPreset: (PresetKey) -> Unit = { nav.navigate("preset/${it.kind}/${it.id}") }
    val catalogScroll = rememberLazyListState()
    val notes = viewModel<NoteInputViewModel>(viewModelStoreOwner = activityOwner)
    var asked by rememberSaveable { mutableStateOf(false) }
    var access by remember { mutableStateOf(activity.microphoneAccess(asked)) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        asked = true
        access = activity.microphoneAccess(asked)
        tuner.permissionChanged(access)
    }
    val requestMic: () -> Unit = {
        if (access == MicrophoneAccess.Settings) activity.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${activity.packageName}"))
        ) else permission.launch(MIC)
    }
    val document = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), data::open)
    val openDocument: () -> Unit = { document.launch(arrayOf("application/json")) }
    TransferDialogs(data) {
        custom.select(it)
        if (nav.currentDestination?.route != CUSTOM) nav.navigate(CUSTOM)
    }
    val back: () -> Unit = { nav.popBackStack() }
    @Composable
    fun noteInput(capture: Boolean, attempt: Int): NoteInputState {
        var retry by remember { mutableIntStateOf(0) }
        val reading by notes.ui.collectAsStateWithLifecycle()
        LifecycleResumeEffect(access, attempt, retry) {
            access = activity.microphoneAccess(asked)
            val token = if (access == MicrophoneAccess.Granted) notes.start(prefs, capture) else null
            onPauseOrDispose { token?.let { notes.stop(it) } }
        }
        if (access != MicrophoneAccess.Granted) MicrophonePrompt(access, requestMic)
        else if (reading.failed) MicrophonePrompt(MicrophoneAccess.Failed) { retry++ }
        else if (reading.idle) TextButton({ retry++ }) { Text(stringResource(R.string.resume)) }
        if (access != MicrophoneAccess.Granted) TextButton({ nav.navigate(REFERENCE) }) { Text(stringResource(R.string.reference)) }
        return reading
    }
    LifecycleResumeEffect(prefs.language) {
        settings.syncLanguage(prefs.language, data.ui.value.restored != null)
        onPauseOrDispose { }
    }
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val customState by custom.ui.collectAsStateWithLifecycle()
    val changeTab: (String) -> Unit = { tab ->
        if (tab == CUSTOM) custom.select(null)
        if (route != tab) {
            nav.popBackStack(TUNER, false)
            if (tab != TUNER) nav.navigate(tab) { launchSingleTop = true }
        }
    }
    val tabs = remember {
        listOf(
            Triple(TUNER, R.string.tuner, R.drawable.ic_wave),
            Triple(TUNINGS, R.string.tunings, R.drawable.ic_guitar),
            Triple(CUSTOM, R.string.custom, R.drawable.ic_bookmark),
            Triple("tools", R.string.tools, R.drawable.ic_music),
            Triple("settings", R.string.settings, R.drawable.ic_sliders),
        )
    }
    Column(modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            NavHost(nav, startDestination = TUNER) {
                composable(TUNER) {
                    val state by tuner.ui.collectAsStateWithLifecycle()
                    LifecycleResumeEffect(tuner) {
                        val token = tuner.resume(AudioScreen.Tuner, activity.microphoneAccess(asked))
                        onPauseOrDispose { tuner.leave(token) }
                    }
                    val progress: () -> Unit = { nav.navigate(PROGRESS) { launchSingleTop = true } }
                    LaunchedEffect(state.showProgress) {
                        if (state.showProgress) progress()
                    }
                    TunerScreen(
                        state = state,
                        onEvent = tuner::handle,
                        onPermission = {
                            when (state.microphone) {
                                MicrophoneAccess.Settings -> activity.startActivity(
                                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${activity.packageName}"))
                                )
                                MicrophoneAccess.Failed -> tuner.handle(TunerUiEvent.RetryInput)
                                MicrophoneAccess.Request, MicrophoneAccess.Denied -> permission.launch(MIC)
                                else -> Unit
                            }
                        },
                        onProgress = progress,
                        onCatalog = { nav.navigate(TUNINGS) { launchSingleTop = true } },
                        setDetail = { detail -> settings.update { it.copy(detail = detail) } },
                        onCapo = { nav.navigate("capo") },
                        onA4 = { calibration = active },
                        onReference = { nav.navigate(REFERENCE) { launchSingleTop = true } },
                    )
                }
                composable(TUNINGS) {
                    val current by tuner.ui.collectAsStateWithLifecycle()
                    val state by tunings.ui.collectAsStateWithLifecycle()
                    TuningsScreen(
                        state = state,
                        activeKey = current.setup.key,
                        onOpen = openPreset,
                        listState = catalogScroll,
                        onFilter = tunings::filter,
                        onFavorite = tunings::setFavorite,
                        onRetryCatalog = tunings::retryCatalog,
                        onRetryFavorites = tunings::retryFavorites,
                        onErrorShown = tunings::errorShown,
                        onCustom = { changeTab(CUSTOM) },
                        back = back,
                    )
                }
                composable("preset/{kind}/{id}") { entry ->
                    val key = PresetKey(entry.arguments?.getString("kind").orEmpty(), entry.arguments?.getString("id").orEmpty())
                    val current by tuner.ui.collectAsStateWithLifecycle()
                    val state by tunings.ui.collectAsStateWithLifecycle()
                    val builtIn = state.catalog?.presets?.find { it.key == key }
                    val personal = state.custom.find { it.key == key }
                    val preset = builtIn?.setup(overrides[key] ?: prefs.a4Hz) ?: personal?.data?.setup(key.id, prefs.a4Hz)
                    if (preset == null) {
                        com.ra.petik.core.designsystem.components.Page(stringResource(R.string.preset_details), back) {
                            Text(stringResource(R.string.unavailable))
                        }
                        return@composable
                    }
                    LifecycleResumeEffect(tuner) {
                        val token = tuner.resume(AudioScreen.Reference, activity.microphoneAccess(asked))
                        onPauseOrDispose { tuner.leave(token) }
                    }
                    val indonesian = LocalConfiguration.current.locales[0].language in listOf("id", "in")
                    val favorite = key in state.favorites.orEmpty()
                    PresetScreen(
                        current.setup, preset, personal?.data?.description ?: (if (indonesian) builtIn?.descriptionId else builtIn?.descriptionEn).orEmpty(),
                        favorite, state.canFavorite && key !in state.saving, current.playing, current.playbackFailed,
                        toggle = { tunings.setFavorite(key, !favorite) },
                        play = { tuner.handle(if (it != null) TunerUiEvent.Play(it, preset.a4Hz) else TunerUiEvent.Stop) },
                        duplicate = {
                            if (personal != null) custom.duplicate(personal.data)
                            else custom.copyBuiltIn(checkNotNull(builtIn), overrides[key])
                            nav.navigate(CUSTOM)
                        },
                        calibrate = { calibration = preset },
                        apply = { guided ->
                            tuner.applyPreset(preset, guided)
                            nav.popBackStack(TUNER, false)
                        },
                        back = back,
                    )
                }
                composable(CUSTOM) {
                    val current by tuner.ui.collectAsStateWithLifecycle()
                    CustomRoute(custom, current.setup, prefs.a4Hz, overrides, openPreset, { nav.navigate("capture") },
                        openDocument, { draft, share -> data.export(draft, prefs.a4Hz, share) }, back)
                }
                composable("capture") {
                    CaptureScreen(prefs.a4Hz, { noteInput(true, it) }, { midi ->
                        custom.duplicate(PresetDraft(midi = midi))
                        back()
                    }, back)
                }
                composable("data") { DataScreen(data, customState.presets.orEmpty(), openDocument, back) }
                composable("settings") { SettingsScreen({ nav.navigate(it) }, back) }
                composable("audio") { AudioSettings(settings, active, overrides, back) }
                composable("display") { DisplaySettings(settings, back) }
                composable("about") { AboutSettings(settings, back) }
                composable("tools") {
                    ToolsScreen({ nav.navigate("chromatic") }, { nav.navigate("capo") }, { nav.navigate(REFERENCE) }, back)
                }
                composable("chromatic") {
                    ChromaticScreen(prefs.a4Hz, prefs.notation, { value -> settings.update { it.copy(notation = value) } },
                        { noteInput(false, 0) }, back)
                }
                composable("capo") {
                    val error = customState.message
                    if (error != null) AlertDialog(
                        onDismissRequest = custom::messageShown,
                        title = { Text(stringResource(error)) },
                        confirmButton = { TextButton(custom::messageShown) { Text(stringResource(R.string.back)) } },
                    )
                    CapoScreen(active, {
                        tuner.applyPreset(it)
                        nav.popBackStack(TUNER, false)
                    }, { fret ->
                        if (active.key.kind == "custom") {
                            custom.saveCapo(active.key.id, fret) {
                                tuner.applyPreset(active.copy(capo = fret))
                                nav.popBackStack(TUNER, false)
                            }
                        } else {
                            custom.duplicate(PresetDraft(midi = active.open.map { it.midi }, capo = fret, a4Hz = overrides[active.key]))
                            nav.navigate(CUSTOM)
                        }
                    }, back)
                }
                composable(PROGRESS) {
                    val state by tuner.ui.collectAsStateWithLifecycle()
                    ProgressScreen(state, tuner::handle, back)
                }
                composable(REFERENCE) {
                    val state by tuner.ui.collectAsStateWithLifecycle()
                    LifecycleResumeEffect(tuner) {
                        val token = tuner.resume(AudioScreen.Reference, activity.microphoneAccess(asked))
                        onPauseOrDispose { tuner.leave(token) }
                    }
                    ReferenceScreen(state, tuner::handle, back)
                }
            }
        }
        if (tabs.any { it.first == route } && customState.editor == null) {
            NavigationBar(windowInsets = WindowInsets(0), containerColor = MaterialTheme.colorScheme.surface) {
                for ((tab, name, icon) in tabs) {
                    val text = stringResource(name)
                    val compact = LocalDensity.current.fontScale > 1.2f ||
                        LocalConfiguration.current.screenWidthDp < 360
                    NavigationBarItem(
                        selected = tab == route,
                        onClick = { changeTab(tab) },
                        icon = { Icon(painterResource(icon), if (compact) text else null) },
                        label = if (compact) null else { { Text(text, style = MaterialTheme.typography.labelSmall, maxLines = 1) } },
                    )
                }
            }
        }
    }
}

private fun Activity.microphoneAccess(asked: Boolean) = when {
    !packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE) -> MicrophoneAccess.Missing
    checkSelfPermission(MIC) == PackageManager.PERMISSION_GRANTED -> MicrophoneAccess.Granted
    asked && !shouldShowRequestPermissionRationale(MIC) -> MicrophoneAccess.Settings
    asked -> MicrophoneAccess.Denied
    else -> MicrophoneAccess.Request
}
