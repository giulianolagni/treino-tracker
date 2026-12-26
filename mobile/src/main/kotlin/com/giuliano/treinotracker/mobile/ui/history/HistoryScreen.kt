package com.giuliano.treinotracker.mobile.ui.history

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.giuliano.treinotracker.mobile.R
import com.giuliano.treinotracker.mobile.ui.Formatters
import com.giuliano.treinotracker.mobile.ui.theme.Ambar

private const val SESSIONS_TAB = 0

@Composable
fun HistoryScreen(viewModel: HistoryViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(SESSIONS_TAB) }

    // Criado aqui para a lista manter a posição ao voltar do detalhe.
    val sessionListState = rememberLazyListState()

    if (state.isLoading) return

    val detail = state.detail
    if (tab == SESSIONS_TAB && detail != null) {
        BackHandler(onBack = viewModel::closeSession)
        SessionDetails(detail, viewModel::closeSession)
        return
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        TabRow(selectedTabIndex = tab) {
            listOf(R.string.history_sessions, R.string.history_evolution)
                .forEachIndexed { index, label ->
                    Tab(
                        selected = tab == index,
                        onClick = { tab = index },
                        text = { Text(stringResource(label)) },
                    )
                }
        }
        if (tab == SESSIONS_TAB) {
            SessionList(state.sessions, sessionListState, viewModel::openSession)
        } else {
            Evolution(state, viewModel)
        }
    }
}

@Composable
private fun SessionList(
    sessions: List<SessionItem>,
    listState: LazyListState,
    onOpen: (Long) -> Unit,
) {
    if (sessions.isEmpty()) {
        EmptyMessage(R.string.history_empty)
        return
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(sessions, key = { it.id }) { session ->
            Card(onClick = { onOpen(session.id) }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    SessionSummary(session)
                }
            }
        }
    }
}

@Composable
private fun SessionSummary(session: SessionItem) {
    Text(session.workoutName, style = MaterialTheme.typography.titleMedium)
    Text(
        Formatters.dateTime(session.startedAtEpochMs),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
        stringResource(
            R.string.history_session_details,
            Formatters.duration(session.durationMs),
            Formatters.number(session.volumeKg),
            pluralStringResource(
                R.plurals.sets_count,
                session.completedSets,
                session.completedSets,
            ),
        ),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun SessionDetails(detail: SessionDetail, onBack: () -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            TextButton(onClick = onBack) { Text(stringResource(R.string.history_back)) }
            SessionSummary(detail.session)
            if (detail.notes.isNotBlank()) Text(detail.notes)
        }
        if (detail.exercises.isEmpty()) {
            item { Text(stringResource(R.string.history_no_sets)) }
        }
        items(detail.exercises) { exercise ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(exercise.name, style = MaterialTheme.typography.titleMedium)
                    exercise.sets.forEach { set ->
                        Text(
                            stringResource(
                                R.string.history_set,
                                set.setNumber,
                                Formatters.number(set.weightKg),
                                pluralStringResource(R.plurals.reps_count, set.reps, set.reps),
                            ),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Evolution(state: HistoryUiState, viewModel: HistoryViewModel) {
    val selected = state.selectedExercise
    if (selected == null) {
        EmptyMessage(R.string.history_no_exercises)
        return
    }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ExerciseSelector(state.exercises, selected, viewModel::selectExercise)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChartMetric.entries.forEach { metric ->
                FilterChip(
                    selected = state.metric == metric,
                    onClick = { viewModel.selectMetric(metric) },
                    label = { Text(stringResource(metric.label())) },
                )
            }
        }
        if (state.points.size < 2) {
            Text(
                stringResource(R.string.history_not_enough),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
            )
            return@Column
        }
        state.recordIndex?.let { index ->
            val record = state.points[index]
            Text(
                stringResource(
                    R.string.history_record,
                    Formatters.number(record.value),
                    Formatters.shortDate(record.epochMs),
                ),
                style = MaterialTheme.typography.titleMedium,
                color = Ambar,
            )
        }
        EvolutionChart(
            points = state.points,
            recordIndex = state.recordIndex,
            description = stringResource(
                R.string.history_chart_description,
                stringResource(state.metric.label()),
                selected.name,
                state.points.size,
                Formatters.number(state.points.first().value),
                Formatters.number(state.points.last().value),
            ),
        )
    }
}

@Composable
private fun ExerciseSelector(
    options: List<ExerciseOption>,
    selected: ExerciseOption,
    onSelect: (Long) -> Unit,
) {
    var open by remember { mutableStateOf(false) }

    @Composable
    fun label(option: ExerciseOption): String = stringResource(
        if (option.isArchived) R.string.history_option_archived else R.string.history_option,
        option.name,
        option.dayName,
    )

    Box {
        OutlinedButton(
            onClick = { open = true },
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        ) {
            Text(label(selected), textAlign = TextAlign.Center)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(label(option)) },
                    onClick = {
                        open = false
                        onSelect(option.id)
                    },
                )
            }
        }
    }
}

@StringRes
private fun ChartMetric.label(): Int = when (this) {
    ChartMetric.MAX_WEIGHT -> R.string.metric_max_weight
    ChartMetric.ESTIMATED_1RM -> R.string.metric_1rm
    ChartMetric.VOLUME -> R.string.metric_volume
}

@Composable
private fun EmptyMessage(@StringRes message: Int) {
    Text(
        stringResource(message),
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(32.dp),
    )
}
