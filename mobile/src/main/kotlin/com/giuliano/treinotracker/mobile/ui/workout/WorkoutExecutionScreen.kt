package com.giuliano.treinotracker.mobile.ui.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.giuliano.treinotracker.mobile.R
import com.giuliano.treinotracker.mobile.timer.RestTimerService
import com.giuliano.treinotracker.mobile.timer.RestTimerState
import com.giuliano.treinotracker.mobile.ui.Formatters
import com.giuliano.treinotracker.shared.ProgressionStatus

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutExecutionScreen(viewModel: WorkoutExecutionViewModel, onClose: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val timer by viewModel.timerState.collectAsStateWithLifecycle()
    var confirmFinish by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.isClosed) { if (state.isClosed) onClose() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(state.workoutName)
                        if (!state.isLoading) {
                            Text(
                                stringResource(
                                    R.string.workout_progress,
                                    state.completedSets,
                                    state.totalSets,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                },
            )
        },
        // Ações ficam embaixo, ao alcance do polegar.
        bottomBar = {
            Column(Modifier.navigationBarsPadding()) {
                RestTimerBar(timer, viewModel)
                Button(
                    onClick = { confirmFinish = true },
                    enabled = !state.isLoading && state.summary == null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .heightIn(min = 56.dp),
                ) {
                    Text(
                        stringResource(R.string.workout_finish),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            state.exercises.forEach { exercise ->
                val id = exercise.exercise.id
                item(key = "exercicio-$id") { ExerciseHeader(exercise, viewModel) }
                items(exercise.sets, key = { "serie-${it.set.id}" }) { set ->
                    SetCard(set, viewModel)
                }
                item(key = "extra-$id") {
                    TextButton(
                        onClick = { viewModel.addSet(id) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.workout_add_set))
                    }
                }
            }
        }
    }

    if (confirmFinish) {
        FinishDialog(
            hasCompletedSets = state.completedSets > 0,
            onFinish = viewModel::finishWorkout,
            onDiscard = viewModel::discardWorkout,
            onDismiss = { confirmFinish = false },
        )
    }
    state.summary?.takeUnless { state.isClosed }?.let { SummaryDialog(it, viewModel::dismissSummary) }
}

@Composable
private fun ExerciseHeader(state: ExerciseUiState, viewModel: WorkoutExecutionViewModel) {
    val exercise = state.exercise
    Column(Modifier.padding(top = 8.dp)) {
        Text(exercise.name, style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(
                R.string.workout_exercise_details,
                exercise.muscleGroup,
                exercise.minReps,
                exercise.maxReps,
                Formatters.countdown(exercise.defaultRestSeconds),
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stringResource(R.string.workout_step),
                style = MaterialTheme.typography.labelLarge,
            )
            state.stepOptionsKg.forEach { step ->
                FilterChip(
                    selected = step == state.weightStepKg,
                    onClick = { viewModel.selectWeightStep(exercise.id, step) },
                    label = {
                        Text(stringResource(R.string.weight_kg, Formatters.number(step)))
                    },
                )
            }
        }
    }
}

@Composable
private fun SetCard(state: SetUiState, viewModel: WorkoutExecutionViewModel) {
    val set = state.set
    val checkDescription = stringResource(
        if (set.isCompleted) R.string.workout_uncheck_set else R.string.workout_check_set,
        set.setNumber,
    )
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = if (set.isCompleted) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        } else {
            CardDefaults.cardColors()
        },
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.workout_set_number, set.setNumber),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = state.reference?.let {
                        stringResource(
                            R.string.workout_last,
                            Formatters.number(it.weightKg),
                            it.reps,
                        )
                    } ?: stringResource(R.string.workout_first_time),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).padding(start = 12.dp),
                )
                if (state.progression == ProgressionStatus.IMPROVED) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Text(
                            stringResource(R.string.workout_improved),
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Stepper(
                        value = stringResource(R.string.weight_kg, Formatters.number(set.weightKg)),
                        decreaseLabel = stringResource(R.string.workout_decrease_weight),
                        increaseLabel = stringResource(R.string.workout_increase_weight),
                        onDecrease = { viewModel.decreaseWeight(set.id) },
                        onIncrease = { viewModel.increaseWeight(set.id) },
                    )
                    Stepper(
                        value = pluralStringResource(R.plurals.reps_count, set.reps, set.reps),
                        decreaseLabel = stringResource(R.string.workout_decrease_reps),
                        increaseLabel = stringResource(R.string.workout_increase_reps),
                        onDecrease = { viewModel.adjustReps(set.id, -1) },
                        onIncrease = { viewModel.adjustReps(set.id, 1) },
                    )
                }
                FilledIconToggleButton(
                    checked = set.isCompleted,
                    onCheckedChange = { viewModel.toggleCompleted(set.id) },
                    colors = IconButtonDefaults.filledIconToggleButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        checkedContainerColor = MaterialTheme.colorScheme.primary,
                        checkedContentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .padding(start = 12.dp)
                        .size(width = 72.dp, height = 112.dp)
                        .semantics { contentDescription = checkDescription },
                ) {
                    Icon(
                        painterResource(R.drawable.ic_check),
                        contentDescription = null,
                        modifier = Modifier.size(40.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Stepper(
    value: String,
    decreaseLabel: String,
    increaseLabel: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        StepperButton("−", decreaseLabel, onDecrease)
        Text(
            value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        StepperButton("+", increaseLabel, onIncrease)
    }
}

@Composable
private fun StepperButton(symbol: String, description: String, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier
            .width(64.dp)
            .heightIn(min = 56.dp)
            .semantics { contentDescription = description },
    ) {
        Text(symbol, style = MaterialTheme.typography.headlineMedium)
    }
}

@Composable
private fun RestTimerBar(state: RestTimerState, viewModel: WorkoutExecutionViewModel) {
    if (state == RestTimerState.Idle) return
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            when (state) {
                is RestTimerState.Running -> {
                    Text(
                        stringResource(R.string.timer_running, state.exerciseName),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(
                        Formatters.countdown(state.remainingSeconds),
                        style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.tertiary,
                        fontWeight = FontWeight.Bold,
                    )
                    LinearProgressIndicator(
                        progress = { state.remainingSeconds.toFloat() / state.totalSeconds },
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val step = RestTimerService.STEP_SECONDS
                        val button = Modifier.weight(1f).heightIn(min = 52.dp)
                        FilledTonalButton({ viewModel.subtractRestTime(step) }, button) {
                            Text(stringResource(R.string.timer_subtract_15))
                        }
                        FilledTonalButton({ viewModel.addRestTime(step) }, button) {
                            Text(stringResource(R.string.timer_add_15))
                        }
                        Button(
                            onClick = viewModel::skipRest,
                            modifier = button,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.tertiary,
                            ),
                        ) {
                            Text(stringResource(R.string.timer_skip))
                        }
                    }
                }

                is RestTimerState.Finished -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.timer_finished_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = viewModel::skipRest) {
                        Text(stringResource(R.string.action_ok))
                    }
                }

                RestTimerState.Idle -> Unit
            }
        }
    }
}

/** Sem nenhuma série concluída não há o que registrar: oferece descartar o treino. */
@Composable
private fun FinishDialog(
    hasCompletedSets: Boolean,
    onFinish: () -> Unit,
    onDiscard: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (hasCompletedSets) R.string.finish_title else R.string.discard_title,
                ),
            )
        },
        text = {
            Text(
                stringResource(
                    if (hasCompletedSets) R.string.finish_message else R.string.discard_message,
                ),
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    if (hasCompletedSets) onFinish() else onDiscard()
                },
            ) {
                Text(
                    stringResource(
                        if (hasCompletedSets) R.string.finish_confirm else R.string.discard_confirm,
                    ),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.finish_back)) }
        },
    )
}
