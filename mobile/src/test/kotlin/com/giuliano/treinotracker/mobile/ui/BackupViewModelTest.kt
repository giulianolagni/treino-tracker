package com.giuliano.treinotracker.mobile.ui

import android.net.Uri
import com.giuliano.treinotracker.mobile.backup.BackupDocuments
import com.giuliano.treinotracker.mobile.backup.BackupHttpClient
import com.giuliano.treinotracker.mobile.backup.BackupSettings
import com.giuliano.treinotracker.mobile.backup.HttpResult
import com.giuliano.treinotracker.mobile.backup.UrlConnectionBackupClient
import com.giuliano.treinotracker.mobile.backup.isValidEndpoint
import com.giuliano.treinotracker.mobile.timer.RestTimerController
import com.giuliano.treinotracker.mobile.ui.backup.BackupMessage
import com.giuliano.treinotracker.mobile.ui.backup.BackupViewModel
import com.giuliano.treinotracker.shared.BackupSerializer
import java.io.IOException
import java.net.ServerSocket
import java.time.ZoneId
import kotlin.concurrent.thread
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupViewModelTest : ViewModelTestBase() {

    private class FakeSettings : BackupSettings {
        override var endpointUrl = ""
        override var token = ""
        override var lastSuccessEpochMs: Long? = null
    }

    private class FakeDocuments : BackupDocuments {
        val files = mutableMapOf<Uri, String>()

        override suspend fun read(uri: Uri) = files[uri] ?: throw IOException("inexistente")

        override suspend fun write(uri: Uri, content: String) {
            files[uri] = content
        }
    }

    private class FakeHttp : BackupHttpClient {
        var result: HttpResult = HttpResult.Success
        var sent: Pair<String, String>? = null

        override suspend fun testConnection(url: String, token: String) = result

        override suspend fun send(url: String, token: String, json: String): HttpResult {
            sent = token to json
            return result
        }
    }

    private val settings = FakeSettings()
    private val documents = FakeDocuments()
    private val http = FakeHttp()
    private val uri = Uri.parse("content://backup/arquivo.json")

    private suspend fun viewModel(): BackupViewModel {
        repository.seedIfEmpty()
        val timer = RestTimerController()
        return tracked {
            BackupViewModel(repository, settings, documents, http, timer, clock = { now })
        }
    }

    private suspend fun BackupViewModel.awaitMessage() =
        uiState.first { !it.isBusy && it.message != null }.message

    private suspend fun dayNames() = repository.observeWorkoutDays().first().map { it.name }

    @Test
    fun `exporta todos os dados em JSON`() = runTest {
        val viewModel = viewModel()

        viewModel.export(uri)

        assertEquals(BackupMessage.EXPORTED, viewModel.awaitMessage())
        val payload = BackupSerializer.decode(documents.files.getValue(uri)).getOrThrow()
        assertEquals(5, payload.workoutDays.size)
        assertEquals(25, payload.exercises.size)
    }

    @Test
    fun `importa um backup valido somente apos a confirmacao`() = runTest {
        val viewModel = viewModel()
        documents.files[uri] = repository.exportBackup()
        val day = repository.observeWorkoutDays().first().first()
        repository.setDayActive(day.id, false)

        viewModel.requestImport(uri)
        assertEquals(uri, viewModel.uiState.value.pendingImport)
        assertFalse(repository.observeWorkoutDays().first().first().isActive)

        viewModel.confirmImport()

        assertEquals(BackupMessage.IMPORTED, viewModel.awaitMessage())
        assertTrue(repository.observeWorkoutDays().first().first().isActive)
        assertNull(viewModel.uiState.value.pendingImport)
    }

    @Test
    fun `JSON corrompido nao altera os dados`() = runTest {
        val viewModel = viewModel()
        val before = dayNames()
        documents.files[uri] = "{\"schemaVersion\": 1, \"workoutDays\": ["

        viewModel.requestImport(uri)
        viewModel.confirmImport()

        assertEquals(BackupMessage.IMPORT_INVALID, viewModel.awaitMessage())
        assertEquals(before, dayNames())
    }

    @Test
    fun `backup com referencia quebrada nao altera os dados`() = runTest {
        val viewModel = viewModel()
        val before = dayNames()
        val payload = BackupSerializer.decode(repository.exportBackup()).getOrThrow()
        documents.files[uri] =
            BackupSerializer.encode(payload.copy(workoutDays = payload.workoutDays.drop(1)))

        viewModel.requestImport(uri)
        viewModel.confirmImport()

        assertEquals(BackupMessage.IMPORT_INCONSISTENT, viewModel.awaitMessage())
        assertEquals(before, dayNames())
    }

    @Test
    fun `arquivo ilegivel e informado`() = runTest {
        val viewModel = viewModel()

        viewModel.requestImport(uri)
        viewModel.confirmImport()

        assertEquals(BackupMessage.IMPORT_UNREADABLE, viewModel.awaitMessage())
    }

    @Test
    fun `sugere o nome do arquivo com a data`() = runTest {
        // 31/12/2026, último dia do ano: o ano não pode ser o da semana.
        now = 1_798_718_400_000L

        assertEquals(
            "treino-tracker-backup-20261231.json",
            viewModel().suggestedFileName(ZoneId.of("UTC")),
        )
    }

    @Test
    fun `valida a URL do endpoint`() = runTest {
        assertTrue(isValidEndpoint("http://100.64.0.1:8080/backup"))
        assertTrue(isValidEndpoint("https://exemplo.com.br"))
        listOf("", "100.64.0.1:8080", "ftp://servidor/x", "http://", "http://com espaco", "http://h:99999")
            .forEach { assertFalse(it, isValidEndpoint(it)) }

        val viewModel = viewModel()
        viewModel.updateEndpointUrl("servidor")
        viewModel.sendNow()

        assertEquals(BackupMessage.INVALID_URL, viewModel.uiState.value.message)
        assertNull(http.sent)
    }

    @Test
    fun `envio bem-sucedido registra a data e persiste a configuracao`() = runTest {
        val viewModel = viewModel()
        viewModel.updateEndpointUrl("http://100.64.0.1:8080/backup")
        viewModel.updateToken(" segredo ")
        now = 5_000L

        viewModel.sendNow()

        assertEquals(BackupMessage.SENT, viewModel.awaitMessage())
        assertEquals("segredo", http.sent?.first)
        assertNotNull(BackupSerializer.decode(http.sent!!.second).getOrNull())
        assertEquals(5_000L, settings.lastSuccessEpochMs)
        assertEquals("http://100.64.0.1:8080/backup", settings.endpointUrl)
    }

    @Test
    fun `editar a URL mantem a data do ultimo envio`() = runTest {
        settings.lastSuccessEpochMs = 42L
        val viewModel = viewModel()

        viewModel.updateEndpointUrl("http://outro.servidor/backup")

        assertEquals(42L, settings.lastSuccessEpochMs)
        assertEquals(42L, viewModel.uiState.value.lastSuccessEpochMs)
    }

    @Test
    fun `falhas de rede e do servidor preservam o ultimo sucesso`() = runTest {
        settings.endpointUrl = "http://100.64.0.1/backup"
        settings.lastSuccessEpochMs = 42L
        val viewModel = viewModel()

        http.result = HttpResult.NetworkError
        viewModel.sendNow()
        assertEquals(BackupMessage.NETWORK_ERROR, viewModel.awaitMessage())
        viewModel.testConnection()
        assertEquals(BackupMessage.NETWORK_ERROR, viewModel.awaitMessage())

        http.result = HttpResult.HttpError(500)
        viewModel.sendNow()
        assertEquals(BackupMessage.HTTP_ERROR, viewModel.awaitMessage())
        assertEquals(500, viewModel.uiState.value.httpCode)
        assertEquals(42L, viewModel.uiState.value.lastSuccessEpochMs)
    }

    @Test
    fun `cliente HTTP envia o POST com token e nao segue redirecionamento`() = runTest {
        ServerSocket(0).use { server ->
            var request = ""
            val worker = thread {
                server.accept().use { socket ->
                    val input = socket.getInputStream()
                    val head = StringBuilder()
                    while (!head.endsWith("\r\n\r\n")) head.append(input.read().toChar())
                    val body = ByteArray(2).also { input.read(it) }
                    request = head.toString() + body.toString(Charsets.UTF_8)
                    socket.getOutputStream().write(
                        "HTTP/1.1 302 Found\r\nLocation: /x\r\nContent-Length: 0\r\n\r\n"
                            .toByteArray(),
                    )
                }
            }

            val result = UrlConnectionBackupClient()
                .send("http://127.0.0.1:${server.localPort}/backup", "abc", "{}")
            worker.join()

            assertEquals(HttpResult.HttpError(302), result)
            assertTrue(request.startsWith("POST /backup "))
            assertTrue(request.contains("Authorization: Bearer abc"))
            assertTrue(request.contains("Content-Type: application/json"))
            assertTrue(request.endsWith("{}"))
        }
    }

    @Test
    fun `cliente HTTP informa servidor inacessivel`() = runTest {
        val port = ServerSocket(0).use { it.localPort }

        val result = UrlConnectionBackupClient().testConnection("http://127.0.0.1:$port", "")

        assertEquals(HttpResult.NetworkError, result)
    }
}
