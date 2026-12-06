@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.emebesoft.retroemebe.ui.pccopy

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.emebesoft.retroemebe.R
import com.emebesoft.retroemebe.model.knownSystems
import com.emebesoft.retroemebe.ui.components.asString
import com.emebesoft.retroemebe.ui.components.TextInputDialog
import com.emebesoft.retroemebe.ui.components.TvButton
import com.emebesoft.retroemebe.ui.components.TvPage
import java.util.Locale

@Composable
internal fun PcCopyScreen(state: PcCopyState, onIntent: (PcCopyIntent) -> Unit) {
    BackHandler { onIntent(PcCopyIntent.Back) }
    when {
        state.choosingDestination -> DestinationStep(state, onIntent)
        state.step == PcStep.Home -> HomeStep(state, onIntent)
        state.step == PcStep.Connect -> ConnectStep(state, onIntent)
        state.step == PcStep.Browse -> BrowseStep(state, onIntent)
        state.step == PcStep.Copying -> CopyingStep(state, onIntent)
        else -> DoneStep(state, onIntent)
    }
    state.editingField?.let { field ->
        TextInputDialog(
            title = stringResource(field.title),
            value = state.value(field),
            hint = stringResource(field.hint),
            secret = field.secret,
            onSubmit = { onIntent(PcCopyIntent.SubmitField(it)) },
            onDismiss = { onIntent(PcCopyIntent.DismissField) },
        )
    }
}

@Composable
private fun Header(title: String, action: @Composable () -> Unit = {}) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            title,
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        action()
    }
}

/** Landing when there is no connection: the connection form is one step away. */
@Composable
private fun HomeStep(state: PcCopyState, onIntent: (PcCopyIntent) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    TvPage {
        Header(stringResource(R.string.pc_copy_title)) { TvButton(stringResource(R.string.common_back), { onIntent(PcCopyIntent.Close) }) }
        Text(stringResource(R.string.pc_copy_not_connected), color = colors.onBackground, fontSize = 20.sp)
        state.error?.let { Text(it.asString(), color = colors.error) }
        if (state.host.isNotBlank() && state.share.isNotBlank()) {
            Text(
                stringResource(R.string.pc_copy_last_connection, "\\\\${state.host}\\${state.share}"),
                color = colors.onSurfaceVariant,
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
            )
        }
        TvButton(stringResource(R.string.pc_copy_connection), { onIntent(PcCopyIntent.GoToConnection) }, Modifier.focusRequester(focus), highlighted = true)
    }
}

@Composable
private fun ConnectStep(state: PcCopyState, onIntent: (PcCopyIntent) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    TvPage {
        Header(stringResource(R.string.pc_copy_connection_title)) { TvButton(stringResource(R.string.common_back), { onIntent(PcCopyIntent.Back) }) }
        if (state.connected) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    stringResource(R.string.pc_copy_connected_to, "\\\\${state.host}\\${state.share}"),
                    modifier = Modifier.weight(1f),
                    color = colors.primary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                TvButton(stringResource(R.string.pc_copy_disconnect), { onIntent(PcCopyIntent.Disconnect) })
            }
        }
        Text(
            stringResource(R.string.pc_copy_connection_hint),
            color = colors.onSurfaceVariant,
        )
        state.error?.let { Text(it.asString(), color = colors.error) }
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(PcField.entries) { field ->
                val value = state.value(field)
                val shown = when {
                    value.isEmpty() -> stringResource(if (field == PcField.USER) R.string.pc_copy_guest else R.string.pc_copy_configure)
                    field.secret -> "•".repeat(value.length)
                    else -> value
                }
                TvButton(
                    "${stringResource(field.title)} · $shown",
                    { onIntent(PcCopyIntent.EditField(field)) },
                    Modifier.fillMaxWidth().then(if (field == PcField.HOST) Modifier.focusRequester(focus) else Modifier),
                )
            }
            item {
                TvButton(
                    stringResource(if (state.busy) R.string.pc_copy_connecting else R.string.pc_copy_connect),
                    { onIntent(PcCopyIntent.Connect) },
                    highlighted = true,
                )
            }
        }
    }
}

