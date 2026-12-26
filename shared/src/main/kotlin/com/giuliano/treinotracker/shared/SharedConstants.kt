package com.giuliano.treinotracker.shared

/** Constantes comuns aos aplicativos de celular e relógio. */
object SharedConstants {
    /**
     * Versão do protocolo de sincronização entre celular e relógio.
     * Deve ser incrementada quando o formato das mensagens mudar de forma incompatível.
     */
    const val PROTOCOL_VERSION: Int = 1

    /** Prefixo dos caminhos usados na Wearable Data Layer API. */
    const val DATA_LAYER_PATH_PREFIX: String = "/treinotracker"
}
