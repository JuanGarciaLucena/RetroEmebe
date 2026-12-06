@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.emebesoft.retroemebe.ui.systemeditor

import androidx.compose.ui.res.stringResource
import com.emebesoft.retroemebe.R
import com.emebesoft.retroemebe.ui.components.asString
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.emebesoft.retroemebe.ui.components.TextInputDialog
import com.emebesoft.retroemebe.ui.components.TvButton
import com.emebesoft.retroemebe.ui.components.TvPage
import com.emebesoft.retroemebe.ui.components.panelShape

@Composable
internal fun SystemEditorScreen(state: SystemEditorState, onIntent: (SystemEditorIntent) -> Unit) {
    BackHandler { onIntent(SystemEditorIntent.Close) }
    val colors = MaterialTheme.colorScheme
    val initialFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { initialFocus.requestFocus() }

    TvPage {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stringResource(R.string.system_editor_title),
                modifier = Modifier.weight(1f),
                color = colors.onBackground,
                fontSize = 27.sp,
                fontWeight = FontWeight.Bold,
            )
            TvButton(stringResource(R.string.common_cancel), { onIntent(SystemEditorIntent.Close) })
            TvButton(stringResource(R.string.common_save), { onIntent(SystemEditorIntent.Save) }, highlighted = true)
        }

        state.error?.let { Text(it.asString(), color = colors.error) }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { EditorField(SystemField.NAME, state.name, onIntent, Modifier.focusRequester(initialFocus)) }
            item {
                Column(
                    modifier = Modifier.fillMaxWidth()
                        .background(colors.surface, panelShape).padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(stringResource(R.string.system_editor_detected_folder), color = colors.onSurfaceVariant)
                    Text(state.folder, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            item { EditorField(SystemField.CORE, state.core, onIntent) }
            state.detectedCore?.let { detected ->
                item {
                    Text(
                        when {
                            state.coreTyped && detected != state.core ->
                                stringResource(R.string.system_editor_core_overridden, detected)
                            state.coreTyped -> stringResource(R.string.system_editor_core_same, detected)
                            else -> stringResource(R.string.system_editor_core_detected, detected)
                        },
                        color = colors.onSurfaceVariant,
                        fontSize = 14.sp,
                    )
                }
            }
            item { EditorField(SystemField.EXTENSIONS, state.extensions, onIntent) }
            if (state.customized) {
                item { TvButton(stringResource(R.string.system_editor_reset), { onIntent(SystemEditorIntent.ResetDefaults) }) }
            }
        }
    }

    state.editingField?.let { field ->
        TextInputDialog(
            title = stringResource(field.title),
            value = state.value(field),
            hint = stringResource(field.hint),
            onSubmit = { onIntent(SystemEditorIntent.SubmitField(it)) },
            onDismiss = { onIntent(SystemEditorIntent.DismissField) },
        )
    }
}

@Composable
private fun EditorField(
    field: SystemField,
    value: String,
    onIntent: (SystemEditorIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    TvButton(
        label = "${stringResource(field.title)} · ${value.ifBlank { stringResource(R.string.common_configure) }}",
        onClick = { onIntent(SystemEditorIntent.EditField(field)) },
        modifier = modifier.fillMaxWidth(),
    )
}
