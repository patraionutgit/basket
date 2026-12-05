package app.basket.shopping.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.basket.shopping.R

val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
    Font(R.font.inter_extrabold, FontWeight.ExtraBold),
)

private val Light = lightColorScheme(
    primary = Color(0xFF1E9E5A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD5F3E1),
    onPrimaryContainer = Color(0xFF0B3D22),
    secondaryContainer = Color(0xFFFFF0D6),
    onSecondaryContainer = Color(0xFF5A3B00),
    background = Color(0xFFF6F8F5),
    onBackground = Color(0xFF141815),
    surface = Color(0xFFF6F8F5),
    onSurface = Color(0xFF141815),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFECF0EC),
    surfaceContainerHigh = Color(0xFFE5EAE5),
    surfaceContainerHighest = Color(0xFFDEE4DE),
    surfaceVariant = Color(0xFFE3E8E3),
    onSurfaceVariant = Color(0xFF5E6960),
    outline = Color(0xFFC5CEC6),
    outlineVariant = Color(0xFFDDE3DD),
    error = Color(0xFFD93A3A),
    inverseSurface = Color(0xFF2A302B),
    inverseOnSurface = Color(0xFFEFF3EF),
    inversePrimary = Color(0xFF5FD893),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF5FD893),
    onPrimary = Color(0xFF00391C),
    primaryContainer = Color(0xFF145C36),
    onPrimaryContainer = Color(0xFFD5F3E1),
    secondaryContainer = Color(0xFF4A3510),
    onSecondaryContainer = Color(0xFFFFE2B0),
    background = Color(0xFF0F1210),
    onBackground = Color(0xFFE9EEE9),
    surface = Color(0xFF0F1210),
    onSurface = Color(0xFFE9EEE9),
    surfaceContainerLowest = Color(0xFF0A0C0B),
    surfaceContainerLow = Color(0xFF181C19),
    surfaceContainer = Color(0xFF1D221E),
    surfaceContainerHigh = Color(0xFF272D28),
    surfaceContainerHighest = Color(0xFF323933),
    surfaceVariant = Color(0xFF272D28),
    onSurfaceVariant = Color(0xFFA3AEA5),
    outline = Color(0xFF465048),
    outlineVariant = Color(0xFF2C332D),
    error = Color(0xFFFF8A80),
    inverseSurface = Color(0xFFE2E8E2),
    inverseOnSurface = Color(0xFF1D221E),
    inversePrimary = Color(0xFF1E9E5A),
)

private val base = Typography()
private fun TextStyle.inter() = copy(fontFamily = Inter)

private val BasketTypography = Typography(
    displaySmall = base.displaySmall.inter().copy(fontWeight = FontWeight.ExtraBold, fontSize = 32.sp),
    headlineMedium = base.headlineMedium.inter().copy(fontWeight = FontWeight.Bold),
    headlineSmall = base.headlineSmall.inter().copy(fontWeight = FontWeight.Bold),
    titleLarge = base.titleLarge.inter().copy(fontWeight = FontWeight.Bold),
    titleMedium = base.titleMedium.inter().copy(fontWeight = FontWeight.SemiBold),
    titleSmall = base.titleSmall.inter().copy(fontWeight = FontWeight.SemiBold),
    bodyLarge = base.bodyLarge.inter(),
    bodyMedium = base.bodyMedium.inter(),
    bodySmall = base.bodySmall.inter(),
    labelLarge = base.labelLarge.inter().copy(fontWeight = FontWeight.SemiBold),
    labelMedium = base.labelMedium.inter().copy(fontWeight = FontWeight.Medium),
    labelSmall = base.labelSmall.inter().copy(fontWeight = FontWeight.Medium),
)

@Composable
fun BasketTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        typography = BasketTypography,
        content = content,
    )
}
