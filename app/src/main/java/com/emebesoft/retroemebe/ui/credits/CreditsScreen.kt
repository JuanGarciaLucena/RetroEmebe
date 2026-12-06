@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.emebesoft.retroemebe.ui.credits

import androidx.compose.ui.res.stringResource
import com.emebesoft.retroemebe.R
import com.emebesoft.retroemebe.model.UiText
import com.emebesoft.retroemebe.ui.components.asString
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.emebesoft.retroemebe.BuildConfig
import com.emebesoft.retroemebe.ui.components.TvButton
import com.emebesoft.retroemebe.ui.components.TvPage

/** A section of the credits; the body is made of sentences joined with spaces. */
private data class CreditSection(val title: UiText, val body: List<UiText>)

/** What this version uses from others, and under which terms. */
private fun sections(): List<CreditSection> = buildList {
    add(
        CreditSection(
            UiText.res(R.string.credits_app_title, BuildConfig.VERSION_NAME),
            listOfNotNull(
                UiText.res(R.string.credits_app_body),
                if (BuildConfig.SCRAPER) null else UiText.res(R.string.credits_app_body_gamelist),
            ),
        ),
    )
    if (BuildConfig.CONSOLE_PICTURES) {
        add(CreditSection(UiText.res(R.string.credits_pictures_title), listOf(UiText.res(R.string.credits_pictures_body))))
    }
    if (BuildConfig.WIKIPEDIA) {
        add(CreditSection(UiText.res(R.string.credits_wikipedia_title), listOf(UiText.res(R.string.credits_wikipedia_body))))
    }
    if (BuildConfig.SCRAPER) add(
        CreditSection(
            UiText.res(R.string.credits_scraper_title),
            listOfNotNull(
                UiText.res(R.string.credits_scraper_body),
                if (BuildConfig.SCREENSCRAPER) UiText.res(R.string.credits_scraper_body_screenscraper) else null,
            ),
        ),
    )
    add(CreditSection(UiText.res(R.string.credits_libraries_title), listOf(UiText.res(R.string.credits_libraries_body))))
}

@Composable
internal fun CreditsScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val colors = MaterialTheme.colorScheme
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { first.requestFocus() }
    }
    TvPage {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stringResource(R.string.settings_credits),
                modifier = Modifier.weight(1f),
                color = colors.onBackground,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
            )
            TvButton(stringResource(R.string.common_back), onBack)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(sections()) { index, section ->
                SectionCard(section, if (index == 0) Modifier.focusRequester(first) else Modifier)
            }
        }
    }
}

/** Focusable so the remote can scroll through the list. */
@Composable
private fun SectionCard(section: CreditSection, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    var focused by remember { mutableStateOf(false) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .background(Color(0xFF141C2B), shape)
            .border(if (focused) 2.dp else 1.dp, if (focused) colors.primary else Color(0xFF2A3550), shape)
            .padding(16.dp),
    ) {
        Text(section.title.asString(), color = colors.primary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(section.body.map { it.asString() }.joinToString(" "), color = colors.onSurface, fontSize = 14.sp, lineHeight = 20.sp)
    }
}
