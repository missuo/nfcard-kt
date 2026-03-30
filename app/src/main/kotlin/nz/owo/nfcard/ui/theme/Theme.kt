package nz.owo.nfcard.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Extended colors not covered by Material3 ColorScheme
data class ExtendedColors(
    val balance: Color,
    val label: Color,
    val splitter: Color,
    val action: Color,
)

val LocalExtendedColors = staticCompositionLocalOf {
    ExtendedColors(
        balance = Color(0xFF008080),
        label = Color(0xFF3F3F3F),
        splitter = Color(0xFFC5C5C5),
        action = Color(0xFF888888),
    )
}

// Dark theme: original app style - black background, warm white card
private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF5B9BD5),
    onPrimary = Color.White,
    secondary = Color(0xFF505050),
    background = Color.Black,
    surface = Color(0xFFFFFBF0),
    onSurface = Color(0xFF111111),
    onBackground = Color(0xFFE2E2D0),
    surfaceVariant = Color(0xFFFFFBF0),
    onSurfaceVariant = Color(0xFF505050),
    surfaceContainer = Color(0xFF1C1C1C),
)

private val DarkExtendedColors = ExtendedColors(
    balance = Color(0xFF5B9BD5),
    label = Color(0xFF3F3F3F),
    splitter = Color(0xFFC5C5C5),
    action = Color(0xFFAAAAAA),
)

// Light theme
private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF2B6CB0),
    onPrimary = Color.White,
    secondary = Color(0xFF606060),
    background = Color(0xFFF2F2F2),
    surface = Color.White,
    onSurface = Color(0xFF1A1A1A),
    onBackground = Color(0xFF333333),
    surfaceVariant = Color.White,
    onSurfaceVariant = Color(0xFF555555),
    surfaceContainer = Color(0xFFE6E6E6),
)

private val LightExtendedColors = ExtendedColors(
    balance = Color(0xFF2B6CB0),
    label = Color(0xFF444444),
    splitter = Color(0xFFDDDDDD),
    action = Color(0xFF666666),
)

private val AppTypography = Typography(
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
    ),
)

@Composable
fun NFCardTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    androidx.compose.runtime.CompositionLocalProvider(
        LocalExtendedColors provides extendedColors,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            content = content,
        )
    }
}

// Convenience accessor
object NFCardThemeDefaults {
    val extendedColors: ExtendedColors
        @Composable get() = LocalExtendedColors.current
}
