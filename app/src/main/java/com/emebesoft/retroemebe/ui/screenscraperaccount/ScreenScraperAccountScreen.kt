@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.emebesoft.retroemebe.ui.screenscraperaccount

import androidx.compose.ui.res.stringResource
import com.emebesoft.retroemebe.R
import com.emebesoft.retroemebe.ui.components.asString
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.emebesoft.retroemebe.ui.components.TextInputDialog
import com.emebesoft.retroemebe.ui.components.TvButton
import com.emebesoft.retroemebe.ui.components.TvPage

@Composable
internal fun ScreenScraperAccountScreen(state: ScreenScraperAccountState, onIntent: (ScreenScraperAccountIntent) -> Unit) {
    BackHandler { onIntent(ScreenScraperAccountIntent.Back) }
    val colors = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { focus.requestFocus() }
    }
    TvPage {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stringResource(R.string.screenscraper_account_title),
                modifier = Modifier.weight(1f),
                color = colors.onBackground,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
            )
            TvButton(stringResource(R.string.common_back), { onIntent(ScreenScraperAccountIntent.Back) })
        }
        Text(
            stringResource(R.string.screenscraper_intro).let { intro ->
                if (state.developerBuiltIn) intro else stringResource(R.string.screenscraper_intro_developer, intro)
            },
            color = colors.onSurfaceVariant,
            fontSize = 14.sp,
        )
        state.fields.forEachIndexed { index, field ->
            TvButton(
                stringResource(
                    R.string.screenscraper_field_value,
                    stringResource(field.title),
                    state.shown(field) ?: stringResource(R.string.screenscraper_not_set),
                ),
                { onIntent(ScreenScraperAccountIntent.Edit(field)) },
                Modifier.width(620.dp).then(if (index == 0) Modifier.focusRequester(focus) else Modifier),
            )
        }
        TvButton(
            stringResource(if (state.testing) R.string.screenscraper_testing else R.string.screenscraper_test),
            { if (!state.testing) onIntent(ScreenScraperAccountIntent.Test) },
            Modifier.width(620.dp),
            highlighted = true,
        )
        TvButton(stringResource(R.string.screenscraper_clear), { onIntent(ScreenScraperAccountIntent.Clear) }, Modifier.width(620.dp))
        state.result?.let { Text(it.asString(), color = colors.primary) }
        state.error?.let { Text(it.asString(), color = colors.error) }
    }
    state.editing?.let { field ->
        TextInputDialog(
            title = stringResource(field.title),
            value = state.value(field),
            hint = stringResource(field.hint),
            secret = field.secret,
            onSubmit = { onIntent(ScreenScraperAccountIntent.Submit(it)) },
            onDismiss = { onIntent(ScreenScraperAccountIntent.DismissField) },
        )
    }
}
