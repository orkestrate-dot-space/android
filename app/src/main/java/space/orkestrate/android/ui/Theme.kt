package space.orkestrate.android.ui

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import space.orkestrate.android.R

/**
 * Monochrome design system (faithful to orkestrate.space/design.md).
 *
 * Palette: pure #000000 canvas, #0C0C0C raised sheets, white ink at fixed
 * opacities, and hairline dividers. Zero accent colours, zero status dots,
 * zero gradients. One solid white pill per view. Inter for headings/UI,
 * Geist Mono strictly for peer IDs, URLs, codes, models, and task IDs.
 */
object Ork {
  // Backgrounds (back to front)
  val Canvas = Color(0xFF000000)
  val Raised = Color(0xFF0C0C0C)
  val Bar = Color(0xFF111111)
  val Tile = Color(0x09FFFFFF)             // white 3.5%
  val FillQuiet = Color(0x12FFFFFF)        // white 7%
  val FillQuietPressed = Color(0x1FFFFFFF) // white 12%
  val FillOnSheet = Color(0x1AFFFFFF)      // white 10%
  val Scrim = Color(0x66000000)            // black 40%

  // Hairlines & borders
  val Rule = Color(0x14FFFFFF)             // white 8%
  val RuleStrong = Color(0x1AFFFFFF)       // white 10%
  val Edge = Color(0x17FFFFFF)             // white 9%
  val ControlEdge = Color(0x26FFFFFF)      // white 15%
  val Bracket = Color(0x4DFFFFFF)          // white 30%

  // Ink hierarchy
  val Ink = Color(0xFFFFFFFF)              // 100%
  val InkControl = Color(0xD9FFFFFF)       // white 85%
  val InkIcon = Color(0xB3FFFFFF)          // white 70%
  val InkBody = Color(0x8CFFFFFF)          // white 55%
  val InkCaption = Color(0x80FFFFFF)       // white 50% (floor for < 24sp)
  val InkMuted = Color(0x73FFFFFF)         // white 45% (>= 24sp headings only)
  val InkDecor = Color(0x4DFFFFFF)         // white 30% (strokes/handles only)
  val Destructive = Color(0xFFEF4444)      // errors & unpair only

  // Radii
  val Pill = CircleShape
  val Panel = RoundedCornerShape(20.dp)
  val SheetTop = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
  val TileShape = RoundedCornerShape(16.dp)
  val Control = RoundedCornerShape(12.dp)

  // 4dp spacing grid
  object Space {
    val xs = 4.dp
    val tight = 8.dp
    val sm = 12.dp
    val near = 16.dp
    val sheetGutter = 20.dp
    val screenGutter = 24.dp
    val section = 32.dp
    val block = 40.dp
  }

  // Families
  val Inter = FontFamily(
    Font(R.font.inter, weight = FontWeight.W400),
    Font(R.font.inter, weight = FontWeight.W500),
    Font(R.font.inter, weight = FontWeight(550)),
  )
  val GeistMono = FontFamily(Font(R.font.geist_mono, weight = FontWeight.W400))

  // Type scale
  val Display = TextStyle(
    fontFamily = Inter,
    fontWeight = FontWeight.W400,
    fontSize = 32.sp,
    lineHeight = 38.sp,
    letterSpacing = (-0.64).sp,
  )
  val Title = TextStyle(
    fontFamily = Inter,
    fontWeight = FontWeight.W400,
    fontSize = 26.sp,
    lineHeight = 32.sp,
    letterSpacing = (-0.52).sp,
  )
  val Heading = TextStyle(
    fontFamily = Inter,
    fontWeight = FontWeight.W400,
    fontSize = 19.sp,
    lineHeight = 24.sp,
  )
  val Body = TextStyle(
    fontFamily = Inter,
    fontWeight = FontWeight.W400,
    fontSize = 16.sp,
    lineHeight = 24.sp,
  )
  val BodySm = TextStyle(
    fontFamily = Inter,
    fontWeight = FontWeight.W400,
    fontSize = 15.sp,
    lineHeight = 22.sp,
  )
  val Label = TextStyle(
    fontFamily = Inter,
    fontWeight = FontWeight.W500,
    fontSize = 14.sp,
    lineHeight = 18.sp,
  )
  val ButtonLabel = TextStyle(
    fontFamily = Inter,
    fontWeight = FontWeight(550),
    fontSize = 15.sp,
    lineHeight = 18.sp,
  )
  val Caption = TextStyle(
    fontFamily = Inter,
    fontWeight = FontWeight.W400,
    fontSize = 13.sp,
    lineHeight = 18.sp,
  )
  val Mono = TextStyle(
    fontFamily = GeistMono,
    fontWeight = FontWeight.W400,
    fontSize = 15.sp,
    lineHeight = 22.sp,
  )
  val MonoSm = TextStyle(
    fontFamily = GeistMono,
    fontWeight = FontWeight.W400,
    fontSize = 13.sp,
    lineHeight = 18.sp,
  )
}

private val Scheme = darkColorScheme(
  background = Ork.Canvas,
  surface = Ork.Canvas,
  surfaceVariant = Ork.Raised,
  primary = Ork.Ink,
  onPrimary = Ork.Canvas,
  secondary = Ork.InkControl,
  onSecondary = Ork.Canvas,
  tertiary = Ork.InkBody,
  onBackground = Ork.Ink,
  onSurface = Ork.Ink,
  error = Ork.Destructive,
  outline = Ork.Rule,
  outlineVariant = Ork.Edge,
)

private val Type = Typography(
  displaySmall = Ork.Display,
  titleLarge = Ork.Title,
  titleMedium = Ork.Heading,
  bodyLarge = Ork.Body,
  bodyMedium = Ork.BodySm,
  labelLarge = Ork.Label,
  labelSmall = Ork.Caption,
)

@Composable
fun OrkestrateTheme(content: @Composable () -> Unit) {
  MaterialTheme(colorScheme = Scheme, typography = Type, content = content)
}
