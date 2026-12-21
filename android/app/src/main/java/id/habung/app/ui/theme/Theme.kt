package id.habung.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val LightColors = lightColorScheme(
    primary = HabungGreen,
    secondary = HabungAmber,
    background = HabungSurfaceLight,
    surface = HabungSurfaceLight,
)

private val DarkColors = darkColorScheme(
    primary = HabungGreenDark,
    secondary = HabungAmber,
    background = HabungSurfaceDark,
    surface = HabungSurfaceDark,
)

@Composable
fun HabungTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = HabungTypography,
        content = content,
    )
}
