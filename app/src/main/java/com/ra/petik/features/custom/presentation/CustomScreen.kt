package com.ra.petik.features.custom.presentation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ra.petik.R
import com.ra.petik.core.designsystem.components.ConfirmChange
import com.ra.petik.core.designsystem.theme.Space
import com.ra.petik.core.tuning.model.*

@Composable
fun CustomRoute(
    model: CustomViewModel,
    current: TuningSetup,
    globalA4: Int,
    overrides: Map<PresetKey, Int>,
    onUse: (PresetKey) -> Unit,
    capture: () -> Unit,
    onImport: () -> Unit,
    export: (PresetDraft, Boolean) -> Unit,
    back: () -> Unit,
) {
    val state by model.ui.collectAsStateWithLifecycle()
    val editor = state.editor
    val list = rememberLazyListState()
    var confirm by rememberSaveable { mutableStateOf(false) }
    val proposed = editor?.id?.takeIf { current.key == PresetKey("custom", it) }?.let {
        editor.draft.setup(it, globalA4).let { next ->
            if (editor.initial.capo == editor.draft.capo) next.copy(capo = current.capo) else next
        }
    }
    val save: () -> Unit = {
        if (proposed != null && !current.sameSession(proposed)) confirm = true else model.save()
    }
    if (confirm && proposed != null) ConfirmChange(current, proposed, { confirm = false }) {
        confirm = false
        model.save()
    }
    val snackbar = remember { SnackbarHostState() }
    var leave by rememberSaveable { mutableStateOf(false) }
    val onBack: () -> Unit = {
        when {
            state.busy -> Unit
            editor != null && editor.draft != editor.initial -> leave = true
            editor != null -> model.discard()
            state.selectedId != null -> model.select(null)
            else -> back()
        }
    }
    BackHandler(onBack = onBack)
    LifecycleResumeEffect(model) {
        onPauseOrDispose { model.stopPreview() }
    }
    val message = state.message?.let { stringResource(it) }
    LaunchedEffect(message) {
        if (message != null) {
            snackbar.showSnackbar(message)
            model.messageShown()
        }
    }
    Box(Modifier.fillMaxSize().padding(horizontal = Space.edge), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onBack, enabled = !state.busy) {
                    Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back))
                }
                val title = when {
                    editor != null -> if (editor.id == null) R.string.new_preset else R.string.edit_preset
                    state.selectedId != null -> R.string.preset_details
                    else -> R.string.custom
                }
                Text(stringResource(title), Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge)
                if (editor != null) {
                    Button(save, enabled = !state.busy) { Text(stringResource(R.string.save)) }
                }
            }
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (state.readFailed) {
                Text(stringResource(R.string.custom_read_failed), color = MaterialTheme.colorScheme.error)
                TextButton(model::retry) { Text(stringResource(R.string.retry)) }
            }
            when {
                editor != null -> PresetEditorScreen(editor, state.playing, globalA4, model::change) { model.preview(it, globalA4) }
                state.selectedId != null -> state.selected?.let { preset ->
                    PresetDetails(
                        preset, state.busy, current.key == preset.key, globalA4,
                        onUse = { onUse(preset.key) },
                        export = { export(preset.data, it) },
                        onEdit = { model.edit(preset) },
                        onDuplicate = { model.duplicate(preset.data) },
                        onFavorite = { model.favorite(preset) },
                        onDelete = { model.delete(preset) },
                    )
                }
                state.presets != null -> PresetList(
                    state, list, model::search, model::select, model::create, { model.copyBuiltIn(it, overrides[it.key]) }, capture, onImport,
                )
                !state.readFailed -> LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
    if (leave) {
        AlertDialog(
            onDismissRequest = { leave = false },
            title = { Text(stringResource(R.string.save_changes)) },
            confirmButton = {
                TextButton({
                    leave = false
                    save()
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton({
                    leave = false
                    model.discard()
                }) { Text(stringResource(R.string.discard)) }
                TextButton({ leave = false }) { Text(stringResource(R.string.keep_editing)) }
            },
        )
    }
}

@Composable
private fun PresetList(
    state: CustomUiState,
    list: LazyListState,
    onSearch: (String) -> Unit,
    onSelect: (String) -> Unit,
    onCreate: () -> Unit,
    onCopy: (TuningPreset) -> Unit,
    capture: () -> Unit,
    onImport: () -> Unit,
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val presets = remember(state.presets, state.query) {
        state.presets.orEmpty().filter { it.matches(state.query) }
    }
    LazyColumn(
        state = list, contentPadding = PaddingValues(vertical = Space.md),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                Button(onCreate) {
                    Icon(painterResource(R.drawable.ic_add), null, Modifier.size(20.dp))
                    Spacer(Modifier.width(Space.xs))
                    Text(stringResource(R.string.new_preset))
                }
                OutlinedButton(onImport) { Text(stringResource(R.string.import_file)) }
                OutlinedButton(capture) { Text(stringResource(R.string.capture)) }
                OutlinedButton({ picking = true }, enabled = state.catalog != null) {
                    Icon(painterResource(R.drawable.ic_copy), null, Modifier.size(18.dp))
                    Spacer(Modifier.width(Space.xs))
                    Text(stringResource(R.string.copy_builtin))
                }
            }
        }
        if (state.presets.isNullOrEmpty()) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = Space.section),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Space.md),
                ) {
                    Icon(painterResource(R.drawable.ic_pick), null, Modifier.size(48.dp), MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.empty_custom), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.empty_custom_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            item {
                PresetSearch(state.query, R.string.search_custom) {
                    onSearch(it)
                    list.requestScrollToItem(0)
                }
            }
            if (presets.isEmpty()) item { Text(stringResource(R.string.no_tunings)) }
            items(presets, key = { it.id }) { preset ->
                Surface(
                    onClick = { onSelect(preset.id) },
                    color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large,
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(Space.edge),
                        horizontalArrangement = Arrangement.spacedBy(Space.md),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PresetMark(preset.data)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                            Text(preset.data.name, style = MaterialTheme.typography.titleMedium)
                            Text(preset.data.pattern(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (preset.favorite) {
                            Icon(painterResource(R.drawable.ic_star_filled), stringResource(R.string.favorites),
                                Modifier.size(20.dp), MaterialTheme.colorScheme.primary)
                        }
                        Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(18.dp))
                    }
                }
            }
        }
    }
    if (picking) {
        var search by rememberSaveable { mutableStateOf("") }
        val results = state.catalog?.search(search).orEmpty()
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text(stringResource(R.string.copy_builtin)) },
            text = {
                Column {
                    PresetSearch(search, R.string.search_tunings) { search = it }
                    if (results.isEmpty()) Text(stringResource(R.string.no_tunings))
                    LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(results, key = { it.key.id }) { source ->
                            Surface(onClick = {
                                picking = false
                                onCopy(source)
                            }, color = Color.Transparent) {
                                Column(Modifier.fillMaxWidth().padding(vertical = Space.md)) {
                                    Text(source.name, style = MaterialTheme.typography.titleMedium)
                                    Text(source.strings.joinToString("  ") { it.note },
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                }
            },
            confirmButton = { TextButton({ picking = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun PresetSearch(query: String, label: Int, onChange: (String) -> Unit) {
    OutlinedTextField(
        query, onChange, Modifier.fillMaxWidth(), singleLine = true,
        label = { Text(stringResource(label)) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_search), null) },
        trailingIcon = {
            if (query.isNotEmpty()) IconButton({ onChange("") }) {
                Icon(painterResource(R.drawable.ic_clear), stringResource(R.string.clear_search))
            }
        },
    )
}

@Composable
private fun PresetDetails(
    preset: CustomTuning,
    busy: Boolean,
    active: Boolean,
    globalA4: Int,
    onUse: () -> Unit,
    export: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onFavorite: () -> Unit,
    onDelete: () -> Unit,
) {
    var deleting by rememberSaveable(preset.id) { mutableStateOf(false) }
    val data = preset.data
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = Space.edge),
        verticalArrangement = Arrangement.spacedBy(Space.edge),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            PresetMark(data)
            Column(Modifier.weight(1f)) {
                Text(data.name, style = MaterialTheme.typography.headlineSmall)
                Text(data.category, color = colors.onSurfaceVariant)
            }
            IconToggleButton(preset.favorite, { onFavorite() }, enabled = !busy) {
                Icon(painterResource(if (preset.favorite) R.drawable.ic_star_filled else R.drawable.ic_star),
                    stringResource(if (preset.favorite) R.string.remove_favorite else R.string.add_favorite, data.name))
            }
        }
        Surface(shape = MaterialTheme.shapes.large, color = colors.surface) {
            Column(Modifier.fillMaxWidth().padding(Space.edge), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Text(stringResource(R.string.open_strings), color = colors.onSurfaceVariant)
                Text(data.pattern(), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.preset_setup, data.a4Hz ?: globalA4, data.capo))
                if (data.capo != 0) Text(stringResource(R.string.capo_target, data.pattern(data.capo)), color = colors.primary)
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            Button(onUse, enabled = !busy) { Text(stringResource(R.string.use)) }
            OutlinedButton(onEdit, enabled = !busy) {
                Icon(painterResource(R.drawable.ic_edit), null, Modifier.size(18.dp))
                Spacer(Modifier.width(Space.sm))
                Text(stringResource(R.string.edit))
            }
            OutlinedButton(onDuplicate, enabled = !busy) {
                Icon(painterResource(R.drawable.ic_copy), null, Modifier.size(18.dp))
                Spacer(Modifier.width(Space.sm))
                Text(stringResource(R.string.duplicate))
            }
        }
        for ((label, value) in listOf(
            R.string.description to data.description, R.string.artist to data.artist, R.string.song to data.song,
            R.string.tags to data.tags.joinToString(" · "), R.string.notes to data.notes,
        )) {
            if (value.isNotEmpty()) Column {
                Text(stringResource(label), color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                Text(value)
            }
        }
        HorizontalDivider()
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            OutlinedButton({ export(false) }, enabled = !busy) { Text(stringResource(R.string.export_file)) }
            OutlinedButton({ export(true) }, enabled = !busy) { Text(stringResource(R.string.share_file)) }
        }
        TextButton(onClick = { deleting = true }, enabled = !busy,
            colors = ButtonDefaults.textButtonColors(contentColor = colors.error)) {
            Icon(painterResource(R.drawable.ic_delete), null, Modifier.size(18.dp))
            Spacer(Modifier.width(Space.sm))
            Text(stringResource(R.string.delete_preset))
        }
    }
    if (deleting) AlertDialog(
        onDismissRequest = { deleting = false },
        title = { Text(stringResource(R.string.delete_preset)) },
        text = {
            Column {
                Text(stringResource(R.string.confirm_delete, data.name))
                if (active) Text(stringResource(R.string.use_active_deleted))
            }
        },
        confirmButton = {
            TextButton({
                deleting = false
                onDelete()
            }) { Text(stringResource(R.string.delete), color = colors.error) }
        },
        dismissButton = { TextButton({ deleting = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

internal fun presetIcon(icon: String) = when (icon) {
    "pick" -> R.drawable.ic_pick
    "star" -> R.drawable.ic_star_filled
    "music" -> R.drawable.ic_music
    "bookmark" -> R.drawable.ic_bookmark
    else -> R.drawable.ic_guitar
}

@Composable
internal fun PresetMark(data: PresetDraft) {
    val colors = MaterialTheme.colorScheme
    val color = data.color.trim().removePrefix("#").takeIf { it.length == 6 }?.toLongOrNull(16)
        ?.let { Color(0xff000000L or it) } ?: colors.surfaceContainer
    Surface(
        shape = CircleShape, color = color, border = BorderStroke(1.dp, colors.outline),
    ) {
        Icon(painterResource(presetIcon(data.icon)), null, Modifier.padding(Space.sm).size(24.dp),
            if (color.luminance() > 0.2f) colors.onPrimary else colors.onSurface)
    }
}
