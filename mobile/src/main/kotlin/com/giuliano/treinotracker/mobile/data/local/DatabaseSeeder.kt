package com.giuliano.treinotracker.mobile.data.local

import androidx.room.withTransaction
import com.giuliano.treinotracker.mobile.data.local.entity.toEntity
import com.giuliano.treinotracker.shared.Exercise
import com.giuliano.treinotracker.shared.WorkoutDay

/** Rotina inicial de 5 dias. São dados comuns do banco, que o usuário pode editar livremente. */
object DatabaseSeeder {

    private const val HEAVY_REST_SECONDS = 120
    private const val LIGHT_REST_SECONDS = 90

    /** Grava a rotina inicial somente se não houver nenhum dia cadastrado. */
    suspend fun seedIfEmpty(database: TreinoDatabase): Boolean = database.withTransaction {
        if (database.workoutDayDao().count() > 0) return@withTransaction false

        routine.forEachIndexed { dayIndex, seed ->
            val day = WorkoutDay(
                dayOfWeek = dayIndex + 1,
                name = seed.name,
                description = seed.description,
                orderIndex = dayIndex,
            )
            val dayId = database.workoutDayDao().insert(day.toEntity())
            seed.exercises.forEachIndexed { exerciseIndex, exercise ->
                database.exerciseDao().insert(
                    exercise.copy(workoutDayId = dayId, orderIndex = exerciseIndex).toEntity(),
                )
            }
        }
        true
    }

    private data class DaySeed(
        val name: String,
        val description: String,
        val exercises: List<Exercise>,
    )

    private fun exercise(
        name: String,
        muscleGroup: String,
        sets: Int,
        reps: IntRange,
        restSeconds: Int = LIGHT_REST_SECONDS,
    ) = Exercise(
        workoutDayId = 0,
        name = name,
        muscleGroup = muscleGroup,
        targetSets = sets,
        minReps = reps.first,
        maxReps = reps.last,
        defaultRestSeconds = restSeconds,
        weightIncrementKg = 2.5,
    )

    /** Na ordem de segunda a sexta. */
    private val routine = listOf(
        DaySeed(
            name = "Peito e Tríceps",
            description = "Empurrar: peitoral e tríceps",
            exercises = listOf(
                exercise("Supino Reto", "Peito", 4, 6..10, HEAVY_REST_SECONDS),
                exercise("Supino Inclinado com Halteres", "Peito", 3, 8..12, HEAVY_REST_SECONDS),
                exercise("Crucifixo", "Peito", 3, 10..12),
                exercise("Tríceps Pulley", "Tríceps", 3, 10..12),
                exercise("Tríceps Testa", "Tríceps", 3, 8..12),
            ),
        ),
        DaySeed(
            name = "Costas e Bíceps",
            description = "Puxar: dorsais e bíceps",
            exercises = listOf(
                exercise("Puxada Frontal", "Costas", 4, 8..12, HEAVY_REST_SECONDS),
                exercise("Remada Curvada", "Costas", 4, 8..10, HEAVY_REST_SECONDS),
                exercise("Remada Baixa", "Costas", 3, 10..12),
                exercise("Rosca Direta", "Bíceps", 3, 8..12),
                exercise("Rosca Martelo", "Bíceps", 3, 10..12),
            ),
        ),
        DaySeed(
            name = "Pernas",
            description = "Quadríceps, posteriores e panturrilhas",
            exercises = listOf(
                exercise("Agachamento Livre", "Quadríceps", 4, 6..10, HEAVY_REST_SECONDS),
                exercise("Leg Press 45°", "Quadríceps", 4, 8..12, HEAVY_REST_SECONDS),
                exercise("Cadeira Extensora", "Quadríceps", 3, 10..15),
                exercise("Mesa Flexora", "Posteriores", 3, 10..12),
                exercise("Panturrilha em Pé", "Panturrilhas", 4, 12..15),
            ),
        ),
        DaySeed(
            name = "Ombros e Trapézio",
            description = "Deltoides e trapézio",
            exercises = listOf(
                exercise("Desenvolvimento com Halteres", "Ombros", 4, 8..12, HEAVY_REST_SECONDS),
                exercise("Elevação Lateral", "Ombros", 4, 10..15),
                exercise("Elevação Frontal", "Ombros", 3, 10..12),
                exercise("Crucifixo Inverso", "Ombros", 3, 10..15),
                exercise("Encolhimento", "Trapézio", 4, 10..12),
            ),
        ),
        DaySeed(
            name = "Braços / Livre",
            description = "Bíceps, tríceps e antebraços",
            exercises = listOf(
                exercise("Rosca Alternada", "Bíceps", 3, 8..12),
                exercise("Tríceps Corda", "Tríceps", 3, 10..12),
                exercise("Rosca Scott", "Bíceps", 3, 8..12),
                exercise("Tríceps Francês", "Tríceps", 3, 10..12),
                exercise("Antebraço", "Antebraços", 3, 12..15),
            ),
        ),
    )
}
