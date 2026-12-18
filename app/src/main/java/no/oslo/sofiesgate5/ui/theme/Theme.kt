package no.oslo.sofiesgate5.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val NoirDarkScheme = darkColorScheme(
    primary = NoirAmber,
    onPrimary = NoirGraphite,
    secondary = NoirSteel,
    onSecondary = NoirTextPrimary,
    tertiary = NoirSage,
    background = NoirGraphite,
    onBackground = NoirTextPrimary,
    surface = NoirSlate,
    onSurface = NoirTextPrimary,
    surfaceVariant = NoirCard,
    onSurfaceVariant = NoirTextSecondary,
    inverseSurface = NoirCard,
    inverseOnSurface = NoirTextPrimary,
    inversePrimary = NoirAmber,
    error = NoirCrimson,
    onError = NoirTextPrimary,
    outline = NoirBorder
)

@Composable
fun SofiesGateTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NoirDarkScheme,
        typography = NoirTypography,
        content = content
    )
}
