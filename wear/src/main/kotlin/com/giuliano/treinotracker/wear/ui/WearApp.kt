package com.giuliano.treinotracker.wear.ui

import androidx.compose.foundation.background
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.CircularProgressIndicator
import androidx.wear.compose.material.Colors
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.TimeText
import com.giuliano.treinotracker.shared.wear.WearActiveSessionState
import com.giuliano.treinotracker.wear.R
import com.giuliano.treinotracker.wear.RestUiState
import com.giuliano.treinotracker.wear.WearScreen
import com.giuliano.treinotracker.wear.WearUiState

class WearActions(
    val startWorkout: () -> Unit,
    val adjustWeight: (direction: Int) -> Unit,
    val adjustReps: (delta: Int) -> Unit,
    val completeSet: () -> Unit,
    val addRestTime: () -> Unit,
    val skipRest: () -> Unit,
)

private val Green = Color(0xFF4ADE80)
private val Muted = Color(0xFFB8B8B8)
private val Warning = Color(0xFFFFB74D)

/** Fundo preto puro para telas AMOLED. */
private val TreinoColors = Colors(
    primary = Green,
    onPrimary = Color.Black,
    background = Color.Black,
    onBackground = Color.White,
    surface = Color(0xFF202020),
    onSurface = Color.White,
)

@Composable
fun WearApp(state: WearUiState, actions: WearActions) {
    MaterialTheme(colors = TreinoColors) {
        // Cada tela começa do topo da própria lista.
        key(state.screen, state.session?.currentSetId) {
            val listState = rememberScalingLazyListState()
            val rest = state.rest
            Scaffold(
                modifier = Modifier.background(Color.Black),
                timeText = { TimeText() },
                positionIndicator = {
                    if (rest == null) PositionIndicator(scalingLazyListState = listState)
                },
            ) {
                if (rest != null) {
                    RestScreen(rest, state.sendFailed, actions)
                } else {
                    ScalingLazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        state = listState,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val session = state.session
                        if (state.screen == WearScreen.WORKOUT && session != null) {
                            workoutItems(state, session, actions)
                        } else {
                            idleItems(state, actions)
                        }
                    }
                }
            }
        }
    }
}

private fun ScalingLazyListScope.idleItems(state: WearUiState, actions: WearActions) {
    item {
        Label(
            text = stringResource(
                if (state.isPhoneConnected) R.string.phone_connected else R.string.phone_waiting,
            ),
            color = if (state.isPhoneConnected) Green else Warning,
        )
    }
    val session = state.session
    item {
        val suggested = session?.todaySuggestedDayName.orEmpty()
        Title(
            when {
                session == null -> stringResource(R.string.syncing)
                suggested.isEmpty() -> stringResource(R.string.no_workout)
                else -> suggested
            },
        )
    }
    item {
        PrimaryChip(
            text = stringResource(R.string.start_workout),
            enabled = state.isPhoneConnected && !session?.todaySuggestedDayName.isNullOrEmpty(),
            onClick = actions.startWorkout,
        )
    }
    if (state.sendFailed) item { SendError() }
}

private fun ScalingLazyListScope.workoutItems(
    state: WearUiState,
    session: WearActiveSessionState,
    actions: WearActions,
) {
    if (!state.isPhoneConnected) {
        item { Label(stringResource(R.string.phone_waiting), Warning) }
    }
    if (session.currentSetId == null) {
        item { Title(session.workoutDayName) }
        item {
            Label(
                stringResource(
                    if (session.totalSetsCount == 0) {
                        R.string.preparing_workout
                    } else {
                        R.string.all_sets_done
                    },
                ),
            )
        }
        return
    }
    item { Title(session.currentExerciseName) }
    item {
        Label(
            stringResource(
                R.string.set_position,
                session.currentSetNumber,
                session.totalSetsForExercise,
            ),
            Green,
        )
    }
    item {
        val weight = session.previousWeightKg
        val reps = session.previousReps
        Label(
            if (weight != null && reps != null) {
                stringResource(R.string.previous_set, WearFormat.weight(weight), reps)
            } else {
                stringResource(R.string.first_time)
            },
        )
    }
    item {
        Stepper(
            value = stringResource(R.string.weight_value, WearFormat.weight(session.weightKg)),
            decreaseDescription = stringResource(R.string.decrease_weight),
            increaseDescription = stringResource(R.string.increase_weight),
            onStep = actions.adjustWeight,
        )
    }
    item {
        Stepper(
            value = pluralStringResource(R.plurals.reps_value, session.reps, session.reps),
            decreaseDescription = stringResource(R.string.decrease_reps),
            increaseDescription = stringResource(R.string.increase_reps),
            onStep = actions.adjustReps,
        )
    }
    item {
        PrimaryChip(
            text = stringResource(R.string.complete_set),
            onClick = actions.completeSet,
        )
    }
    if (state.sendFailed) item { SendError() }
}

@Composable
private fun RestScreen(rest: RestUiState, sendFailed: Boolean, actions: WearActions) {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            progress = rest.progress,
            modifier = Modifier
                .fillMaxSize()
                .padding(3.dp),
            // Abertura no topo para não cobrir o relógio.
            startAngle = 295f,
            endAngle = 245f,
            indicatorColor = Green,
            strokeWidth = 6.dp,
        )
        Column(
            modifier = Modifier.padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = if (sendFailed) stringResource(R.string.send_failed) else rest.exerciseName,
                color = if (sendFailed) Warning else Muted,
                style = MaterialTheme.typography.caption2,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = WearFormat.countdown(rest.remainingSeconds),
                style = MaterialTheme.typography.display1,
                fontWeight = FontWeight.Bold,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = actions.addRestTime,
                    colors = ButtonDefaults.secondaryButtonColors(),
                ) {
                    Text(stringResource(R.string.add_15))
                }
                Button(onClick = actions.skipRest) {
                    Text(stringResource(R.string.skip))
                }
            }
        }
    }
}

@Composable
private fun Title(text: String) {
    Text(
        text = text,
        modifier = Modifier.padding(horizontal = 16.dp),
        style = MaterialTheme.typography.title3,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun Label(text: String, color: Color = Muted) {
    Text(
        text = text,
        modifier = Modifier.padding(horizontal = 16.dp),
        color = color,
        style = MaterialTheme.typography.caption1,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun SendError() = Label(stringResource(R.string.send_failed), Warning)

@Composable
private fun PrimaryChip(text: String, onClick: () -> Unit, enabled: Boolean = true) {
    Chip(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        colors = ChipDefaults.primaryChipColors(),
        label = {
            Text(
                text = text,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.Bold,
            )
        },
    )
}

@Composable
private fun Stepper(
    value: String,
    decreaseDescription: String,
    increaseDescription: String,
    onStep: (Int) -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        StepButton("−", decreaseDescription) { onStep(-1) }
        Text(
            text = value,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.title3,
            textAlign = TextAlign.Center,
        )
        StepButton("+", increaseDescription) { onStep(1) }
    }
}

@Composable
private fun StepButton(symbol: String, description: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .size(ButtonDefaults.DefaultButtonSize)
            .semantics { contentDescription = description },
        colors = ButtonDefaults.secondaryButtonColors(),
    ) {
        Text(symbol, style = MaterialTheme.typography.title1)
    }
}

@Preview(widthDp = 192, heightDp = 192)
@Composable
private fun WearAppPreview() {
    WearApp(
        state = WearUiState(
            isPhoneConnected = true,
            rest = RestUiState(remainingSeconds = 90, totalSeconds = 120, exerciseName = "Supino"),
        ),
        actions = WearActions({}, {}, {}, {}, {}, {}),
    )
}
