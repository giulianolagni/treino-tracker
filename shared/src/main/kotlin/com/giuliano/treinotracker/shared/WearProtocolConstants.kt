package com.giuliano.treinotracker.shared

/** Caminhos e capabilities da Wearable Data Layer API, comuns ao celular e ao relógio. */
object WearProtocolConstants {

    // DataClient: estado publicado pelo celular.
    const val PATH_ACTIVE_SESSION: String = "/treino/active_session"
    const val PATH_TIMER_STATE: String = "/treino/timer_state"

    // MessageClient: comandos enviados pelo relógio.
    const val PATH_CMD_COMPLETE_SET: String = "/treino/cmd/complete_set"
    const val PATH_CMD_ADJUST_WEIGHT: String = "/treino/cmd/adjust_weight"
    const val PATH_CMD_ADJUST_REPS: String = "/treino/cmd/adjust_reps"
    const val PATH_CMD_TIMER_ADD_SECONDS: String = "/treino/cmd/timer_add_seconds"
    const val PATH_CMD_TIMER_SKIP: String = "/treino/cmd/timer_skip"
    const val PATH_CMD_START_WORKOUT: String = "/treino/cmd/start_workout"
    const val PATH_CMD_REQUEST_SYNC: String = "/treino/cmd/request_sync"

    // CapabilityClient.
    const val CAPABILITY_MOBILE: String = "treino_tracker_mobile"
    const val CAPABILITY_WEAR: String = "treino_tracker_wear"
}
