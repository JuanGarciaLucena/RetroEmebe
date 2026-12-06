@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.emebesoft.retroemebe.ui.scraping

import androidx.compose.ui.res.stringResource
import com.emebesoft.retroemebe.R
import com.emebesoft.retroemebe.ui.components.asString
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
import androidx.tv.material3.MaterialTheme
import com.emebesoft.retroemebe.BuildConfig
import androidx.tv.material3.Text
import com.emebesoft.retroemebe.ui.components.ErrorDetailsDialog
import com.emebesoft.retroemebe.ui.components.TvButton
import com.emebesoft.retroemebe.ui.components.TvPage

@Composable
internal fun ScrapingScreen(state: ScrapingState, onIntent: (ScrapingIntent) -> Unit) {
    BackHandler { onIntent(ScrapingIntent.Back) }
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
                if (state.choosingPlatform) stringResource(R.string.scraping_platform_title) else stringResource(R.string.scraping_title, system.name),
                modifier = Modifier.weight(1f),
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
            )
            if (state.running) {
                TvButton(
                    stringResource(if (state.stopping) R.string.scraping_pausing else R.string.scraping_pause),
                    { onIntent(ScrapingIntent.Stop) },
                    Modifier.focusRequester(focus),
                )
                TvButton(stringResource(R.string.scraping_background), { onIntent(ScrapingIntent.Close) })
            } else {
                TvButton(
                    stringResource(R.string.common_back),
                    { onIntent(ScrapingIntent.Back) },
                    if (state.choosingPlatform) Modifier.focusRequester(focus) else Modifier,
                )
            }
        }

        if (state.choosingPlatform) {
            if (state.loadingPlatforms) Text(stringResource(R.string.scraping_loading_platforms))
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(state.platforms, key = { it.name }) { item ->
                    TvButton(
                        item.name,
                        { onIntent(ScrapingIntent.SelectPlatform(item)) },
                        Modifier.fillMaxWidth(),
                        highlighted = item == state.platform,
                    )
                }
            }
        } else {
            val selected = state.platform
            val progress = state.progress
            Text(
                when {
                    state.usesScreenScraper -> stringResource(R.string.scraping_source_screenscraper)
                    BuildConfig.SCREENSCRAPER -> stringResource(R.string.scraping_source_libretro_hint)
                    else -> stringResource(R.string.scraping_source_libretro)
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
            )
            Text(stringResource(R.string.scraping_platform, selected?.name ?: stringResource(R.string.scraping_platform_choose)))
            if (blocker != null) {
                Text(stringResource(R.string.scraping_busy_elsewhere, blocker.systemName))
                TvButton(
                    stringResource(R.string.scraping_pause_other, blocker.systemName),
                    { onIntent(ScrapingIntent.Stop) },
                    Modifier.focusRequester(focus),
                )
            } else if (!state.running) {
                val primary = Modifier.focusRequester(focus)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (selected != null) {
                        TvButton(
                            stringResource(
                                if (progress?.let { it.processed < it.total } == true) R.string.scraping_resume
                                else R.string.scraping_start,
                            ),
                            { onIntent(ScrapingIntent.Start(retryMissing = false)) },
                            primary,
                            highlighted = true,
                        )
                    }
                    TvButton(
                        stringResource(R.string.scraping_choose_platform),
                        { onIntent(ScrapingIntent.ChoosePlatform) },
                        if (selected == null) primary else Modifier,
                    )
                }
                if (selected != null && (progress?.missing ?: 1) > 0) {
                    TvButton(stringResource(R.string.scraping_retry_missing), { onIntent(ScrapingIntent.Start(retryMissing = true)) })
                }
            }
            state.status?.let { Text(stringResource(it)) }
            progress?.let {
                Text(stringResource(R.string.scraping_progress, it.processed, it.total))
                Text(stringResource(R.string.scraping_results, it.found, it.missing))
                it.currentGame?.let { name -> Text(name, maxLines = 1) }
                it.notice?.let { notice -> Text(notice.asString(), color = MaterialTheme.colorScheme.error) }
            }
        }
    }

    state.dialogError?.let { problem ->
        val details = listOfNotNull(problem.message?.asString(), problem.details).joinToString("\n\n")
        ErrorDetailsDialog(stringResource(R.string.scraping_error_title), details) { onIntent(ScrapingIntent.DismissError) }
    }
}
