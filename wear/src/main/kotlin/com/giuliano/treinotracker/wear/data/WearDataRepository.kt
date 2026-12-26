package com.giuliano.treinotracker.wear.data

import android.content.Context
import android.util.Log
import com.giuliano.treinotracker.shared.WearProtocolConstants
import com.giuliano.treinotracker.shared.wear.WearActiveSessionState
import com.giuliano.treinotracker.shared.wear.WearCommand
import com.giuliano.treinotracker.shared.wear.WearProtocolSerializer
import com.giuliano.treinotracker.shared.wear.WearTimerState
import com.giuliano.treinotracker.shared.wear.path
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.CapabilityInfo
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.Node
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.tasks.await

class WearDataRepository(context: Context) : WearSyncClient {

    private val dataClient = Wearable.getDataClient(context.applicationContext)
    private val messageClient = Wearable.getMessageClient(context.applicationContext)
    private val capabilityClient = Wearable.getCapabilityClient(context.applicationContext)

    private val mutableSession = MutableStateFlow<WearActiveSessionState?>(null)
    private val mutableTimer = MutableStateFlow<WearTimerState?>(null)
    private val mutableConnected = MutableStateFlow(false)

    override val session: StateFlow<WearActiveSessionState?> = mutableSession.asStateFlow()
    override val timer: StateFlow<WearTimerState?> = mutableTimer.asStateFlow()
    override val isPhoneConnected: StateFlow<Boolean> = mutableConnected.asStateFlow()

    private val dataListener = DataClient.OnDataChangedListener(::onDataChanged)
    private val capabilityListener = CapabilityClient.OnCapabilityChangedListener {
        mutableConnected.value = it.hasReachableNode()
    }
    private var isDataListening = false
    private var isCapabilityListening = false

    fun onDataChanged(events: DataEventBuffer) {
        events.filter { it.type == DataEvent.TYPE_CHANGED }.forEach { apply(it.dataItem) }
    }

    override suspend fun refresh() {
        if (!isDataListening) {
            isDataListening = ignoringFailures("escutar o estado do celular") {
                dataClient.addListener(dataListener).await()
            }
        }
        if (!isCapabilityListening) {
            isCapabilityListening = ignoringFailures("acompanhar a conexão") {
                capabilityClient
                    .addListener(capabilityListener, WearProtocolConstants.CAPABILITY_MOBILE)
                    .await()
            }
        }
        // Os ouvintes só avisam mudanças: o que já foi publicado precisa ser lido.
        ignoringFailures("ler o estado do celular") {
            val items = dataClient.dataItems.await()
            try {
                items.forEach(::apply)
            } finally {
                items.release()
            }
        }
        mutableConnected.value = phoneNode() != null
    }

    override suspend fun send(command: WearCommand): Boolean {
        val node = phoneNode()
        mutableConnected.value = node != null
        if (node == null) return false
        return ignoringFailures("enviar o comando") {
            messageClient
                .sendMessage(node.id, command.path, WearProtocolSerializer.encode(command))
                .await()
        }
    }

    private suspend fun phoneNode(): Node? {
        var node: Node? = null
        ignoringFailures("procurar o celular") {
            val nodes = capabilityClient
                .getCapability(
                    WearProtocolConstants.CAPABILITY_MOBILE,
                    CapabilityClient.FILTER_REACHABLE,
                )
                .await()
                .nodes
            node = nodes.firstOrNull { it.isNearby } ?: nodes.firstOrNull()
        }
        return node
    }

    private fun CapabilityInfo.hasReachableNode(): Boolean = nodes.isNotEmpty()

    /** Um item mais antigo que o já conhecido é ignorado. */
    private fun apply(item: DataItem) {
        val data = item.data ?: return
        when (item.uri.path) {
            WearProtocolConstants.PATH_ACTIVE_SESSION -> {
                val received = WearProtocolSerializer.decodeSession(data) ?: return
                mutableSession.update { current ->
                    if (current != null && current.updatedAtEpochMs > received.updatedAtEpochMs) {
                        current
                    } else {
                        received
                    }
                }
            }
            WearProtocolConstants.PATH_TIMER_STATE -> {
                val received = WearProtocolSerializer.decodeTimer(data) ?: return
                mutableTimer.update { current ->
                    if (current != null && current.updatedAtEpochMs > received.updatedAtEpochMs) {
                        current
                    } else {
                        received
                    }
                }
            }
        }
    }

    private suspend fun ignoringFailures(action: String, block: suspend () -> Unit): Boolean = try {
        block()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Não foi possível $action", e)
        false
    }

    private companion object {
        const val TAG = "WearDataRepository"
    }
}
