@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.emebesoft.retroemebe.ui.installedapps

import androidx.compose.ui.res.stringResource
import com.emebesoft.retroemebe.R
import com.emebesoft.retroemebe.ui.components.asString
import android.graphics.drawable.Drawable
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import androidx.core.graphics.drawable.toBitmap
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.emebesoft.retroemebe.data.InstalledApp
import com.emebesoft.retroemebe.ui.components.TvButton
import com.emebesoft.retroemebe.ui.components.TvPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Every other app on the TV, as banners, so RetroEmebe can be the home screen. */
@Composable
internal fun InstalledAppsScreen(
    state: InstalledAppsState,
    onIntent: (InstalledAppsIntent) -> Unit,
    loadImage: (InstalledApp) -> Drawable?,
) {
    BackHandler { onIntent(InstalledAppsIntent.Back) }
    val colors = MaterialTheme.colorScheme
    val firstFocus = remember { FocusRequester() }
    val backFocus = remember { FocusRequester() }
    LaunchedEffect(state.apps.isEmpty()) {
        withFrameNanos { }
        runCatching { if (state.apps.isEmpty()) backFocus.requestFocus() else firstFocus.requestFocus() }
    }
    TvPage {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stringResource(R.string.systems_apps),
                modifier = Modifier.weight(1f),
                color = colors.onBackground,
                fontSize = 29.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-0.8).sp,
            )
            TvButton(stringResource(R.string.common_back), { onIntent(InstalledAppsIntent.Back) }, Modifier.focusRequester(backFocus))
        }
        state.error?.let { Text(it.asString(), color = colors.error) }
        when {
            state.loading -> Text(stringResource(R.string.installed_apps_searching), color = colors.onSurfaceVariant)
            state.apps.isEmpty() -> Text(stringResource(R.string.installed_apps_empty), color = colors.onSurfaceVariant)
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(5),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(6.dp),
        ) {
            itemsIndexed(state.apps, key = { _, app -> app.packageName }) { index, app ->
                AppCard(
                    app = app,
                    loadImage = loadImage,
                    onClick = { onIntent(InstalledAppsIntent.Launch(app)) },
                    modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier,
                )
            }
        }
    }
}

@Composable
private fun AppCard(
    app: InstalledApp,
    loadImage: (InstalledApp) -> Drawable?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    var focused by remember { mutableStateOf(false) }
    val image by produceState<ImageBitmap?>(null, app.packageName) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val drawable = loadImage(app) ?: return@runCatching null
                // Banners are 16:9; icons are drawn square in the middle of the card.
                if (app.hasBanner) drawable.toBitmap(320, 180).asImageBitmap()
                else drawable.toBitmap(128, 128).asImageBitmap()
            }.getOrNull()
        }
    }
    Column(
        modifier = modifier
            .scale(if (focused) 1.06f else 1f)
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(shape)
                .background(Color(0xFF202B44), shape)
                .border(if (focused) 3.dp else 1.dp, if (focused) colors.primary else Color(0xFF34445F), shape),
            contentAlignment = Alignment.Center,
        ) {
            image?.let { bitmap ->
                if (app.hasBanner) {
                    Image(bitmap, contentDescription = app.label, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else {
                    Image(bitmap, contentDescription = app.label, modifier = Modifier.size(56.dp))
                }
            }
        }
        Text(
            app.label,
            modifier = Modifier.padding(top = 6.dp),
            color = if (focused) colors.primary else colors.onSurface,
            fontSize = 14.sp,
            fontWeight = if (focused) FontWeight.Bold else FontWeight.Normal,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
