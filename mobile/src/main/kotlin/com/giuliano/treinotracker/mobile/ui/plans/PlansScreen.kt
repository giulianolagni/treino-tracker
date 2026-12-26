package com.giuliano.treinotracker.mobile.ui.plans

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.giuliano.treinotracker.mobile.R
import com.giuliano.treinotracker.mobile.ui.Formatters
import com.giuliano.treinotracker.shared.Exercise

/** Identificador usado enquanto o formulário é de um item novo. */
private const val NEW = 0L

@Composable
fun PlansScreen(viewModel: PlansViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var editingDayId by rememberSaveable { mutableStateOf<Long?>(null) }
    var editingExerciseId by rememberSaveable { mutableStateOf<Long?>(null) }
    var exerciseDayId by rememberSaveable { mutableStateOf(NEW) }

    if (state.isLoading) return

    fun editExercise(dayId: Long, exerciseId: Long) {
        exerciseDayId = dayId
        editingExerciseId = exerciseId
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Button(
                onClick = { editingDayId = NEW },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) {
                Text(stringResource(R.string.plans_new_day))
            }
        }
        itemsIndexed(state.days, key = { _, item -> item.day.id }) { index, item ->
            DayCard(
                item = item,
                expanded = state.expandedDayId == item.day.id,
                showArchived = state.showArchived,
                canMoveUp = index > 0,
                canMoveDown = index < state.days.lastIndex,
                viewModel = viewModel,
                onEditDay = { editingDayId = item.day.id },
                onAddExercise = { editExercise(item.day.id, NEW) },
                onEditExercise = { editExercise(item.day.id, it) },
            )
        }
    }

    editingDayId?.let { id ->
        DayDialog(
            day = state.days.firstOrNull { it.day.id == id }?.day,
            onSave = { viewModel.saveDay(id.takeIf { it != NEW }, it) },
            onDismiss = { editingDayId = null },
        )
    }
    editingExerciseId?.let { id ->
        ExerciseDialog(
            exercise = state.days.flatMap { it.exercises }.firstOrNull { it.id == id },
            onSave = { viewModel.saveExercise(exerciseDayId, id.takeIf { it != NEW }, it) },
            onDismiss = { editingExerciseId = null },
        )
    }
}

@Composable
private fun DayCard(
    item: PlanDay,
    expanded: Boolean,
    showArchived: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    viewModel: PlansViewModel,
    onEditDay: () -> Unit,
    onAddExercise: () -> Unit,
    onEditExercise: (Long) -> Unit,
) {
    val day = item.day
    val weekday = stringArrayResource(R.array.weekdays)[day.dayOfWeek - 1]

    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .clickable(
                        onClickLabel = stringResource(
                            if (expanded) R.string.plans_collapse else R.string.plans_expand,
                        ),
                    ) { viewModel.toggleDay(day.id) }
                    .padding(start = 16.dp, top = 12.dp, bottom = 12.dp),
            ) {
                Text(
                    if (day.isActive) weekday else stringResource(R.string.plans_inactive, weekday),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (day.isActive) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outline
                    },
                )
                Text(day.name, style = MaterialTheme.typography.titleMedium)
                if (day.description.isNotBlank()) {
                    Text(
                        day.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            MoveButtons(canMoveUp, canMoveDown) { viewModel.moveDay(day.id, it) }
        }

        if (!expanded) return@Card

        Row(Modifier.padding(horizontal = 8.dp)) {
            TextButton(onClick = onEditDay) { Text(stringResource(R.string.plans_edit_day)) }
            TextButton(onClick = { viewModel.setDayActive(day.id, !day.isActive) }) {
                Text(
                    stringResource(
                        if (day.isActive) R.string.plans_deactivate else R.string.plans_activate,
                    ),
                )
            }
        }
        HorizontalDivider()

        if (item.exercises.isEmpty()) {
            Text(stringResource(R.string.plans_no_exercises), Modifier.padding(16.dp))
        }
        item.exercises.forEachIndexed { index, exercise ->
            ExerciseRow(exercise) {
                IconAction(R.drawable.ic_edit, R.string.plans_edit_exercise) {
                    onEditExercise(exercise.id)
                }
                IconAction(R.drawable.ic_archive, R.string.plans_archive) {
                    viewModel.setExerciseArchived(exercise.id, true)
                }
                MoveButtons(index > 0, index < item.exercises.lastIndex) {
                    viewModel.moveExercise(exercise.id, it)
                }
            }
        }

        OutlinedButton(
            onClick = onAddExercise,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).heightIn(min = 48.dp),
        ) {
            Text(stringResource(R.string.plans_new_exercise))
        }

        if (item.archived.isNotEmpty()) {
            TextButton(
                onClick = viewModel::toggleArchived,
                modifier = Modifier.padding(horizontal = 8.dp),
            ) {
                Text(
                    stringResource(
                        if (showArchived) {
                            R.string.plans_hide_archived
                        } else {
                            R.string.plans_show_archived
                        },
                        item.archived.size,
                    ),
                )
            }
            if (showArchived) {
                item.archived.forEach { exercise ->
                    ExerciseRow(exercise) {
                        TextButton(
                            onClick = { viewModel.setExerciseArchived(exercise.id, false) },
                        ) {
                            Text(stringResource(R.string.plans_restore))
                        }
                    }
                }
            }
        }
    }
}

/** Ações embaixo dos dados, para o nome não ficar espremido em telas estreitas. */
@Composable
private fun ExerciseRow(exercise: Exercise, actions: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp, end = 4.dp)) {
        Text(exercise.name, style = MaterialTheme.typography.titleSmall)
        Text(
            stringResource(
                R.string.plans_exercise_details,
                exercise.muscleGroup,
                exercise.targetSets,
                exercise.minReps,
                exercise.maxReps,
                Formatters.countdown(exercise.defaultRestSeconds),
                Formatters.number(exercise.weightIncrementKg),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            actions()
        }
        HorizontalDivider()
    }
}

@Composable
private fun MoveButtons(canMoveUp: Boolean, canMoveDown: Boolean, onMove: (Int) -> Unit) {
    IconAction(R.drawable.ic_up, R.string.plans_move_up, canMoveUp) { onMove(-1) }
    IconAction(R.drawable.ic_down, R.string.plans_move_down, canMoveDown) { onMove(1) }
}

@Composable
private fun IconAction(
    @DrawableRes icon: Int,
    @StringRes description: Int,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(painterResource(icon), contentDescription = stringResource(description))
    }
}
