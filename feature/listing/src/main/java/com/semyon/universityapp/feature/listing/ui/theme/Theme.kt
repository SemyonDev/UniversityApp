package com.semyon.universityapp.feature.listing.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val LightColors = lightColorScheme(
    primary = Blue40,
    onPrimary = Neutral99,
    primaryContainer = BlueContainer40,
    onPrimaryContainer = Neutral10,
    background = Neutral99,
    surface = Neutral99,
    onBackground = Neutral10,
    onSurface = Neutral10,
    surfaceVariant = NeutralVariant90,
    onSurfaceVariant = NeutralVariant30,
    outline = NeutralVariant30,
)

private val DarkColors = darkColorScheme(
    primary = Blue80,
    // Dark tone on the light primary - must contrast with primary, not match the container.
    onPrimary = Blue20,
    primaryContainer = BlueContainer80,
    onPrimaryContainer = BlueContainer40,
    background = Neutral10,
    surface = Neutral10,
    onBackground = Neutral90,
    onSurface = Neutral90,
    surfaceVariant = NeutralVariant30,
    onSurfaceVariant = NeutralVariant80,
    outline = NeutralVariant80,
)

@Composable
fun UniversityAppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
