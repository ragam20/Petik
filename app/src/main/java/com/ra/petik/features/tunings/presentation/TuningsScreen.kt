package com.ra.petik.features.tunings.presentation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.ra.petik.R
import com.ra.petik.core.designsystem.theme.Space
import com.ra.petik.core.tuning.model.PresetKey
import com.ra.petik.core.tuning.model.TuningCategory
import com.ra.petik.core.tuning.model.TuningPreset

@Composable
fun TuningsScreen(
    state: TuningsUiState,
    activeKey: PresetKey,
    onOpen: (PresetKey) -> Unit,
    listState: LazyListState,
    onFilter: (CatalogFilters) -> Unit,
    onFavorite: (PresetKey, Boolean) -> Unit,
    onRetryCatalog: () -> Unit,
    onRetryFavorites: () -> Unit,
    onErrorShown: () -> Unit,
    onCustom: () -> Unit,
    back: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val snackbar = remember { SnackbarHostState() }
    val message = stringResource(R.string.save_favorite_failed)
    LaunchedEffect(state.writeFailed) {
        if (state.writeFailed) {
            snackbar.showSnackbar(message)
            onErrorShown()
        }
    }
    Box(Modifier.fillMaxSize().padding(horizontal = Space.edge), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(back) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back_tuner)) }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.tunings), Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleLarge)
                    val count = state.results.size
                    Text(pluralStringResource(R.plurals.tuning_count, count, count),
                        style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                }
                TextButton(onCustom) {
                    Text(stringResource(R.string.custom))
                    Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(18.dp))
                }
            }
            val catalog = state.catalog ?: return@Column
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(top = Space.sm, bottom = Space.section),
                verticalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                item("filters") {
                    Filters(state) {
                        onFilter(it)
                        listState.requestScrollToItem(0)
                    }
                }
                if (catalog.limited) {
                    item("limited") { RetryNotice(R.string.limited, onRetryCatalog) }
                }
                if (state.customFailed) {
                    item("custom_error") { RetryNotice(R.string.custom_read_failed, onRetryFavorites) }
                }
                if (state.readFailed) {
                    item("unavailable") { RetryNotice(R.string.read_favorites_failed, onRetryFavorites) }
                }
                if (state.results.isEmpty()) {
                    item("empty") {
                        val noFavorites = state.filters.favoritesOnly && state.favorites.isNullOrEmpty()
                        Column(Modifier.fillMaxWidth().padding(vertical = Space.section),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(stringResource(if (noFavorites) R.string.no_favorites else R.string.no_tunings))
                            TextButton({ onFilter(CatalogFilters()) }) {
                                Text(stringResource(if (noFavorites) R.string.show_all_tunings else R.string.clear_filters))
                            }
                        }
                    }
                }
                items(state.results, key = { it.key.kind + "/" + it.key.id }) { preset ->
                    PresetRow(
                        preset = preset,
                        active = preset.key == activeKey,
                        onOpen = { onOpen(preset.key) },
                        favorite = preset.key in state.favorites.orEmpty(),
                        enabled = state.canFavorite && preset.key !in state.saving,
                        onFavorite = { onFavorite(preset.key, it) },
                    )
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun Filters(state: TuningsUiState, onFilter: (CatalogFilters) -> Unit) {
    val filters = state.filters
    val focus = LocalFocusManager.current
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        OutlinedTextField(
            value = filters.query,
            onValueChange = { onFilter(filters.copy(query = it)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(stringResource(R.string.search_tunings)) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), null) },
            trailingIcon = if (filters.query.isEmpty()) null else {
                {
                    IconButton({ onFilter(filters.copy(query = "")) }) {
                        Icon(painterResource(R.drawable.ic_clear), stringResource(R.string.clear_search))
                    }
                }
            },
            shape = MaterialTheme.shapes.large,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            for ((kind, title) in listOf(null to R.string.all, "builtin" to R.string.builtin, "custom" to R.string.custom)) {
                FilterChip(selected = filters.kind == kind && !filters.favoritesOnly,
                    onClick = { onFilter(filters.copy(kind = kind, category = null, favoritesOnly = false)) },
                    label = { Text(stringResource(title)) })
            }
            Box {
                var expanded by remember { mutableStateOf(false) }
                FilterChip(
                    selected = filters.category != null,
                    onClick = {
                        focus.clearFocus()
                        expanded = true
                    },
                    enabled = state.catalog?.limited == false && filters.kind != "custom",
                    label = { Text(stringResource(filters.category?.label ?: R.string.all_categories)) },
                    trailingIcon = { Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(16.dp).rotate(90f)) },
                )
                DropdownMenu(expanded, { expanded = false }) {
                    for (category in listOf(null) + TuningCategory.entries) {
                        DropdownMenuItem(
                            text = { Text(stringResource(category?.label ?: R.string.all_categories)) },
                            onClick = {
                                expanded = false
                                onFilter(filters.copy(category = category))
                            },
                        )
                    }
                }
            }
            FilterChip(
                selected = filters.favoritesOnly,
                enabled = state.canFavorite,
                onClick = { onFilter(filters.copy(favoritesOnly = !filters.favoritesOnly, kind = null, category = null)) },
                label = { Text(stringResource(R.string.favorites)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_star_filled), null, Modifier.size(16.dp)) },
            )
            if (state.results.isNotEmpty() && (filters.category != null || filters.favoritesOnly)) {
                TextButton({ onFilter(CatalogFilters()) }) { Text(stringResource(R.string.clear_filters)) }
            }
        }
    }
}

@Composable
private fun PresetRow(
    preset: TuningPreset,
    active: Boolean,
    onOpen: () -> Unit,
    favorite: Boolean,
    enabled: Boolean,
    onFavorite: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onOpen,
        color = colors.surface,
        shape = MaterialTheme.shapes.large,
        border = if (active) BorderStroke(1.dp, colors.primary) else null,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = Space.edge, end = Space.sm, top = Space.md, bottom = Space.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                val category = preset.category?.let { stringResource(it.label) }
                    ?: (stringResource(R.string.custom) + " · " + preset.customCategory)
                Text(
                    if (active) stringResource(R.string.active_category, category) else category,
                    color = if (active) colors.primary else colors.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium,
                )
                Text(preset.name, style = MaterialTheme.typography.titleMedium)
                Text(preset.strings.joinToString("  ") { it.note },
                    color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
            IconToggleButton(favorite, onFavorite, enabled = enabled) {
                Icon(
                    painterResource(if (favorite) R.drawable.ic_star_filled else R.drawable.ic_star),
                    stringResource(if (favorite) R.string.remove_favorite else R.string.add_favorite, preset.name),
                )
            }
        }
    }
}

@Composable
private fun RetryNotice(message: Int, retry: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(message), Modifier.weight(1f), color = MaterialTheme.colorScheme.error)
        TextButton(retry) { Text(stringResource(R.string.retry)) }
    }
}

private val TuningCategory.label get() = when (this) {
    TuningCategory.Standard -> R.string.category_standard
    TuningCategory.Down -> R.string.category_down
    TuningCategory.Drop -> R.string.category_drop
    TuningCategory.DoubleDrop -> R.string.category_double_drop
    TuningCategory.OpenMajor -> R.string.category_open_major
    TuningCategory.OpenMinor -> R.string.category_open_minor
    TuningCategory.Modal -> R.string.category_modal
    TuningCategory.Regular -> R.string.category_regular
    TuningCategory.Alternative -> R.string.category_alternative
    TuningCategory.Experimental -> R.string.category_experimental
}
