package com.giuliano.treinotracker.mobile.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Progressão e conclusão. */
val Esmeralda = Color(0xFF00E676)

/** Recordes e descanso. */
val Ambar = Color(0xFFFFB300)

private val Superficie = Color(0xFF111318)
private val SuperficieElevada = Color(0xFF1A1D24)

private val Cores = darkColorScheme(
    primary = Esmeralda,
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF00391C),
    onPrimaryContainer = Color(0xFFB9F6CA),
    secondary = Esmeralda,
    onSecondary = Color.Black,
    // Botões tonais precisam se destacar tanto do card pendente quanto do concluído.
    secondaryContainer = Color(0xFF343A46),
    onSecondaryContainer = Color.White,
    tertiary = Ambar,
    onTertiary = Color.Black,
    background = Color.Black,
    onBackground = Color.White,
    surface = Color.Black,
    onSurface = Color.White,
    surfaceVariant = SuperficieElevada,
    onSurfaceVariant = Color(0xFFC3C7CF),
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Superficie,
    surfaceContainer = Superficie,
    surfaceContainerHigh = SuperficieElevada,
    surfaceContainerHighest = SuperficieElevada,
    outline = Color(0xFF8D919A),
)

@Composable
fun TreinoTrackerTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Cores, content = content)
}
