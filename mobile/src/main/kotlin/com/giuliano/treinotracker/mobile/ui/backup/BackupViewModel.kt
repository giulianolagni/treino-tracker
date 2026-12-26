package com.giuliano.treinotracker.mobile.ui.backup

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giuliano.treinotracker.mobile.backup.BackupDocuments
import com.giuliano.treinotracker.mobile.backup.BackupHttpClient
import com.giuliano.treinotracker.mobile.backup.BackupSettings
import com.giuliano.treinotracker.mobile.backup.HttpResult
import com.giuliano.treinotracker.mobile.backup.isValidEndpoint
import com.giuliano.treinotracker.mobile.data.WorkoutRepository
import com.giuliano.treinotracker.mobile.timer.RestTimer
import com.giuliano.treinotracker.shared.InvalidBackupException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class BackupMessage(val isError: Boolean) {
    EXPORTED(false),
    EXPORT_FAILED(true),
    IMPORTED(false),
    IMPORT_INVALID(true),
    IMPORT_UNREADABLE(true),
    IMPORT_INCONSISTENT(true),
    INVALID_URL(true),
    CONNECTION_OK(false),
    SENT(false),
    UNAUTHORIZED(true),
    HTTP_ERROR(true),
    NETWORK_ERROR(true),
}

data class BackupUiState(
    val endpointUrl: String = "",
    val token: String = "",
    val lastSuccessEpochMs: Long? = null,
    val isBusy: Boolean = false,
    /** Arquivo escolhido que aguarda a confirmação para substituir os dados. */
    val pendingImport: Uri? = null,
    val message: BackupMessage? = null,
    /** Código devolvido pelo servidor, para [BackupMessage.HTTP_ERROR]. */
    val httpCode: Int? = null,
)

class BackupViewModel(
    private val repository: WorkoutRepository,
    private val settings: BackupSettings,
    private val documents: BackupDocuments,
    private val http: BackupHttpClient,
    private val timer: RestTimer,
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val mutableState = MutableStateFlow(
        BackupUiState(
            endpointUrl = settings.endpointUrl,
            token = settings.token,
            lastSuccessEpochMs = settings.lastSuccessEpochMs,
        ),
    )
    val uiState: StateFlow<BackupUiState> = mutableState.asStateFlow()

    fun suggestedFileName(zone: ZoneId = ZoneId.systemDefault()): String {
        val date = DateTimeFormatter.ofPattern("yyyyMMdd")
            .format(Instant.ofEpochMilli(clock()).atZone(zone))
        return "treino-tracker-backup-$date.json"
    }

    fun updateEndpointUrl(url: String) {
        settings.endpointUrl = url
        mutableState.update { it.copy(endpointUrl = url, message = null) }
    }

    fun updateToken(token: String) {
        settings.token = token
        mutableState.update { it.copy(token = token, message = null) }
    }

    fun export(uri: Uri) = operation {
        try {
            documents.write(uri, repository.exportBackup())
            show(BackupMessage.EXPORTED)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Provedores de documentos podem falhar com vários tipos de exceção.
            show(BackupMessage.EXPORT_FAILED)
        }
    }

    fun requestImport(uri: Uri) {
        mutableState.update { it.copy(pendingImport = uri, message = null) }
    }

    fun cancelImport() {
        mutableState.update { it.copy(pendingImport = null) }
    }

    fun confirmImport() {
        val uri = mutableState.value.pendingImport ?: return
        mutableState.update { it.copy(pendingImport = null) }
        operation {
            val json = try {
                documents.read(uri)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                show(BackupMessage.IMPORT_UNREADABLE)
                return@operation
            }
            repository.importBackup(json).fold(
                onSuccess = {
                    // O descanso em andamento pertencia aos dados substituídos.
                    timer.skip()
                    show(BackupMessage.IMPORTED)
                },
                onFailure = {
                    show(
                        if (it is InvalidBackupException) {
                            BackupMessage.IMPORT_INVALID
                        } else {
                            BackupMessage.IMPORT_INCONSISTENT
                        },
                    )
                },
            )
        }
    }

    fun testConnection() = remoteOperation { url, token ->
        report(http.testConnection(url, token), BackupMessage.CONNECTION_OK)
    }

    fun sendNow() = remoteOperation { url, token ->
        val result = http.send(url, token, repository.exportBackup())
        if (result == HttpResult.Success) {
            val now = clock()
            settings.lastSuccessEpochMs = now
            mutableState.update { it.copy(lastSuccessEpochMs = now) }
        }
        report(result, BackupMessage.SENT)
    }

    private fun remoteOperation(block: suspend (url: String, token: String) -> Unit) {
        val url = mutableState.value.endpointUrl.trim()
        if (!isValidEndpoint(url)) {
            show(BackupMessage.INVALID_URL)
            return
        }
        val token = mutableState.value.token.trim()
        operation { block(url, token) }
    }

    /** Executa uma operação por vez; toques durante uma em andamento são ignorados. */
    private fun operation(block: suspend () -> Unit) {
        if (mutableState.value.isBusy) return
        mutableState.update { it.copy(isBusy = true, message = null) }
        viewModelScope.launch {
            try {
                block()
            } finally {
                mutableState.update { it.copy(isBusy = false) }
            }
        }
    }

    private fun report(result: HttpResult, success: BackupMessage) {
        when (result) {
            HttpResult.Success -> show(success)
            HttpResult.Unauthorized -> show(BackupMessage.UNAUTHORIZED)
            is HttpResult.HttpError -> show(BackupMessage.HTTP_ERROR, result.code)
            HttpResult.NetworkError -> show(BackupMessage.NETWORK_ERROR)
        }
    }

    private fun show(message: BackupMessage, httpCode: Int? = null) {
        mutableState.update { it.copy(message = message, httpCode = httpCode) }
    }
}
