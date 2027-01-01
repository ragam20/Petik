package com.ra.petik.features.settings.presentation

import android.content.ClipData
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ra.petik.R
import com.ra.petik.core.backup.Backup
import com.ra.petik.core.backup.SinglePreset
import com.ra.petik.core.designsystem.components.Page
import com.ra.petik.core.designsystem.components.Panel
import com.ra.petik.core.designsystem.theme.LocalSettings
import com.ra.petik.core.designsystem.theme.Space
import com.ra.petik.core.tuning.model.CustomTuning

@Composable
fun DataScreen(model: DataViewModel, presets: List<CustomTuning>, open: () -> Unit, back: () -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val global = LocalSettings.current.a4Hz
    Page(stringResource(R.string.data_settings), back) {
        Panel {
            Text(stringResource(R.string.file_privacy))
            Button(open, Modifier.fillMaxWidth()) { Text(stringResource(R.string.import_file)) }
            OutlinedButton({ picking = true }, Modifier.fillMaxWidth(), enabled = presets.isNotEmpty()) {
                Text(stringResource(R.string.export_file))
            }
        }
        Panel {
            Text(stringResource(R.string.backup_hint))
            Button(model::backup, Modifier.fillMaxWidth()) { Text(stringResource(R.string.backup)) }
            OutlinedButton(open, Modifier.fillMaxWidth()) { Text(stringResource(R.string.restore)) }
        }
    }
    if (picking) AlertDialog(
        onDismissRequest = { picking = false },
        title = { Text(stringResource(R.string.export_file)) },
        text = {
            LazyColumn {
                items(presets, key = { it.id }) { preset ->
                    TextButton({
                        picking = false
                        model.export(preset.data, global, false)
                    }) { Text(preset.data.name) }
                }
            }
        },
        confirmButton = { TextButton({ picking = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun Inventory(file: Backup) {
    Text(stringResource(R.string.inventory, file.custom.size, file.favoriteCount, file.settings.a4Hz))
    Text(stringResource(R.string.summary_tuning, file.settings.toleranceCents, file.settings.holdMs, file.settings.a4Hz))
}

@Composable
fun TransferDialogs(model: DataViewModel, showPreset: (String) -> Unit) {
    val state by model.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val creator = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json"), model::write)
    val create: (String) -> Unit = { creator.launch(it) }
    LaunchedEffect(state.shareUri) {
        val uri = state.shareUri ?: return@LaunchedEffect
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(context.contentResolver, "Petik", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, null))
        model.dismiss()
    }
    if (state.busy) {
        AlertDialog(onDismissRequest = {}, text = { LinearProgressIndicator() }, confirmButton = {})
        return
    }
    state.message?.let { message ->
        AlertDialog(
            onDismissRequest = model::dismiss,
            title = { Text(stringResource(message)) },
            text = { state.restored?.let { Inventory(it) } },
            confirmButton = {
                TextButton(model::dismiss) { Text(stringResource(R.string.done)) }
            },
            dismissButton = {
                state.imported?.let { id ->
                    TextButton({ model.dismiss(); showPreset(id) }) { Text(stringResource(R.string.view_preset)) }
                }
            },
        )
        return
    }
    val preview = state.preview ?: return
    val title = when (preview.action) {
        Transfer.Import -> R.string.import_file
        Transfer.Export -> R.string.export_file
        Transfer.Share -> R.string.share_file
        Transfer.Backup -> R.string.backup
        Transfer.Restore -> R.string.restore
    }
    AlertDialog(
        onDismissRequest = model::cancel,
        title = { Text(stringResource(title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Text(stringResource(R.string.file_privacy))
                when (val file = preview.file) {
                    is SinglePreset -> with(file.draft) {
                        Text(name, style = MaterialTheme.typography.titleLarge)
                        Text(pattern())
                        Text(stringResource(R.string.preset_setup, checkNotNull(a4Hz), capo))
                        for (field in listOf(category, description, artist, song, tags.joinToString(", "), notes)) {
                            if (field.isNotEmpty()) Text(field)
                        }
                    }
                    is Backup -> {
                        Text(stringResource(R.string.backup_hint))
                        if (preview.previous != null) {
                            Text(stringResource(R.string.local_data), style = MaterialTheme.typography.titleMedium)
                            Inventory(preview.previous)
                            Text(stringResource(R.string.incoming), style = MaterialTheme.typography.titleMedium)
                        }
                        Inventory(file)
                        if (preview.action == Transfer.Restore) {
                            Text(stringResource(R.string.replace_hint), color = MaterialTheme.colorScheme.tertiary)
                            OutlinedButton({ model.saveCurrentFirst(create) }) { Text(stringResource(R.string.backup)) }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton({ model.confirm(preview, create) }) {
                Text(stringResource(if (preview.action == Transfer.Restore) R.string.replace_data else title))
            }
        },
        dismissButton = { Button(model::cancel) { Text(stringResource(R.string.cancel)) } },
    )
}
