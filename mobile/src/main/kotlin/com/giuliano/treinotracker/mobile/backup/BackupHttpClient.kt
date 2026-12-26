package com.giuliano.treinotracker.mobile.backup

import java.io.IOException
import java.net.HttpURLConnection
import java.net.MalformedURLException
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Resultado de uma chamada ao endpoint de backup. */
sealed interface HttpResult {
    data object Success : HttpResult
    data object Unauthorized : HttpResult
    data class HttpError(val code: Int) : HttpResult
    data object NetworkError : HttpResult
}

interface BackupHttpClient {
    /** Confere se o servidor responde e aceita o token. */
    suspend fun testConnection(url: String, token: String): HttpResult

    suspend fun send(url: String, token: String, json: String): HttpResult
}

/** Endereço http(s) com servidor informado, sem espaços. */
fun isValidEndpoint(url: String): Boolean = try {
    val parsed = URL(url)
    url.none(Char::isWhitespace) &&
        parsed.protocol in setOf("http", "https") &&
        parsed.host.isNotEmpty() &&
        parsed.port <= 65_535
} catch (e: MalformedURLException) {
    false
}

/** Cliente com o `HttpURLConnection` da própria plataforma. */
class UrlConnectionBackupClient(
    private val timeoutMs: Int = 5_000,
    private val uploadTimeoutMs: Int = 30_000,
) : BackupHttpClient {

    override suspend fun testConnection(url: String, token: String): HttpResult = call {
        var code = request(url, token, "HEAD")
        if (code in UNSUPPORTED_METHOD) code = request(url, token, "GET")
        // Um endpoint que só aceita POST recusa o método, mas está acessível.
        if (code in UNSUPPORTED_METHOD) HttpResult.Success else toResult(code)
    }

    override suspend fun send(url: String, token: String, json: String): HttpResult = call {
        toResult(request(url, token, "POST", json.toByteArray(Charsets.UTF_8)))
    }

    private suspend fun call(block: () -> HttpResult): HttpResult = withContext(Dispatchers.IO) {
        try {
            block()
        } catch (e: IOException) {
            HttpResult.NetworkError
        } catch (e: IllegalArgumentException) {
            // Token com caracteres que não podem ir em um cabeçalho.
            HttpResult.NetworkError
        } catch (e: SecurityException) {
            HttpResult.NetworkError
        }
    }

    private fun request(url: String, token: String, method: String, body: ByteArray? = null): Int {
        val connection = URL(url).openConnection() as HttpURLConnection
        return try {
            connection.requestMethod = method
            connection.connectTimeout = timeoutMs
            connection.readTimeout = if (body == null) timeoutMs else uploadTimeoutMs
            // Um redirecionamento transformaria o POST em GET e pareceria um envio bem-sucedido.
            connection.instanceFollowRedirects = false
            if (token.isNotEmpty()) {
                connection.setRequestProperty("Authorization", "Bearer $token")
            }
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setFixedLengthStreamingMode(body.size)
                connection.outputStream.use { it.write(body) }
            }
            connection.responseCode
        } finally {
            connection.disconnect()
        }
    }

    private fun toResult(code: Int): HttpResult = when (code) {
        in 200..299 -> HttpResult.Success
        HttpURLConnection.HTTP_UNAUTHORIZED, HttpURLConnection.HTTP_FORBIDDEN ->
            HttpResult.Unauthorized
        -1 -> HttpResult.NetworkError
        else -> HttpResult.HttpError(code)
    }

    private companion object {
        val UNSUPPORTED_METHOD = setOf(
            HttpURLConnection.HTTP_BAD_METHOD,
            HttpURLConnection.HTTP_NOT_IMPLEMENTED,
        )
    }
}
