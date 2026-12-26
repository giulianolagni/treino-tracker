package com.giuliano.treinotracker.mobile.wear

import android.content.Context
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.tasks.await

/** Entrega um item de dados ao relógio. Pode lançar quando a Data Layer está indisponível. */
fun interface WearDataPublisher {
    suspend fun publish(path: String, data: ByteArray)
}

class DataClientPublisher(context: Context) : WearDataPublisher {

    private val dataClient by lazy { Wearable.getDataClient(context.applicationContext) }

    override suspend fun publish(path: String, data: ByteArray) {
        // Urgente: sem isso a entrega pode atrasar vários minutos.
        val request = PutDataRequest.create(path).setData(data).setUrgent()
        dataClient.putDataItem(request).await()
    }
}
