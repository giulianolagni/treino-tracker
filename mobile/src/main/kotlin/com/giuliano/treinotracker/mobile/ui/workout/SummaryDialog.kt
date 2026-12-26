package com.giuliano.treinotracker.mobile.ui.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.giuliano.treinotracker.mobile.R
import com.giuliano.treinotracker.mobile.ui.Formatters
import com.giuliano.treinotracker.shared.PersonalRecordType

@Composable
fun SummaryDialog(summary: WorkoutSummary, onDismiss: () -> Unit) {
    AlertDialog(
        // Só sai pelo botão, para o resumo não se perder em um toque acidental.
        onDismissRequest = {},
        title = { Text(stringResource(R.string.summary_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(summary.workoutName, style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(
                        R.string.summary_duration,
                        Formatters.duration(summary.durationMs),
                    ),
                )
                Text(stringResource(R.string.summary_sets, summary.completedSets))
                Text(
                    stringResource(
                        R.string.summary_volume,
                        Formatters.number(summary.totalVolumeKg),
                    ),
                )
                Text(
                    text = summary.volumeDeltaPercent?.let {
                        stringResource(R.string.summary_delta, Formatters.percent(it))
                    } ?: stringResource(R.string.summary_no_previous),
                    color = if ((summary.volumeDeltaPercent ?: 0.0) > 0.0) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                Text(
                    stringResource(R.string.summary_records),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.padding(top = 12.dp),
                )
                if (summary.personalRecords.isEmpty()) {
                    Text(stringResource(R.string.summary_no_records))
                }
                summary.personalRecords.forEach { record ->
                    val label = when (record.type) {
                        PersonalRecordType.MAX_WEIGHT -> R.string.summary_record_weight
                        PersonalRecordType.ESTIMATED_1RM -> R.string.summary_record_1rm
                    }
                    Text(
                        stringResource(
                            label,
                            record.exerciseName,
                            Formatters.number(record.value),
                            Formatters.number(record.previousValue),
                        ),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.summary_close)) }
        },
    )
}
