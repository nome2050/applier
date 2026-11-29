package app.applier.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** AMOLED + One UI inspired palette: true black canvas, softly raised dark cards, calm blue accent. */
object Ap {
    val Black = Color(0xFF000000)
    val Card = Color(0xFF151517)
    val CardHigh = Color(0xFF1E1E21)
    val Stroke = Color(0xFF2A2A2E)
    val Text = Color(0xFFF2F2F4)
    val TextDim = Color(0xFF9A9AA2)
    val Blue = Color(0xFF3E91FF)
    val BlueSoft = Color(0xFF12294A)
    val Green = Color(0xFF35C97B)
    val GreenSoft = Color(0xFF0E2A1D)
    val Amber = Color(0xFFFFB547)
    val AmberSoft = Color(0xFF33260C)
    val Red = Color(0xFFFF5C5C)
    val RedSoft = Color(0xFF3A1414)

    val CardShape = RoundedCornerShape(28.dp)
    val GroupTop = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
    val GroupMid = RoundedCornerShape(6.dp)
    val GroupBottom = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 28.dp, bottomEnd = 28.dp)
    val GroupSingle = RoundedCornerShape(28.dp)
}

private val scheme = darkColorScheme(
    primary = Ap.Blue, onPrimary = Color.White,
    primaryContainer = Ap.BlueSoft, onPrimaryContainer = Color(0xFFD6E6FF),
    secondary = Ap.Green, background = Ap.Black, onBackground = Ap.Text,
    surface = Ap.Black, onSurface = Ap.Text, surfaceVariant = Ap.Card, onSurfaceVariant = Ap.TextDim,
    surfaceContainer = Ap.Card, surfaceContainerHigh = Ap.CardHigh, surfaceContainerLowest = Ap.Black,
    outline = Ap.Stroke, outlineVariant = Ap.Stroke, error = Ap.Red,
)

private val type = Typography(
    displaySmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 34.sp, lineHeight = 40.sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 26.sp, lineHeight = 32.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
)

@Composable
fun ApplierTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = scheme, typography = type, content = content)
