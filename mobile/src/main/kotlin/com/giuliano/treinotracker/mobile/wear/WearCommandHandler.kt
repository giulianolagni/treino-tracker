package com.giuliano.treinotracker.mobile.wear

import com.giuliano.treinotracker.mobile.data.WorkoutRepository
import com.giuliano.treinotracker.mobile.timer.RestTimer
import com.giuliano.treinotracker.shared.SetLog
import com.giuliano.treinotracker.shared.WorkoutAnalytics
import com.giuliano.treinotracker.shared.suggestedFor
import com.giuliano.treinotracker.shared.wear.WearCommand
import java.time.LocalDate
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Executa os comandos do relógio. Séries só são alteradas se pertencerem ao treino em andamento,
 * para que um relógio desatualizado não reescreva o histórico.
 */
class WearCommandHandler(
    private val repository: WorkoutRepository,
    private val timer: RestTimer,
    private val currentDayOfWeek: () -> Int = { LocalDate.now().dayOfWeek.value },
    private val timerContext: CoroutineContext = Dispatchers.Main.immediate,
) {

    /** [WearCommand.RequestSync] não altera nada: quem chama sempre republica o estado. */
    suspend fun handle(command: WearCommand) {
        when (command) {
            WearCommand.StartTodayWorkout -> startTodayWorkout()
            is WearCommand.CompleteCurrentSet -> completeSet(command)
            is WearCommand.AdjustWeight -> updateActiveSet(command.setId) {
                it.copy(weightKg = WorkoutAnalytics.adjustWeight(it.weightKg, command.deltaKg))
            }
            is WearCommand.AdjustReps -> updateActiveSet(command.setId) {
                it.copy(reps = (it.reps + command.deltaReps).coerceAtLeast(0))
            }
            is WearCommand.TimerAddSeconds -> withContext(timerContext) {
                if (command.deltaSeconds >= 0) {
                    timer.addSeconds(command.deltaSeconds)
                } else {
                    timer.subtractSeconds(-command.deltaSeconds)
                }
            }
            WearCommand.TimerSkip -> withContext(timerContext) { timer.skip() }
            WearCommand.RequestSync -> Unit
        }
    }

    private suspend fun startTodayWorkout() {
        repository.seedIfEmpty()
        val session = repository.getActiveSession()
            ?: repository.observeWorkoutDays().first()
                .suggestedFor(currentDayOfWeek())
                ?.let { repository.startSession(it.id) }
            ?: return
        repository.ensureSetsForSession(session.id)
    }

    private suspend fun completeSet(command: WearCommand.CompleteCurrentSet) {
        var completedNow = false
        val saved = updateActiveSet(command.setId) {
            if (it.isCompleted) {
                it
            } else {
                completedNow = true
                it.copy(
                    weightKg = WorkoutAnalytics.adjustWeight(command.weightKg, 0.0),
                    reps = command.reps.coerceAtLeast(0),
                    isCompleted = true,
                )
            }
        }
        if (saved == null || !completedNow) return
        val rest = repository.observeAllExercises().first()
            .firstOrNull { it.id == saved.exerciseId }
            ?.defaultRestSeconds
            ?: saved.restSeconds
        withContext(timerContext) { timer.start(rest, saved.exerciseName, saved.id) }
    }

    private suspend fun updateActiveSet(setId: Long, transform: (SetLog) -> SetLog): SetLog? {
        val sessionId = repository.getActiveSession()?.id ?: return null
        return repository.updateSet(setId) {
            if (it.sessionId == sessionId) transform(it) else it
        }?.takeIf { it.sessionId == sessionId }
    }
}
