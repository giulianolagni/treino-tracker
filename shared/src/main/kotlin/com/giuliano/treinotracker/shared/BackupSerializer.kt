package com.giuliano.treinotracker.shared

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull

/** O texto informado não é um backup que este aplicativo consiga restaurar. */
class InvalidBackupException(message: String, cause: Throwable? = null) :
    IllegalArgumentException(message, cause)

object BackupSerializer {

    private val format = Json {
        prettyPrint = true
        encodeDefaults = true
    }

    fun encode(payload: BackupPayload): String =
        format.encodeToString(BackupPayload.serializer(), payload)

    /** Lê e valida um backup. Qualquer falha é devolvida como [InvalidBackupException]. */
    fun decode(json: String): Result<BackupPayload> = try {
        val root = format.parseToJsonElement(json) as? JsonObject
            ?: throw InvalidBackupException("O backup não é um objeto JSON.")
        // A versão é conferida antes do restante, cujo formato depende dela.
        checkSchemaVersion(root)
        val payload = format.decodeFromJsonElement<BackupPayload>(root)
        validate(payload)
        Result.success(payload)
    } catch (e: InvalidBackupException) {
        Result.failure(e)
    } catch (e: IllegalArgumentException) {
        // Inclui SerializationException e as validações dos próprios modelos.
        Result.failure(InvalidBackupException("Backup corrompido ou incompleto.", e))
    }

    private fun checkSchemaVersion(root: JsonObject) {
        val version = (root["schemaVersion"] as? JsonPrimitive)
            ?.takeUnless { it.isString }
            ?.intOrNull
            ?: throw InvalidBackupException("Backup sem versão de schema.")
        if (version != BackupPayload.CURRENT_SCHEMA_VERSION) {
            throw InvalidBackupException("Versão de backup não suportada: $version.")
        }
    }

    private fun validate(payload: BackupPayload) {
        val ids = sequenceOf(
            payload.workoutDays.map { it.id },
            payload.exercises.map { it.id },
            payload.sessions.map { it.id },
            payload.setLogs.map { it.id },
        )
        if (ids.any { list -> list.any { it <= 0 } || list.size != list.toSet().size }) {
            throw InvalidBackupException("Backup com identificadores inválidos ou repetidos.")
        }
        if (payload.sessions.count { it.finishedAtEpochMs == null } > 1) {
            throw InvalidBackupException("Backup com mais de um treino em andamento.")
        }
    }
}
