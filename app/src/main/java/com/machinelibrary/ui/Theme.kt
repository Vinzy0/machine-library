package com.machinelibrary.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.machinelibrary.R

// Cool steel, warm brass, dark lettering. See DESIGN.md.
val Brass = Color(0xFFD2A03A)
val Ink = Color(0xFF1C252B)
private val Steel = Color(0xFFE3E8EB)
private val Plate = Color(0xFFF7F9FA)
private val Gunmetal = Color(0xFF2F3E48)

/** Machine-paint colors for folders, keyed by the stored name. The label is what the picker shows. */
val folderPaint = mapOf(
    "brass" to ("Brass" to Color(0xFFC9982F)),
    "blue" to ("Blue" to Color(0xFF3F7CAC)),
    "green" to ("Green" to Color(0xFF4C8B5D)),
    "orange" to ("Orange" to Color(0xFFD8732B)),
    "steel" to ("Steel" to Color(0xFF8A99A4)),
    "teal" to ("Teal" to Color(0xFF2E8B8B)),
    "red" to ("Red" to Color(0xFFB8443A)),
    "graphite" to ("Graphite" to Color(0xFF4A5862)),
)

private val light = lightColorScheme(
    primary = Gunmetal, onPrimary = Plate,
    primaryContainer = Brass, onPrimaryContainer = Ink,
    secondary = Gunmetal, onSecondary = Plate,
    secondaryContainer = Color(0xFFCFD8DD), onSecondaryContainer = Ink,
    tertiary = Color(0xFF7A5410), onTertiary = Plate,
    background = Steel, onBackground = Ink,
    surface = Plate, onSurface = Ink,
    surfaceVariant = Color(0xFFCFD8DD), onSurfaceVariant = Color(0xFF475560),
    surfaceContainerLowest = Plate, surfaceContainerLow = Plate, surfaceContainer = Plate,
    surfaceContainerHigh = Plate, surfaceContainerHighest = Color(0xFFDCE3E7),
    outline = Color(0xFF6E7D88), outlineVariant = Color(0xFFBCC7CE),
    error = Color(0xFFA6322A), onError = Plate,
    inverseSurface = Gunmetal, inverseOnSurface = Plate, inversePrimary = Color(0xFFEBC570),
)

private val dark = darkColorScheme(
    primary = Color(0xFFEBC570), onPrimary = Ink,
    primaryContainer = Brass, onPrimaryContainer = Ink,
    secondary = Color(0xFFB9C6CE), onSecondary = Ink,
    secondaryContainer = Color(0xFF3A4852), onSecondaryContainer = Color(0xFFE6EBEE),
    tertiary = Color(0xFFEBC570), onTertiary = Ink,
    background = Color(0xFF192026), onBackground = Color(0xFFE6EBEE),
    surface = Color(0xFF232C33), onSurface = Color(0xFFE6EBEE),
    surfaceVariant = Color(0xFF34414A), onSurfaceVariant = Color(0xFFB3C0C9),
    surfaceContainerLowest = Color(0xFF192026), surfaceContainerLow = Color(0xFF232C33),
    surfaceContainer = Color(0xFF232C33), surfaceContainerHigh = Color(0xFF28323A),
    surfaceContainerHighest = Color(0xFF34414A),
    outline = Color(0xFF8C9BA6), outlineVariant = Color(0xFF45535D),
    error = Color(0xFFF0968C), onError = Ink,
    inverseSurface = Color(0xFFE6EBEE), inverseOnSurface = Ink, inversePrimary = Color(0xFF7A5410),
)

private val Barlow = FontFamily(
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium),
    Font(R.font.barlow_semibold, FontWeight.SemiBold),
)
private val BarlowCondensed = FontFamily(Font(R.font.barlow_condensed_semibold, FontWeight.SemiBold))

private fun body(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Barlow, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)

private fun head(size: Int, line: Int) =
    TextStyle(fontFamily = BarlowCondensed, fontWeight = FontWeight.SemiBold, fontSize = size.sp, lineHeight = line.sp)

private val type = Typography(
    headlineLarge = head(32, 36), headlineMedium = head(28, 32), headlineSmall = head(24, 29),
    titleLarge = head(23, 28), titleMedium = body(17, 21, FontWeight.SemiBold), titleSmall = body(15, 20, FontWeight.SemiBold),
    bodyLarge = body(17, 24), bodyMedium = body(16, 22), bodySmall = body(14, 18),
    labelLarge = body(16, 20, FontWeight.SemiBold), labelMedium = body(14, 18, FontWeight.Medium), labelSmall = body(13, 16, FontWeight.Medium),
)

@Composable
fun MachineTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = if (isSystemInDarkTheme()) dark else light,
    typography = type,
    shapes = Shapes(
        extraSmall = RoundedCornerShape(4.dp), small = RoundedCornerShape(6.dp), medium = RoundedCornerShape(8.dp),
        large = RoundedCornerShape(10.dp), extraLarge = RoundedCornerShape(12.dp),
    ),
    content = content,
)
