@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.emebesoft.retroemebe.ui.tutorial

import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import com.emebesoft.retroemebe.R
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.emebesoft.retroemebe.ui.components.TvButton
import com.emebesoft.retroemebe.ui.components.TvPage

private data class TutorialStep(
    val icon: TutorialIcon,
    @StringRes val title: Int,
    @StringRes val body: Int,
    /** Folder tree or file example, shown in monospace: sample content, not a text of the app. */
    val example: String? = null,
)

private val steps = listOf(
    TutorialStep(
        TutorialIcon.DOCUMENT,
        R.string.tutorial_info_title,
        R.string.tutorial_info_body,
    ),
    TutorialStep(
        TutorialIcon.COMPUTER,
        R.string.tutorial_create_title,
        R.string.tutorial_create_body,
    ),
    TutorialStep(
        TutorialIcon.FOLDER,
        R.string.tutorial_place_title,
        R.string.tutorial_place_body,
        """
        ROMs/
        └─ snes/
           ├─ gamelist.xml
           ├─ Super Mario World (Europe).zip
           └─ media/
              └─ box2dfront/
                 └─ Super Mario World (Europe).png
        """.trimIndent(),
    ),
    TutorialStep(
        TutorialIcon.CODE,
        R.string.tutorial_inside_title,
        R.string.tutorial_inside_body,
        """
        <gameList>
          <game>
            <path>./Super Mario World (Europe).zip</path>
            <name>Super Mario World</name>
            <desc>Mario y Luigi viajan a Dinosaur Land…</desc>
            <releasedate>19921014T000000</releasedate>
            <thumbnail>./media/box2dfront/Super Mario World (Europe).png</thumbnail>
          </game>
        </gameList>
        """.trimIndent(),
    ),
    TutorialStep(
        TutorialIcon.IMAGE,
        R.string.tutorial_covers_title,
        R.string.tutorial_covers_body,
    ),
    TutorialStep(
        TutorialIcon.USB,
        R.string.tutorial_copy_title,
        R.string.tutorial_copy_body,
    ),
    TutorialStep(
        TutorialIcon.TV,
        R.string.tutorial_done_title,
        R.string.tutorial_done_body,
    ),
)

/** Step-by-step guide to show games' data and covers from the user's own gamelist.xml. */
@Composable
internal fun TutorialScreen(onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val colors = MaterialTheme.colorScheme
    var page by rememberSaveable { mutableIntStateOf(0) }
    val last = steps.lastIndex
    val nextFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { nextFocus.requestFocus() }
    }

    TvPage {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stringResource(R.string.tutorial_title),
                modifier = Modifier.weight(1f),
                color = colors.onBackground,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                stringResource(R.string.tutorial_step, page + 1, steps.size),
                color = colors.primary,
                fontFamily = FontFamily.Monospace,
                fontSize = 14.sp,
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color(0xFF141C2B), RoundedCornerShape(18.dp))
                .border(1.dp, Color(0xFF2A3550), RoundedCornerShape(18.dp))
                .padding(horizontal = 36.dp, vertical = 24.dp),
        ) {
            AnimatedContent(
                targetState = page,
                transitionSpec = {
                    val forward = targetState > initialState
                    (slideInHorizontally { width -> if (forward) width / 4 else -width / 4 } + fadeIn())
                        .togetherWith(slideOutHorizontally { width -> if (forward) -width / 4 else width / 4 } + fadeOut())
                },
                label = "tutorial",
            ) { index ->
                StepContent(steps[index])
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Dots(page, steps.size, Modifier.weight(1f))
            if (page > 0) TvButton(stringResource(R.string.tutorial_previous), { page -= 1 })
            TvButton(
                stringResource(if (page == last) R.string.tutorial_finish else R.string.tutorial_next),
                { if (page == last) onClose() else page += 1 },
                Modifier.focusRequester(nextFocus),
                highlighted = true,
            )
        }
    }
}

@Composable
private fun StepContent(step: TutorialStep) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(40.dp),
    ) {
        TutorialIconBadge(step.icon, colors.primary, Modifier.size(220.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            Text(stringResource(step.title), color = colors.onBackground, fontSize = 30.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.height(12.dp))
            Text(stringResource(step.body), color = colors.onSurfaceVariant, fontSize = 17.sp, lineHeight = 25.sp)
            step.example?.let { example ->
                Spacer(Modifier.height(16.dp))
                Text(
                    example,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0B111C), RoundedCornerShape(10.dp))
                        .padding(14.dp),
                    color = colors.primary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )
            }
        }
    }
}

/** One dot per step; the current one is wider and lit. */
@Composable
private fun Dots(current: Int, count: Int, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { index ->
            val selected = index == current
            val width by animateDpAsState(if (selected) 28.dp else 10.dp, label = "dot")
            val color by animateColorAsState(if (selected) colors.primary else Color(0xFF34445F), label = "dotColor")
            Box(Modifier.width(width).height(10.dp).background(color, CircleShape))
        }
    }
}
