package com.ra.petik.core.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ra.petik.core.datastore.PetikSettings

object Space {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val edge = 16.dp
    val section = 24.dp
    val touch = 48.dp
}

private val type = Typography(
    displayLarge = TextStyle(fontSize = 64.sp, lineHeight = 68.sp, fontWeight = FontWeight.Bold),
    displayMedium = TextStyle(fontSize = 48.sp, lineHeight = 52.sp, fontWeight = FontWeight.Bold),
    headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Medium),
    titleMedium = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
    labelLarge = TextStyle(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
)

val LocalSettings = staticCompositionLocalOf { PetikSettings() }

private fun palette(
    background: Long, surface: Long, raised: Long, text: Long, secondary: Long, outline: Long,
    accent: Long, onAccent: Long, inTune: Long, caution: Long, error: Long, light: Boolean = false,
) = (if (light) lightColorScheme() else darkColorScheme()).copy(
    background = Color(background), onBackground = Color(text),
    surface = Color(surface), onSurface = Color(text), onSurfaceVariant = Color(secondary),
    surfaceContainer = Color(raised), surfaceContainerLow = Color(surface), surfaceContainerHigh = Color(raised),
    surfaceContainerHighest = Color(raised), surfaceVariant = Color(raised), outline = Color(outline),
    outlineVariant = Color(outline).copy(alpha = 0.4f),
    primary = Color(accent), onPrimary = Color(onAccent), surfaceTint = Color(accent),
    primaryContainer = Color(raised), onPrimaryContainer = Color(accent),
    secondaryContainer = Color(accent), onSecondaryContainer = Color(onAccent),
    secondary = Color(inTune), tertiary = Color(caution), error = Color(error),
)

private val palettes = mapOf(
    "professional-audio" to palette(
        0xFF121416, 0xFF1D2125, 0xFF282E34, 0xFFF5F7FA, 0xFFB3BDC9, 0xFF82909E,
        0xFFFF974F, 0xFF201004, 0xFF55DCA1, 0xFFFFD071, 0xFFFF847F,
    ),
    "nebula" to palette(
        0xFF08111F, 0xFF111E33, 0xFF1B2A43, 0xFFF3F8FF, 0xFFAFC4DF, 0xFF8197B5,
        0xFF54DBFF, 0xFF041B26, 0xFF62E6BE, 0xFFFFD578, 0xFFFF92AD,
    ),
    "midnight" to palette(
        0xFF000000, 0xFF101414, 0xFF19211F, 0xFFF7FFFB, 0xFFAFC4BB, 0xFF82998D,
        0xFF42E1AF, 0xFF03271D, 0xFFA9F27F, 0xFFF6CD71, 0xFFFF888B,
    ),
    "vintage" to palette(
        0xFF201813, 0xFF2C221B, 0xFF3B2C20, 0xFFFFF3DC, 0xFFD5BFA4, 0xFFAA9178,
        0xFFF4C275, 0xFF261A08, 0xFFB4DC8D, 0xFFFDEA91, 0xFFFFA594,
    ),
    "paper" to palette(
        0xFFF4F5F8, 0xFFFFFFFF, 0xFFE6ECF1, 0xFF18232F, 0xFF44566A, 0xFF617185,
        0xFF214EAE, 0xFFFFFFFF, 0xFF09653D, 0xFF825000, 0xFFB02232, light = true,
    ),
)

@Composable
fun PetikTheme(settings: PetikSettings = PetikSettings(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalSettings provides settings) {
        MaterialTheme(colorScheme = palettes.getValue(settings.theme), typography = type, content = content)
    }
}
