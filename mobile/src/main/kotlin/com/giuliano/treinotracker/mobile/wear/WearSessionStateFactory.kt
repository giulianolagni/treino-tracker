package com.giuliano.treinotracker.mobile.wear

import com.giuliano.treinotracker.shared.SetLog
import com.giuliano.treinotracker.shared.WorkoutSession
import com.giuliano.treinotracker.shared.wear.WearActiveSessionState

/**
 * Série que o relógio deve mostrar: a próxima pendente do exercício em que se está treinando ou,
 * terminado ele, a primeira pendente na ordem da ficha.
 */
fun currentSet(sets: List<SetLog>): SetLog? {
    val pending = sets.filterNot { it.isCompleted }
    val lastDone = sets.filter { it.isCompleted }.maxByOrNull { it.completedAtEpochMs ?: 0 }
    return pending.firstOrNull { it.exerciseId == lastDone?.exerciseId } ?: pending.firstOrNull()
}

/**
 * [sets] deve estar na ordem da ficha e [references] são as séries da última execução do exercício
 * da série atual. O horário de publicação é preenchido no envio.
 */
fun activeSessionState(
    session: WorkoutSession,
    suggestedDayName: String,
    sets: List<SetLog>,
    weightIncrementKg: Double?,
    references: List<SetLog>,
): WearActiveSessionState {
    val current = currentSet(sets)
    val reference = current?.let { set ->
        references.firstOrNull { it.setNumber == set.setNumber } ?: references.lastOrNull()
    }
    val base = WearActiveSessionState(
        hasActiveSession = true,
        sessionId = session.id,
        workoutDayName = session.workoutDayName,
        todaySuggestedDayName = suggestedDayName,
        completedSetsCount = sets.count { it.isCompleted },
        totalSetsCount = sets.size,
        updatedAtEpochMs = 0,
    )
    if (current == null) return base
    return base.copy(
        currentExerciseId = current.exerciseId,
        currentExerciseName = current.exerciseName,
        currentSetId = current.id,
        currentSetNumber = current.setNumber,
        totalSetsForExercise = sets.count { it.exerciseId == current.exerciseId },
        weightKg = current.weightKg,
        weightIncrementKg = weightIncrementKg ?: base.weightIncrementKg,
        reps = current.reps,
        previousWeightKg = reference?.weightKg,
        previousReps = reference?.reps,
    )
}
