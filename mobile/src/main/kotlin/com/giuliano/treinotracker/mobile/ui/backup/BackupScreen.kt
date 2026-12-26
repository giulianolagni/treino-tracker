package com.giuliano.treinotracker.mobile.ui.backup

import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.giuliano.treinotracker.mobile.R
import com.giuliano.treinotracker.mobile.ui.Formatters

// Muitos provedores não marcam o arquivo como JSON.
private val IMPORT_TYPES = arrayOf("application/json", "text/*", "application/octet-stream")

@Composable
fun BackupScreen(viewModel: BackupViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // O texto digitado fica na própria tela, para o cursor não depender do fluxo de estado.
    var url by rememberSaveable { mutableStateOf(viewModel.uiState.value.endpointUrl) }
    var token by rememberSaveable { mutableStateOf(viewModel.uiState.value.token) }
    val exporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> uri?.let(viewModel::export) }
    val importer = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let(viewModel::requestImport) }
    val buttonModifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        // Fora da rolagem, o retorno da operação fica visível de qualquer ponto da tela.
        if (state.isBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
        state.message?.let { message ->
            Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(
                    if (message == BackupMessage.HTTP_ERROR) {
                        stringResource(message.text(), state.httpCode ?: 0)
                    } else {
                        stringResource(message.text())
                    },
                    color = if (message.isError) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(R.string.backup_local_title),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                stringResource(R.string.backup_local_description),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = { exporter.launch(viewModel.suggestedFileName()) },
                enabled = !state.isBusy,
                modifier = buttonModifier,
            ) {
                Text(stringResource(R.string.backup_export))
            }
            OutlinedButton(
                onClick = { importer.launch(IMPORT_TYPES) },
                enabled = !state.isBusy,
                modifier = buttonModifier,
            ) {
                Text(stringResource(R.string.backup_import))
            }

            Text(
                stringResource(R.string.backup_remote_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 16.dp),
            )
            Text(
                stringResource(R.string.backup_remote_description),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = url,
                onValueChange = {
                    url = it
                    viewModel.updateEndpointUrl(it)
                },
                label = { Text(stringResource(R.string.backup_url)) },
                placeholder = { Text(stringResource(R.string.backup_url_example)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = token,
                onValueChange = {
                    token = it
                    viewModel.updateToken(it)
                },
                label = { Text(stringResource(R.string.backup_token)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedButton(
                onClick = viewModel::testConnection,
                enabled = !state.isBusy,
                modifier = buttonModifier,
            ) {
                Text(stringResource(R.string.backup_test))
            }
            Button(
                onClick = viewModel::sendNow,
                enabled = !state.isBusy,
                modifier = buttonModifier,
            ) {
                Text(stringResource(R.string.backup_send))
            }
            Text(
                state.lastSuccessEpochMs?.let {
                    stringResource(R.string.backup_last_success, Formatters.dateTime(it))
                } ?: stringResource(R.string.backup_never_sent),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SupportLink(Modifier.align(Alignment.CenterHorizontally).padding(top = 16.dp))
        }
    }

    if (state.pendingImport != null) {
        AlertDialog(
            onDismissRequest = viewModel::cancelImport,
            title = { Text(stringResource(R.string.backup_import_title)) },
            text = { Text(stringResource(R.string.backup_import_warning)) },
            confirmButton = {
                TextButton(onClick = viewModel::confirmImport) {
                    Text(stringResource(R.string.backup_import_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::cancelImport) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

/** Link discreto de apoio ao projeto, aberto no navegador do aparelho. */
@Composable
private fun SupportLink(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val url = stringResource(R.string.support_url)
    val noBrowser = stringResource(R.string.support_no_browser)
    TextButton(
        onClick = {
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(context, noBrowser, Toast.LENGTH_LONG).show()
            }
        },
        modifier = modifier,
    ) {
        Text(stringResource(R.string.support_kofi))
    }
}

@StringRes
private fun BackupMessage.text(): Int = when (this) {
    BackupMessage.EXPORTED -> R.string.backup_exported
    BackupMessage.EXPORT_FAILED -> R.string.backup_export_failed
    BackupMessage.IMPORTED -> R.string.backup_imported
    BackupMessage.IMPORT_INVALID -> R.string.backup_import_invalid
    BackupMessage.IMPORT_UNREADABLE -> R.string.backup_import_unreadable
    BackupMessage.IMPORT_INCONSISTENT -> R.string.backup_import_inconsistent
    BackupMessage.INVALID_URL -> R.string.backup_invalid_url
    BackupMessage.CONNECTION_OK -> R.string.backup_connection_ok
    BackupMessage.SENT -> R.string.backup_sent
    BackupMessage.UNAUTHORIZED -> R.string.backup_unauthorized
    BackupMessage.HTTP_ERROR -> R.string.backup_http_error
    BackupMessage.NETWORK_ERROR -> R.string.backup_network_error
}
