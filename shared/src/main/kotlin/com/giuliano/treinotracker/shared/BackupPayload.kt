package com.giuliano.treinotracker.shared

import kotlinx.serialization.Required
import kotlinx.serialization.Serializable

/**
 * Conteúdo completo de um backup. Todos os campos são obrigatórios no JSON: como restaurar um backup
 * substitui os dados locais, um documento incompleto não pode ser lido como um backup vazio.
 */
@Serializable
data class BackupPayload(
    @Required val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAtEpochMs: Long,
    val workoutDays: List<WorkoutDay>,
    val exercises: List<Exercise>,
    val sessions: List<WorkoutSession>,
    val setLogs: List<SetLog>,
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION: Int = 1
    }
}
