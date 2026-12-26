package com.giuliano.treinotracker.wear

import android.app.Application
import com.giuliano.treinotracker.wear.data.WearDataRepository

class WearApplication : Application() {
    /** Único por processo: alimentado pela tela aberta e pelo serviço de escuta. */
    val dataRepository: WearDataRepository by lazy { WearDataRepository(this) }
}
