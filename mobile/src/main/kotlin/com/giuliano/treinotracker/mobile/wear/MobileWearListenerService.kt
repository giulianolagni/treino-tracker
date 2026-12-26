package com.giuliano.treinotracker.mobile.wear

import android.util.Log
import com.giuliano.treinotracker.mobile.TreinoApplication
import com.giuliano.treinotracker.shared.wear.WearProtocolSerializer
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking

/** Recebe os comandos do relógio, mesmo com o app do celular fechado. */
class MobileWearListenerService : WearableListenerService() {

    override fun onMessageReceived(event: MessageEvent) {
        val command = WearProtocolSerializer.decodeCommand(event.data) ?: return
        val app = application as TreinoApplication
        // Chamado fora da thread principal. Bloquear aqui mantém os comandos em ordem e o serviço
        // vivo até a gravação e o reenvio do estado terminarem.
        runBlocking {
            try {
                app.wearCommandHandler.handle(command)
                app.wearSync.publishSnapshot()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Falha ao executar o comando ${event.path}", e)
            }
        }
    }

    private companion object {
        const val TAG = "MobileWearListener"
    }
}
