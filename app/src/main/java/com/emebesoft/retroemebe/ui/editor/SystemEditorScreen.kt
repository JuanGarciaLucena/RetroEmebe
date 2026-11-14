@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.emebesoft.retroemebe.ui.editor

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
internal fun SystemEditorScreen(state: EditorState, onIntent: (EditorIntent) -> Unit) {
    BackHandler { onIntent(EditorIntent.Close) }
    val colors = MaterialTheme.colorScheme
    val initialFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { initialFocus.requestFocus() }

    TvPage {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "Ajustar sistema",
                modifier = Modifier.weight(1f),
                color = colors.onBackground,
                fontSize = 27.sp,
                fontWeight = FontWeight.Bold,
            )
            TvButton("Cancelar", { onIntent(EditorIntent.Close) })
            TvButton("Guardar", { onIntent(EditorIntent.Save) }, highlighted = true)
        }

        state.error?.let { Text(it, color = colors.error) }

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
                    Text("Carpeta detectada", color = colors.onSurfaceVariant)
                    Text(state.folder, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            item { EditorField(SystemField.CORE, state.core, onIntent) }
            state.detectedCore?.let { detected ->
                item {
                    Text(
                        when {
                            state.coreTyped && detected != state.core ->
                                "RetroArch usa «$detected» para estos juegos, pero se usará el núcleo que has escrito."
                            state.coreTyped -> "RetroArch también usa «$detected» para estos juegos."
                            else -> "Detectado en RetroArch: «$detected». Se usará ese al jugar."
                        },
                        color = colors.onSurfaceVariant,
                        fontSize = 14.sp,
                    )
                }
            }
            item { EditorField(SystemField.EXTENSIONS, state.extensions, onIntent) }
            if (state.customized) {
                item { TvButton("Restaurar valores por defecto", { onIntent(EditorIntent.ResetDefaults) }) }
            }
        }
    }

    state.editingField?.let { field ->
        TextInputDialog(
            title = field.title,
            value = state.value(field),
            hint = field.hint,
            onSubmit = { onIntent(EditorIntent.SubmitField(it)) },
            onDismiss = { onIntent(EditorIntent.DismissField) },
        )
    }
}

@Composable
private fun EditorField(
    field: SystemField,
    value: String,
    onIntent: (EditorIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    TvButton(
        label = "${field.title} · ${value.ifBlank { "Configurar" }}",
        onClick = { onIntent(EditorIntent.EditField(field)) },
        modifier = modifier.fillMaxWidth(),
    )
}
