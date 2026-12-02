package com.khovakrishnapilato.pixelpaper.stress

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.khovakrishnapilato.pixelpaper.R
import com.khovakrishnapilato.pixelpaper.ui.components.ActionIcon

/** Only in the demo. A test that shows what it does while it does it, and leaves nothing behind. */
@Composable
fun StressScreen(test: StressTest, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val state by test.progress.collectAsStateWithLifecycle()
    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.stress_title)) },
                navigationIcon = { ActionIcon(R.drawable.ic_back, R.string.action_back, onBack) },
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                end = 16.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "intro") {
                Text(
                    text = stringResource(R.string.stress_body),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            item(key = "phases") { Phases(state) }
            if (state.memory.isNotEmpty()) item(key = "memory") { Memory(state) }
            if (state.finished || state.error != null) item(key = "result") { Result(test, state) }
            item(key = "actions") { Actions(test, state) }
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
    }
}

@Composable
private fun Phases(state: StressState) {
    Card {
        Phase.entries.filter { it != Phase.DONE }.forEach { phase ->
            val ordinal = state.phase?.ordinal ?: -1
            val active = state.running && phase == state.phase
            val done = phase.ordinal < ordinal || state.finished
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                when {
                    active -> LoadingIndicator(Modifier.size(24.dp))
                    done -> Icon(painterResource(R.drawable.ic_check), null, tint = MaterialTheme.colorScheme.primary)
                    else -> Icon(painterResource(R.drawable.ic_remove), null, tint = MaterialTheme.colorScheme.outline)
                }
                Text(stringResource(phase.label), Modifier.weight(1f))
                val seconds = state.phaseMillis[phase]?.let { "%.1f s".format(it / MILLIS) }
                val count = if (active && state.total > 1) "${state.done} / ${state.total}" else null
                (seconds ?: count)?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        if (state.running) {
            LinearWavyProgressIndicator(
                progress = { overall(state) },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
        }
    }
}

private fun overall(state: StressState): Float {
    val phases = Phase.entries.size - 1
    val inside = if (state.total == 0) 0f else state.done.toFloat() / state.total
    return (((state.phase?.ordinal ?: 0) + inside) / phases).coerceIn(0f, 1f)
}

/** The line that has to stay flat. */
@Composable
private fun Memory(state: StressState) {
    val line = MaterialTheme.colorScheme.primary
    val ceiling = MaterialTheme.colorScheme.error
    Card {
        Text(stringResource(R.string.stress_memory), style = MaterialTheme.typography.titleMedium)
        Text(
            text = stringResource(
                R.string.stress_memory_now,
                state.memory.last().pssMb,
                state.peakPssMb,
                state.limitMb,
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Canvas(Modifier.fillMaxWidth().height(120.dp)) {
            val top = maxOf(state.limitMb / CHART_SHARE, state.memory.maxOf { it.pssMb } * HEADROOM)
            val last = state.memory.last().atMillis.coerceAtLeast(1)
            val path = Path()
            state.memory.forEachIndexed { index, reading ->
                val x = size.width * reading.atMillis / last
                val y = size.height * (1f - reading.pssMb / top)
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, line, style = Stroke(2.dp.toPx()))
            if (state.peakPssMb > 0) {
                val y = size.height * (1f - state.peakPssMb / top)
                drawLine(ceiling.copy(alpha = PEAK_ALPHA), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
            }
        }
    }
}

@Composable
private fun Result(test: StressTest, state: StressState) {
    val context = LocalContext.current
    val summary = test.summary(state)
    Card {
        Text(
            text = stringResource(if (state.error == null) R.string.stress_passed else R.string.stress_stopped),
            style = MaterialTheme.typography.titleLarge,
        )
        Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FilledTonalButton(
            onClick = {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, summary)
                context.startActivity(Intent.createChooser(send, null))
            },
        ) { Text(stringResource(R.string.action_share)) }
    }
}

@Composable
private fun Actions(test: StressTest, state: StressState) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 4.dp)) {
        if (state.running) {
            OutlinedButton(onClick = test::cancel) { Text(stringResource(R.string.action_cancel)) }
        } else {
            Button(
                onClick = test::start,
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(if (state.phase == null) R.string.tutorial_start else R.string.stress_again)) }
            if (state.phase != null || state.leftover) {
                OutlinedButton(onClick = test::clean) { Text(stringResource(R.string.stress_clean)) }
            }
        }
    }
}

private val Phase.label: Int
    get() = when (this) {
        Phase.PREPARE -> R.string.stress_prepare
        Phase.IMPORT -> R.string.work_importing
        Phase.PREVIEW -> R.string.stress_preview
        Phase.EDIT -> R.string.stress_edit
        Phase.GATHER -> R.string.stress_gather
        Phase.WRITE -> R.string.stress_write
        Phase.DONE -> R.string.stress_passed
    }

private const val MILLIS = 1000f
private const val CHART_SHARE = 4f
private const val HEADROOM = 1.25f
private const val PEAK_ALPHA = 0.6f
