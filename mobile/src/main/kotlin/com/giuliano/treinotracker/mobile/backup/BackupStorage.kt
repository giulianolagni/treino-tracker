package com.giuliano.treinotracker.mobile.backup

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Configuração do envio por HTTP. */
interface BackupSettings {
    var endpointUrl: String
    var token: String
    var lastSuccessEpochMs: Long?
}

class PreferencesBackupSettings(context: Context) : BackupSettings {
    private val preferences = context.getSharedPreferences("backup", Context.MODE_PRIVATE)

    override var endpointUrl: String
        get() = preferences.getString(URL_KEY, null).orEmpty()
        set(value) = preferences.edit { putString(URL_KEY, value) }

    override var token: String
        get() = preferences.getString(TOKEN_KEY, null).orEmpty()
        set(value) = preferences.edit { putString(TOKEN_KEY, value) }

    override var lastSuccessEpochMs: Long?
        get() = preferences.getLong(LAST_SUCCESS_KEY, 0).takeIf { it > 0 }
        set(value) = preferences.edit {
            if (value == null) remove(LAST_SUCCESS_KEY) else putLong(LAST_SUCCESS_KEY, value)
        }

    private companion object {
        const val URL_KEY = "url"
        const val TOKEN_KEY = "token"
        const val LAST_SUCCESS_KEY = "ultimo_envio"
    }
}

/** Arquivos escolhidos pelo usuário no seletor do sistema. Falhas viram exceções. */
interface BackupDocuments {
    suspend fun read(uri: Uri): String

    suspend fun write(uri: Uri, content: String)
}

class ContentResolverBackupDocuments(private val resolver: ContentResolver) : BackupDocuments {

    override suspend fun read(uri: Uri): String = withContext(Dispatchers.IO) {
        val stream = resolver.openInputStream(uri) ?: throw IOException("Arquivo indisponível")
        stream.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                // Evita esgotar a memória se um arquivo qualquer for escolhido por engano.
                if (output.size() + count > MAX_BYTES) throw IOException("Arquivo grande demais")
                output.write(buffer, 0, count)
            }
            output.toString(Charsets.UTF_8.name())
        }
    }

    override suspend fun write(uri: Uri, content: String): Unit = withContext(Dispatchers.IO) {
        // "wt" trunca: sem isso, sobrariam bytes de um arquivo anterior maior.
        val stream = resolver.openOutputStream(uri, "wt")
            ?: throw IOException("Arquivo indisponível")
        stream.use { it.write(content.toByteArray(Charsets.UTF_8)) }
    }

    private companion object {
        const val MAX_BYTES = 32 * 1024 * 1024
    }
}
