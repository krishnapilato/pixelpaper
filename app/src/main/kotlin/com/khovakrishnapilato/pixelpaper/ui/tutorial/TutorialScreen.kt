package com.khovakrishnapilato.pixelpaper.ui.tutorial

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.khovakrishnapilato.pixelpaper.R
import kotlinx.coroutines.launch

private enum class Step(@param:StringRes val title: Int, @param:StringRes val body: Int) {
    TABLE(R.string.tutorial_1_title, R.string.tutorial_1_body),
    CAMERA(R.string.tutorial_2_title, R.string.tutorial_2_body),
    GATHER(R.string.tutorial_3_title, R.string.tutorial_3_body),
    RECIPE(R.string.tutorial_4_title, R.string.tutorial_4_body),
    PRIVATE(R.string.tutorial_5_title, R.string.tutorial_5_body),
}

/** Drawn, not photographed: pictures of a screen go stale the moment it changes. */
@Composable
fun TutorialScreen(onDone: () -> Unit, modifier: Modifier = Modifier) {
    val pager = rememberPagerState { Step.entries.size }
    val scope = rememberCoroutineScope()
    val last = pager.currentPage == Step.entries.lastIndex
    Column(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDone) { Text(stringResource(R.string.tutorial_skip)) }
        }
        HorizontalPager(pager, Modifier.weight(1f)) { index ->
            StepPage(Step.entries[index], pager.settledPage == index)
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(24.dp),
        ) {
            Dots(Step.entries.size, pager.currentPage, Modifier.weight(1f))
            Button(
                onClick = {
                    if (last) onDone() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                },
                shapes = ButtonDefaults.shapes(),
                contentPadding = ButtonDefaults.contentPaddingFor(ButtonDefaults.MediumContainerHeight),
                modifier = Modifier.height(ButtonDefaults.MediumContainerHeight),
            ) {
                Text(stringResource(if (last) R.string.tutorial_start else R.string.tutorial_next))
            }
        }
    }
}

@Composable
private fun StepPage(step: Step, active: Boolean) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp),
    ) {
        Box(Modifier.size(280.dp), contentAlignment = Alignment.Center) {
            when (step) {
                Step.TABLE -> TableArt(active)
                Step.CAMERA -> CameraArt(active)
                Step.GATHER -> GatherArt(active)
                Step.RECIPE -> RecipeArt(active)
                Step.PRIVATE -> PrivateArt(active)
            }
        }
        Text(
            text = stringResource(step.title),
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 28.dp, bottom = 12.dp),
        )
        Text(
            text = stringResource(step.body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 420.dp),
        )
    }
}

@Composable
private fun Dots(count: Int, current: Int, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(count) { index ->
            val width by animateDpAsState(
                targetValue = if (index == current) 28.dp else 8.dp,
                animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                label = "dot",
            )
            Box(
                Modifier
                    .width(width)
                    .height(8.dp)
                    .background(
                        if (index == current) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                        CircleShape,
                    ),
            )
        }
    }
}
