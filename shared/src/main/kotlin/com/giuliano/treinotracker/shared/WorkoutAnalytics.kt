package com.giuliano.treinotracker.shared

import kotlin.math.abs
import kotlin.math.roundToLong

/** Cálculos puros de desempenho, usados pelo celular e pelo relógio. */
object WorkoutAnalytics {

    /**
     * Ao aumentar a carga, a série conta como melhoria se mantiver ao menos esta fração das
     * repetições anteriores.
     */
    const val MIN_REPS_RATIO_AFTER_LOAD_INCREASE: Double = 0.6

    private const val TOLERANCE = 1e-6

    /** Soma [deltaKg] à carga, sem ficar negativa e com duas casas decimais. */
    fun adjustWeight(weightKg: Double, deltaKg: Double): Double =
        ((weightKg + deltaKg).coerceAtLeast(0.0) * 100).roundToLong() / 100.0

    /** 1RM estimado pela fórmula de Epley. */
    fun estimate1RM(weightKg: Double, reps: Int): Double = when {
        weightKg <= 0.0 || reps <= 0 -> 0.0
        reps == 1 -> weightKg
        else -> weightKg * (1 + reps / 30.0)
    }

    fun calculateSetVolume(weightKg: Double, reps: Int): Double =
        if (weightKg <= 0.0 || reps <= 0) 0.0 else weightKg * reps

    /** Volume total das séries concluídas. */
    fun calculateSessionVolume(sets: List<SetLog>): Double =
        sets.filter { it.isCompleted }.sumOf { calculateSetVolume(it.weightKg, it.reps) }

    /**
     * Compara uma série com a de referência.
     *
     * Com a mesma carga, decidem as repetições (o que também cobre exercícios sem carga externa).
     * Com cargas diferentes, há melhoria se a carga subiu mantendo repetições razoáveis, ou se o
     * 1RM estimado ou o volume da série aumentaram.
     */
    fun compareSetProgression(
        currentWeight: Double,
        currentReps: Int,
        previousWeight: Double?,
        previousReps: Int?,
    ): ProgressionStatus {
        if (previousWeight == null || previousReps == null) return ProgressionStatus.FIRST_TIME

        if (abs(currentWeight - previousWeight) <= TOLERANCE) {
            return when {
                currentReps > previousReps -> ProgressionStatus.IMPROVED
                currentReps < previousReps -> ProgressionStatus.REGRESSED
                else -> ProgressionStatus.MAINTAINED
            }
        }

        val keptReasonableReps = currentReps > 0 &&
            currentReps >= previousReps * MIN_REPS_RATIO_AFTER_LOAD_INCREASE
        val oneRmDelta = estimate1RM(currentWeight, currentReps) -
            estimate1RM(previousWeight, previousReps)
        val volumeDelta = calculateSetVolume(currentWeight, currentReps) -
            calculateSetVolume(previousWeight, previousReps)

        return when {
            currentWeight > previousWeight && keptReasonableReps -> ProgressionStatus.IMPROVED
            oneRmDelta > TOLERANCE || volumeDelta > TOLERANCE -> ProgressionStatus.IMPROVED
            abs(oneRmDelta) <= TOLERANCE && abs(volumeDelta) <= TOLERANCE ->
                ProgressionStatus.MAINTAINED
            else -> ProgressionStatus.REGRESSED
        }
    }

    /**
     * Compara as séries concluídas de uma sessão com as de uma sessão anterior. A progressão de cada
     * exercício considera a melhor série (maior 1RM estimado) das duas sessões, e os recordes são
     * relativos a [previousSets].
     */
    fun compareSessions(currentSets: List<SetLog>, previousSets: List<SetLog>): SessionComparison {
        val currentVolume = calculateSessionVolume(currentSets)
        val previousVolume = calculateSessionVolume(previousSets)
        val previousByExercise = previousSets.filter { it.isCompleted }.groupBy { it.exerciseId }

        val exercises = currentSets
            .filter { it.isCompleted }
            .groupBy { it.exerciseId }
            .map { (exerciseId, sets) ->
                val previous = previousByExercise[exerciseId].orEmpty()
                val best = sets.maxWith(bestSetOrder)
                val previousBest = previous.maxWithOrNull(bestSetOrder)
                ExerciseProgressSummary(
                    exerciseId = exerciseId,
                    exerciseName = best.exerciseName,
                    currentVolumeKg = calculateSessionVolume(sets),
                    previousVolumeKg = calculateSessionVolume(previous),
                    bestWeightKg = sets.maxOf { it.weightKg },
                    bestEstimated1RmKg = estimate1RM(best.weightKg, best.reps),
                    status = compareSetProgression(
                        currentWeight = best.weightKg,
                        currentReps = best.reps,
                        previousWeight = previousBest?.weightKg,
                        previousReps = previousBest?.reps,
                    ),
                )
            }

        return SessionComparison(
            currentVolumeKg = currentVolume,
            previousVolumeKg = previousVolume,
            volumeDeltaPercent = if (previousVolume > 0.0) {
                (currentVolume - previousVolume) / previousVolume * 100.0
            } else {
                null
            },
            exercises = exercises,
            personalRecords = detectPersonalRecords(currentSets, previousSets),
        )
    }

    /**
     * Detecta recordes de carga máxima e de 1RM estimado por exercício.
     *
     * [historicalSets] não deve conter as séries da própria sessão avaliada. Um exercício sem
     * histórico não gera recorde, e igualar a marca anterior também não.
     */
    fun detectPersonalRecords(
        currentSets: List<SetLog>,
        historicalSets: List<SetLog>,
    ): List<PersonalRecord> {
        val history = historicalSets.filter { it.isValidForRecord() }.groupBy { it.exerciseId }

        return currentSets
            .filter { it.isValidForRecord() }
            .groupBy { it.exerciseId }
            .flatMap { (exerciseId, sets) ->
                val previous = history[exerciseId] ?: return@flatMap emptyList()
                listOfNotNull(
                    recordOrNull(PersonalRecordType.MAX_WEIGHT, sets, previous) { it.weightKg },
                    recordOrNull(PersonalRecordType.ESTIMATED_1RM, sets, previous) {
                        estimate1RM(it.weightKg, it.reps)
                    },
                )
            }
    }

    private val bestSetOrder: Comparator<SetLog> =
        compareBy({ estimate1RM(it.weightKg, it.reps) }, { it.weightKg }, { it.reps })

    private fun SetLog.isValidForRecord(): Boolean = isCompleted && weightKg > 0.0 && reps > 0

    private fun recordOrNull(
        type: PersonalRecordType,
        current: List<SetLog>,
        previous: List<SetLog>,
        metric: (SetLog) -> Double,
    ): PersonalRecord? {
        val best = current.maxWith(compareBy(metric).thenBy { it.reps })
        val previousValue = previous.maxOf(metric)
        val value = metric(best)
        if (value <= previousValue + TOLERANCE) return null
        return PersonalRecord(
            exerciseId = best.exerciseId,
            exerciseName = best.exerciseName,
            type = type,
            value = value,
            previousValue = previousValue,
            weightKg = best.weightKg,
            reps = best.reps,
        )
    }
}
