package com.giuliano.treinotracker.mobile.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.giuliano.treinotracker.mobile.R
import com.giuliano.treinotracker.mobile.ui.Formatters
import com.giuliano.treinotracker.shared.WorkoutDay

@Composable
fun HomeScreen(viewModel: HomeViewModel, onOpenWorkout: (Long) -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshToday() }
    LaunchedEffect(viewModel) { viewModel.openWorkout.collect(onOpenWorkout) }

    if (state.isLoading) return
    val canStart = state.activeSession == null
    val weekdays = stringArrayResource(R.array.weekdays)

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        state.activeSession?.let { session ->
            item {
                Button(
                    onClick = viewModel::resumeWorkout,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 80.dp),
                    shape = MaterialTheme.shapes.large,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.tertiary,
                        contentColor = MaterialTheme.colorScheme.onTertiary,
                    ),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            stringResource(R.string.home_resume),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(session.workoutDayName, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        state.featuredDay?.let { day ->
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp)) {
                        Text(
                            text = if (state.isFeaturedToday) {
                                stringResource(R.string.home_today, weekdays[day.dayOfWeek - 1])
                            } else {
                                stringResource(R.string.home_next, weekdays[day.dayOfWeek - 1])
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(day.name, style = MaterialTheme.typography.headlineMedium)
                        Text(
                            day.description,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = { viewModel.startWorkout(day.id) },
                            enabled = canStart,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
                        ) {
                            Text(
                                stringResource(R.string.home_start),
                                style = MaterialTheme.typography.titleLarge,
                            )
                        }
                        if (!canStart) {
                            Text(
                                stringResource(R.string.home_finish_active_first),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                    }
                }
            }
        }

        item { SectionTitle(stringResource(R.string.home_last_session)) }
        item { LastSessionCard(state.lastSession) }

        if (state.otherDays.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.home_other_days)) }
            items(state.otherDays, key = { it.id }) { day ->
                DayRow(day, weekdays[day.dayOfWeek - 1], canStart) {
                    viewModel.startWorkout(day.id)
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun LastSessionCard(summary: LastSessionSummary?) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            if (summary == null) {
                Text(stringResource(R.string.home_no_session))
            } else {
                Text(summary.workoutName, style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(
                        R.string.home_last_session_details,
                        Formatters.date(summary.startedAtEpochMs),
                        Formatters.duration(summary.durationMs),
                        Formatters.number(summary.volumeKg),
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DayRow(day: WorkoutDay, weekday: String, canStart: Boolean, onStart: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    weekday,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(day.name, style = MaterialTheme.typography.titleMedium)
            }
            OutlinedButton(
                onClick = onStart,
                enabled = canStart,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.home_start_short))
            }
        }
    }
}
