package com.giuliano.treinotracker.wear.data

import com.giuliano.treinotracker.shared.wear.WearActiveSessionState
import com.giuliano.treinotracker.shared.wear.WearCommand
import com.giuliano.treinotracker.shared.wear.WearTimerState
import kotlinx.coroutines.flow.StateFlow

/** Ligação do relógio com o celular. */
interface WearSyncClient {
    /** Nulo enquanto nada foi recebido do celular. */
    val session: StateFlow<WearActiveSessionState?>
    val timer: StateFlow<WearTimerState?>
    val isPhoneConnected: StateFlow<Boolean>

    /** Atualiza a conexão e relê o último estado publicado. */
    suspend fun refresh()

    /** Devolve `false` se o comando não pôde ser entregue ao celular. */
    suspend fun send(command: WearCommand): Boolean
}