@Composable
private fun BrowseStep(state: PcCopyState, onIntent: (PcCopyIntent) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val listFocus = remember { FocusRequester() }
    val actionFocus = remember { FocusRequester() }
    val listState = rememberLazyListState()
    val selectedCount = state.selectedFiles.size

    LaunchedEffect(state.path, state.busy, state.needsFolderAccess) {
        if (state.busy) return@LaunchedEffect
        listState.scrollToItem(0)
        withFrameNanos { }
        if (state.entries.isNotEmpty() && !state.needsFolderAccess) listFocus.requestFocus() else actionFocus.requestFocus()
    }

    TvPage {
        Header(stringResource(R.string.pc_copy_title)) {
            TvButton(stringResource(R.string.pc_copy_connection), { onIntent(PcCopyIntent.GoToConnection) })
            TvButton(stringResource(R.string.common_back), { onIntent(PcCopyIntent.Close) })
        }
        Text(
            "\\\\${state.host}\\${state.share}" + if (state.path.isEmpty()) "" else "\\${state.path}",
            color = colors.onSurfaceVariant,
            fontFamily = FontFamily.Monospace,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.path.isNotEmpty()) TvButton(stringResource(R.string.pc_copy_up), { onIntent(PcCopyIntent.Up) })
            TvButton(stringResource(R.string.pc_copy_select_all), { onIntent(PcCopyIntent.SelectAll) })
            TvButton(
                stringResource(R.string.pc_copy_destination, state.destination?.name ?: stringResource(R.string.pc_copy_destination_choose)),
                { onIntent(PcCopyIntent.ChooseDestination) },
                if (state.needsFolderAccess) Modifier else Modifier.focusRequester(actionFocus),
            )
            TvButton(
                if (selectedCount == 0) stringResource(R.string.pc_copy_copy) else stringResource(R.string.pc_copy_copy_count, selectedCount),
                { onIntent(PcCopyIntent.StartCopy) },
                highlighted = selectedCount > 0,
            )
        }
        state.error?.let { Text(it.asString(), color = colors.error) }
        if (state.needsFolderAccess) {
            Text(
                stringResource(R.string.pc_copy_folder_access_hint),
                color = colors.onSurfaceVariant,
            )
            TvButton(
                stringResource(R.string.pc_copy_folder_access),
                { onIntent(PcCopyIntent.RequestFolderAccess) },
                Modifier.focusRequester(actionFocus),
                highlighted = true,
            )
        }
        when {
            state.busy -> Text(stringResource(R.string.pc_copy_reading), color = colors.onSurfaceVariant)
            state.entries.isEmpty() -> Text(stringResource(R.string.pc_copy_empty), color = colors.onSurfaceVariant)
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            itemsIndexed(state.entries, key = { _, entry -> entry.path }) { index, entry ->
                val marked = !entry.directory && entry.path in state.selected
                val label = when {
                    entry.directory -> "▸  ${entry.name}"
                    marked -> "✓  ${entry.name}  ·  ${formatSize(entry.size)}"
                    else -> "     ${entry.name}  ·  ${formatSize(entry.size)}"
                }
                TvButton(
                    label,
                    {
                        onIntent(
                            if (entry.directory) PcCopyIntent.OpenFolder(entry.path)
                            else PcCopyIntent.ToggleFile(entry.path)
                        )
                    },
                    Modifier.fillMaxWidth().then(if (index == 0) Modifier.focusRequester(listFocus) else Modifier),
                    highlighted = marked,
                )
            }
        }
    }
}

@Composable
private fun DestinationStep(state: PcCopyState, onIntent: (PcCopyIntent) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    val options = remember { knownSystems.sortedBy { it.name.lowercase(Locale.ROOT) } }
    val focusIndex = options.indexOfFirst { it.key == state.destinationKey }.coerceAtLeast(0)
    val listState = rememberLazyListState()
    LaunchedEffect(Unit) {
        listState.scrollToItem(focusIndex)
        withFrameNanos { }
        focus.requestFocus()
    }
    TvPage {
        Header(stringResource(R.string.pc_copy_destination_title)) {
            TvButton(stringResource(R.string.common_back), { onIntent(PcCopyIntent.DismissDestination) })
        }
        Text(
            stringResource(R.string.pc_copy_destination_hint),
            color = colors.onSurfaceVariant,
        )
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            itemsIndexed(options, key = { _, system -> system.key }) { index, system ->
                val suffix = if (system.key in state.existingKeys) "" else "  ·  " + stringResource(R.string.pc_copy_new_folder)
                TvButton(
                    system.name + suffix,
                    { onIntent(PcCopyIntent.PickDestination(system.key)) },
                    Modifier.fillMaxWidth().then(if (index == focusIndex) Modifier.focusRequester(focus) else Modifier),
                    highlighted = system.key == state.destinationKey,
                )
            }
        }
    }
}

@Composable
private fun CopyingStep(state: PcCopyState, onIntent: (PcCopyIntent) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    TvPage {
        Header(stringResource(R.string.pc_copy_copying_to, state.destination?.name.orEmpty())) {
            TvButton(stringResource(R.string.common_cancel), { onIntent(PcCopyIntent.CancelCopy) }, Modifier.focusRequester(focus))
        }
        state.progress?.let { progress ->
            Text(stringResource(R.string.pc_copy_file_progress, progress.fileIndex + 1, progress.fileCount), color = colors.onSurfaceVariant)
            Text(
                progress.fileName,
                color = colors.onBackground,
                fontSize = 20.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val fraction = if (progress.totalBytes > 0) {
                (progress.copiedBytes.toFloat() / progress.totalBytes).coerceIn(0f, 1f)
            } else 0f
            val shape = RoundedCornerShape(4.dp)
            Box(
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(shape).background(colors.surface),
            ) {
                Box(modifier = Modifier.fillMaxWidth(fraction).height(8.dp).clip(shape).background(colors.primary))
            }
            Text(
                stringResource(R.string.pc_copy_bytes_progress, formatSize(progress.copiedBytes), formatSize(progress.totalBytes)),
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DoneStep(state: PcCopyState, onIntent: (PcCopyIntent) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    TvPage {
        Header(stringResource(R.string.pc_copy_done_title))
        Text(
            pluralStringResource(R.plurals.pc_copy_done, state.copiedCount, state.copiedCount, state.destination?.name.orEmpty()),
            color = colors.onBackground,
            fontSize = 18.sp,
        )
        Text(stringResource(R.string.pc_copy_done_hint), color = colors.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TvButton(stringResource(R.string.pc_copy_more), { onIntent(PcCopyIntent.CopyMore) }, Modifier.focusRequester(focus), highlighted = true)
            TvButton(stringResource(R.string.pc_copy_back_to_library), { onIntent(PcCopyIntent.Close) })
        }
    }
}

private val sizeLocale: Locale = Locale.forLanguageTag("es-ES")

private fun formatSize(bytes: Long): String = when {
    bytes >= 1L shl 30 -> String.format(sizeLocale, "%.1f GB", bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> String.format(sizeLocale, "%.1f MB", bytes / (1L shl 20).toDouble())
    bytes >= 1L shl 10 -> "${bytes shr 10} KB"
    else -> "$bytes B"
}
