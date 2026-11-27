package space.orkestrate.android.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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

object Ork {
  val Canvas = Color(0xFF000000)
  val Raised = Color(0xFF0C0C0C)
  val Tile = Color(0x09FFFFFF)
  val FillQuiet = Color(0x12FFFFFF)
  val FillOnSheet = Color(0x1AFFFFFF)
  val Scrim = Color(0x66000000)

  val Rule = Color(0x14FFFFFF)
  val Edge = Color(0x17FFFFFF)
  val ControlEdge = Color(0x26FFFFFF)
  val Bracket = Color(0x4DFFFFFF)

  val Ink = Color(0xFFFFFFFF)
  val InkControl = Color(0xD9FFFFFF)
  val InkIcon = Color(0xB3FFFFFF)
  val InkBody = Color(0x8CFFFFFF)
  val InkCaption = Color(0x80FFFFFF)
  val InkMuted = Color(0x73FFFFFF)
  val InkDecor = Color(0x4DFFFFFF)
  val Destructive = Color(0xFFEF4444)

  val InterFamily = FontFamily(Font(R.font.inter, FontWeight.Normal))
  val MonoFamily = FontFamily(Font(R.font.geist_mono, FontWeight.Normal))

  val Display = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Normal, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.6).sp)
  val Title = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Normal, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.4).sp)
  val Heading = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Normal, fontSize = 18.sp, lineHeight = 24.sp)
  val Body = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp)
  val BodySm = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp)
  val Label = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp)
  val ButtonLabel = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp)
  val Caption = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp)
  val Mono = TextStyle(fontFamily = MonoFamily, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp)
  val MonoSm = TextStyle(fontFamily = MonoFamily, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp)

  val PanelShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
  val ControlShape = RoundedCornerShape(12.dp)
  val PillShape = RoundedCornerShape(999.dp)
}

@Composable
fun OrkestrateTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = darkColorScheme(
      background = Ork.Canvas,
      surface = Ork.Raised,
      primary = Ork.Ink,
      onPrimary = Ork.Canvas,
      onBackground = Ork.Ink,
      onSurface = Ork.Ink,
      error = Ork.Destructive,
    ),
    content = content,
  )
}
