package com.giuliano.treinotracker.shared.wear

import com.giuliano.treinotracker.shared.SharedConstants
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/**
 * Converte as mensagens da Data Layer. A leitura devolve `null` para conteúdo corrompido ou de
 * outra versão do protocolo, em vez de lançar exceção.
 */
object WearProtocolSerializer {

    private const val VERSION_KEY = "protocolVersion"

    private val format = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    @Serializable
    private data class CommandEnvelope(
        val command: WearCommand,
        val protocolVersion: Int = SharedConstants.PROTOCOL_VERSION,
    )

    fun encode(state: WearActiveSessionState): ByteArray =
        encode(WearActiveSessionState.serializer(), state)

    fun encode(state: WearTimerState): ByteArray = encode(WearTimerState.serializer(), state)

    fun encode(command: WearCommand): ByteArray =
        encode(CommandEnvelope.serializer(), CommandEnvelope(command))

    fun decodeSession(bytes: ByteArray): WearActiveSessionState? =
        decode(WearActiveSessionState.serializer(), bytes)

    fun decodeTimer(bytes: ByteArray): WearTimerState? = decode(WearTimerState.serializer(), bytes)

    fun decodeCommand(bytes: ByteArray): WearCommand? =
        decode(CommandEnvelope.serializer(), bytes)?.command

    private fun <T> encode(serializer: KSerializer<T>, value: T): ByteArray =
        format.encodeToString(serializer, value).encodeToByteArray()

    private fun <T> decode(serializer: KSerializer<T>, bytes: ByteArray): T? = try {
        val root = format.parseToJsonElement(bytes.decodeToString()) as? JsonObject
        val version = (root?.get(VERSION_KEY) as? JsonPrimitive)?.intOrNull
        if (root != null && version == SharedConstants.PROTOCOL_VERSION) {
            format.decodeFromJsonElement(serializer, root)
        } else {
            null
        }
    } catch (_: IllegalArgumentException) {
        // Inclui SerializationException.
        null
    }
}
