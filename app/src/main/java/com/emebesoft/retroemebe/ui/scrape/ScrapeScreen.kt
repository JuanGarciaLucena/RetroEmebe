@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.emebesoft.retroemebe.ui.scrape

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.emebesoft.retroemebe.ui.components.ErrorDetailsDialog
import com.emebesoft.retroemebe.ui.components.TvButton
import com.emebesoft.retroemebe.ui.components.TvPage

@Composable
internal fun ScrapeScreen(state: ScrapeState, onIntent: (ScrapeIntent) -> Unit) {
    BackHandler { onIntent(ScrapeIntent.Back) }
    val system = state.system ?: return
    val focus = remember { FocusRequester() }
    val blocker = state.busyElsewhere
    LaunchedEffect(state.choosingPlatform, state.running, blocker != null) { focus.requestFocus() }

    TvPage {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                if (state.choosingPlatform) "Plataforma de Libretro" else "Escanear · ${system.name}",
                modifier = Modifier.weight(1f),
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
            )
            if (state.running) {
                TvButton(
                    if (state.stopping) "Pausando…" else "Pausar",
                    { onIntent(ScrapeIntent.Stop) },
                    Modifier.focusRequester(focus),
                )
                TvButton("Seguir en segundo plano", { onIntent(ScrapeIntent.Close) })
            } else {
                TvButton(
                    "Volver",
                    { onIntent(ScrapeIntent.Back) },
                    if (state.choosingPlatform) Modifier.focusRequester(focus) else Modifier,
                )
            }
        }

        if (state.choosingPlatform) {
            if (state.loadingPlatforms) Text("Cargando plataformas…")
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(state.platforms, key = { it.name }) { item ->
                    TvButton(
                        item.name,
                        { onIntent(ScrapeIntent.SelectPlatform(item)) },
                        Modifier.fillMaxWidth(),
                        highlighted = item == state.platform,
                    )
                }
            }
        } else {
            val selected = state.platform
            val progress = state.progress
            Text(selected?.name ?: "Elige la plataforma que corresponde a esta consola.")
            if (blocker != null) {
                Text("Hay un escaneo en curso de ${blocker.systemName}. Solo se puede escanear un sistema a la vez.")
                TvButton(
                    "Pausar el escaneo de ${blocker.systemName}",
                    { onIntent(ScrapeIntent.Stop) },
                    Modifier.focusRequester(focus),
                )
            } else if (!state.running) {
                val primary = Modifier.focusRequester(focus)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (selected != null) {
                        TvButton(
                            if (progress?.let { it.processed < it.total } == true) {
                                "Reanudar escaneo"
                            } else "Escanear juegos",
                            { onIntent(ScrapeIntent.Start(retryMissing = false)) },
                            primary,
                            highlighted = true,
                        )
                    }
                    TvButton(
                        "Elegir plataforma",
                        { onIntent(ScrapeIntent.ChoosePlatform) },
                        if (selected == null) primary else Modifier,
                    )
                }
                if (selected != null && (progress?.missing ?: 1) > 0) {
                    TvButton("Reintentar juegos sin ficha", { onIntent(ScrapeIntent.Start(retryMissing = true)) })
                }
            }
            state.status?.let { Text(it) }
            progress?.let {
                Text("${it.processed} de ${it.total} juegos")
                Text("${it.found} con ficha · ${it.missing} sin coincidencia")
                it.currentGame?.let { name -> Text(name, maxLines = 1) }
            }
        }
    }

    state.dialogError?.let { details ->
        ErrorDetailsDialog("Error de scraping", details) { onIntent(ScrapeIntent.DismissError) }
    }
}
