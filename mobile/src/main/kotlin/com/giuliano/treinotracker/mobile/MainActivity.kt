package com.giuliano.treinotracker.mobile

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.giuliano.treinotracker.mobile.ui.navigation.TreinoNavHost
import com.giuliano.treinotracker.mobile.ui.theme.TreinoTrackerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // O app é sempre escuro: força ícones claros nas barras do sistema.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        val app = application as TreinoApplication
        setContent {
            TreinoTrackerTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    TreinoNavHost(
                        repository = app.repository,
                        restTimer = app.restTimer,
                        createBackupViewModel = app::createBackupViewModel,
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        NotificationPermissionPrompt()
                    }
                }
            }
        }
    }
}

private const val PREFS = "preferencias"
private const val ASKED_NOTIFICATIONS = "perguntou_notificacoes"

/** Explica o motivo antes do pedido do sistema e pergunta uma única vez. */
@androidx.annotation.RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun NotificationPermissionPrompt() {
    val context = LocalContext.current
    val preferences = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    var visible by remember {
        mutableStateOf(
            !preferences.getBoolean(ASKED_NOTIFICATIONS, false) &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED,
        )
    }
    // Recusar não bloqueia nada: o cronômetro e a vibração continuam funcionando.
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    if (!visible) return

    fun close() {
        preferences.edit { putBoolean(ASKED_NOTIFICATIONS, true) }
        visible = false
    }
    AlertDialog(
        onDismissRequest = ::close,
        title = { Text(stringResource(R.string.notifications_title)) },
        text = { Text(stringResource(R.string.notifications_message)) },
        confirmButton = {
            TextButton(
                onClick = {
                    close()
                    launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                },
            ) {
                Text(stringResource(R.string.notifications_allow))
            }
        },
        dismissButton = {
            TextButton(onClick = ::close) { Text(stringResource(R.string.notifications_later)) }
        },
    )
}
