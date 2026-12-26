package com.giuliano.treinotracker.mobile.ui.plans

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.giuliano.treinotracker.mobile.R
import com.giuliano.treinotracker.mobile.data.DayDraft
import com.giuliano.treinotracker.mobile.data.ExerciseDraft
import com.giuliano.treinotracker.mobile.ui.Formatters
import com.giuliano.treinotracker.shared.Exercise
import com.giuliano.treinotracker.shared.WorkoutDay

private val INCREMENTS_KG = listOf(1.0, 2.5, 5.0)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DayDialog(day: WorkoutDay?, onSave: (DayDraft) -> DayError?, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(day?.name.orEmpty()) }
    var description by rememberSaveable { mutableStateOf(day?.description.orEmpty()) }
    var dayOfWeek by rememberSaveable { mutableIntStateOf(day?.dayOfWeek ?: 1) }
    var error by rememberSaveable { mutableStateOf<DayError?>(null) }
    val weekdays = stringArrayResource(R.array.weekdays)

    FormDialog(
        title = if (day == null) R.string.plans_new_day else R.string.plans_edit_day,
        error = error?.let { R.string.error_name_required },
        onConfirm = {
            error = onSave(DayDraft(name, description, dayOfWeek))
            if (error == null) onDismiss()
        },
        onDismiss = onDismiss,
    ) {
        TextInput(name, { name = it }, R.string.field_name)
        TextInput(description, { description = it }, R.string.field_description)
        Text(stringResource(R.string.field_weekday), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            weekdays.forEachIndexed { index, weekday ->
                FilterChip(
                    selected = dayOfWeek == index + 1,
                    onClick = { dayOfWeek = index + 1 },
                    label = { Text(weekday) },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExerciseDialog(
    exercise: Exercise?,
    onSave: (ExerciseDraft) -> ExerciseError?,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(exercise?.name.orEmpty()) }
    var group by rememberSaveable { mutableStateOf(exercise?.muscleGroup.orEmpty()) }
    var sets by rememberSaveable { mutableStateOf((exercise?.targetSets ?: 3).toString()) }
    var minReps by rememberSaveable { mutableStateOf((exercise?.minReps ?: 8).toString()) }
    var maxReps by rememberSaveable { mutableStateOf((exercise?.maxReps ?: 12).toString()) }
    var rest by rememberSaveable { mutableStateOf((exercise?.defaultRestSeconds ?: 90).toString()) }
    var increment by rememberSaveable {
        mutableDoubleStateOf(exercise?.weightIncrementKg ?: 2.5)
    }
    var error by rememberSaveable { mutableStateOf<ExerciseError?>(null) }
    // Um incremento vindo de backup fora das opções padrão continua disponível.
    val increments = (INCREMENTS_KG + listOfNotNull(exercise?.weightIncrementKg)).distinct().sorted()

    FormDialog(
        title = if (exercise == null) R.string.plans_new_exercise else R.string.plans_edit_exercise,
        error = error?.message(),
        onConfirm = {
            error = onSave(
                ExerciseDraft(
                    name = name,
                    muscleGroup = group,
                    targetSets = sets.toIntOrNull() ?: -1,
                    minReps = minReps.toIntOrNull() ?: -1,
                    maxReps = maxReps.toIntOrNull() ?: -1,
                    restSeconds = rest.toIntOrNull() ?: -1,
                    weightIncrementKg = increment,
                ),
            )
            if (error == null) onDismiss()
        },
        onDismiss = onDismiss,
    ) {
        TextInput(name, { name = it }, R.string.field_name)
        TextInput(group, { group = it }, R.string.field_muscle_group)
        NumberInput(sets, { sets = it }, R.string.field_target_sets)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberInput(minReps, { minReps = it }, R.string.field_min_reps, Modifier.weight(1f))
            NumberInput(maxReps, { maxReps = it }, R.string.field_max_reps, Modifier.weight(1f))
        }
        NumberInput(rest, { rest = it }, R.string.field_rest)
        Text(stringResource(R.string.field_increment), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            increments.forEach { option ->
                FilterChip(
                    selected = increment == option,
                    onClick = { increment = option },
                    label = {
                        Text(stringResource(R.string.weight_kg, Formatters.number(option)))
                    },
                )
            }
        }
    }
}

@StringRes
private fun ExerciseError.message(): Int = when (this) {
    ExerciseError.NAME_REQUIRED -> R.string.error_name_required
    ExerciseError.GROUP_REQUIRED -> R.string.error_group_required
    ExerciseError.INVALID_SETS -> R.string.error_sets
    ExerciseError.INVALID_REPS -> R.string.error_reps
    ExerciseError.INVALID_REST -> R.string.error_rest
}

@Composable
private fun FormDialog(
    @StringRes title: Int,
    @StringRes error: Int?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // O erro fica fora da rolagem para nunca ficar escondido.
                error?.let {
                    Text(stringResource(it), color = MaterialTheme.colorScheme.error)
                }
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    content()
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun TextInput(value: String, onChange: (String) -> Unit, @StringRes label: Int) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun NumberInput(
    value: String,
    onChange: (String) -> Unit,
    @StringRes label: Int,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { text -> onChange(text.filter(Char::isDigit).take(4)) },
        label = { Text(stringResource(label)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier.fillMaxWidth(),
    )
}
