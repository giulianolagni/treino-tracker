package com.giuliano.treinotracker.shared.wear

import com.giuliano.treinotracker.shared.WearProtocolConstants
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Comando enviado pelo relógio ao celular. */
@Serializable
sealed interface WearCommand {

    @Serializable
    @SerialName("start_today_workout")
    data object StartTodayWorkout : WearCommand

    @Serializable
    @SerialName("complete_current_set")
    data class CompleteCurrentSet(val setId: Long, val weightKg: Double, val reps: Int) : WearCommand

    @Serializable
    @SerialName("adjust_weight")
    data class AdjustWeight(val setId: Long, val deltaKg: Double) : WearCommand

    @Serializable
    @SerialName("adjust_reps")
    data class AdjustReps(val setId: Long, val deltaReps: Int) : WearCommand

    @Serializable
    @SerialName("timer_add_seconds")
    data class TimerAddSeconds(val deltaSeconds: Int) : WearCommand

    @Serializable
    @SerialName("timer_skip")
    data object TimerSkip : WearCommand

    @Serializable
    @SerialName("request_sync")
    data object RequestSync : WearCommand
}

/** Caminho do `MessageClient` em que o comando trafega. */
val WearCommand.path: String
    get() = when (this) {
        WearCommand.StartTodayWorkout -> WearProtocolConstants.PATH_CMD_START_WORKOUT
        is WearCommand.CompleteCurrentSet -> WearProtocolConstants.PATH_CMD_COMPLETE_SET
        is WearCommand.AdjustWeight -> WearProtocolConstants.PATH_CMD_ADJUST_WEIGHT
        is WearCommand.AdjustReps -> WearProtocolConstants.PATH_CMD_ADJUST_REPS
        is WearCommand.TimerAddSeconds -> WearProtocolConstants.PATH_CMD_TIMER_ADD_SECONDS
        WearCommand.TimerSkip -> WearProtocolConstants.PATH_CMD_TIMER_SKIP
        WearCommand.RequestSync -> WearProtocolConstants.PATH_CMD_REQUEST_SYNC
    }
