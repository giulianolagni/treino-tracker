package com.giuliano.treinotracker.wear.data

import com.giuliano.treinotracker.wear.WearApplication
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.WearableListenerService

/** Recebe o estado publicado pelo celular mesmo sem a tela do relógio aberta. */
class WearSyncListenerService : WearableListenerService() {

    override fun onDataChanged(events: DataEventBuffer) {
        (application as WearApplication).dataRepository.onDataChanged(events)
    }
}
