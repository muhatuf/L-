package io.github.muhatuf.lhgo.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.muhatuf.lhgo.res.Res
import io.github.muhatuf.lhgo.res.bigshoulders_display_bold
import io.github.muhatuf.lhgo.res.bigshoulders_display_extrabold
import io.github.muhatuf.lhgo.res.bigshoulders_stencil_extrabold
import org.jetbrains.compose.resources.Font

// The city's palette.
val Manche = Color(0xFF0B3C5D)        // the Channel, deep
val MancheLight = Color(0xFF9FC9E8)   // the Channel, on a good day
val Escale = Color(0xFFFF6B35)        // container cranes, the lighthouse, sunsets
val Perret = Color(0xFFECE9E4)        // Perret's concrete, warm
val PerretDark = Color(0xFF8A8F98)
val Galet = Color(0xFF5B6470)         // pebbles
val Good = Color(0xFF2E9E6A)
val Warn = Color(0xFFE0A100)
val Bad = Color(0xFFD64545)

private val Light = lightColorScheme(
    primary = Manche, onPrimary = Color.White,
    primaryContainer = Color(0xFFD5E6F3), onPrimaryContainer = Manche,
    secondary = Escale, onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE0D3), onSecondaryContainer = Color(0xFF5A1C00),
    tertiary = Good,
    background = Color(0xFFF7F5F2), onBackground = Color(0xFF14181D),
    surface = Color.White, onSurface = Color(0xFF14181D),
    surfaceVariant = Perret, onSurfaceVariant = Galet,
    surfaceContainer = Color(0xFFF1EEEA),
    surfaceContainerHigh = Color(0xFFEAE6E1),
    outline = Color(0xFFCBC6BF), outlineVariant = Color(0xFFE2DED8),
    error = Bad,
)

private val Dark = darkColorScheme(
    primary = MancheLight, onPrimary = Color(0xFF032338),
    primaryContainer = Color(0xFF14405F), onPrimaryContainer = Color(0xFFD5E6F3),
    secondary = Escale, onSecondary = Color.White,
    secondaryContainer = Color(0xFF5A2A14), onSecondaryContainer = Color(0xFFFFDBCC),
    tertiary = Color(0xFF5CCB95),
    background = Color(0xFF0A131C), onBackground = Color(0xFFE6E9EC),
    surface = Color(0xFF111D29), onSurface = Color(0xFFE6E9EC),
    surfaceVariant = Color(0xFF1B2836), onSurfaceVariant = Color(0xFFA9B3BE),
    surfaceContainer = Color(0xFF15222F),
    surfaceContainerHigh = Color(0xFF1C2A39),
    outline = Color(0xFF3A4856), outlineVariant = Color(0xFF26333F),
    error = Color(0xFFFF8A80),
)

/**
 * LH GO's type. Titles are set in Big Shoulders, a condensed grotesque cut like
 * port signage; big numbers (the temperature, the Indice Plage, sunset and
 * sailing times) in its stencil cut, like the codes painted on the containers
 * at Port 2000. Body text stays in the phone's own font, the most legible at
 * small sizes. Fonts: commonMain/composeResources/font, SIL OFL (docs/licenses).
 *
 *   display*   stencil, for numbers only
 *   headline*  screen titles, place names
 *   titleLarge section titles, short values
 */
@Composable
private fun lhgoTypography(): Typography {
    val titles = FontFamily(
        Font(Res.font.bigshoulders_display_bold, FontWeight.Bold),
        Font(Res.font.bigshoulders_display_extrabold, FontWeight.ExtraBold),
    )
    val numbers = FontFamily(Font(Res.font.bigshoulders_stencil_extrabold, FontWeight.ExtraBold))
    return remember(titles, numbers) {
        val base = Typography()
        fun TextStyle.inNumbers(size: Int, line: Int, tracking: Double = 0.0) = copy(
            fontFamily = numbers, fontWeight = FontWeight.ExtraBold,
            fontSize = size.sp, lineHeight = line.sp, letterSpacing = tracking.sp,
        )
        fun TextStyle.inTitles(size: Int, line: Int, weight: FontWeight = FontWeight.ExtraBold, tracking: Double = 0.0) = copy(
            fontFamily = titles, fontWeight = weight,
            fontSize = size.sp, lineHeight = line.sp, letterSpacing = tracking.sp,
        )
        Typography(
            displayLarge = base.displayLarge.inNumbers(96, 92, -1.0),
            displayMedium = base.displayMedium.inNumbers(64, 64, -0.5),
            displaySmall = base.displaySmall.inNumbers(42, 44),
            headlineLarge = base.headlineLarge.inTitles(40, 44),
            headlineMedium = base.headlineMedium.inTitles(32, 36),
            headlineSmall = base.headlineSmall.inTitles(27, 32),
            titleLarge = base.titleLarge.inTitles(25, 30, FontWeight.Bold, 0.2),
            titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp),
        )
    }
}

private val Shapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
)

@Composable
fun LhgoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        typography = lhgoTypography(),
        shapes = Shapes,
        content = content,
    )
}
