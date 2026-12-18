package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

val InstrumentSerifFamily = FontFamily(
  Font(R.font.instrument_serif, FontWeight.Normal)
)

val PlusJakartaSansFamily = FontFamily(
  Font(R.font.plus_jakarta_sans, FontWeight.Normal),
  Font(R.font.plus_jakarta_sans, FontWeight.Medium),
  Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
  Font(R.font.plus_jakarta_sans, FontWeight.Bold)
)

val JetBrainsMonoFamily = FontFamily(
  Font(R.font.jetbrains_mono, FontWeight.Normal),
  Font(R.font.jetbrains_mono, FontWeight.Medium)
)

fun buildLibrixTypography(scale: Float = 1.0f): Typography {
  val s = scale.coerceIn(0.85f, 1.3f)
  return Typography(
    displaySmall = TextStyle(
      fontFamily = InstrumentSerifFamily,
      fontWeight = FontWeight.Normal,
      fontSize = (34 * s).sp,
      lineHeight = (40 * s).sp
    ),
    headlineMedium = TextStyle(
      fontFamily = InstrumentSerifFamily,
      fontWeight = FontWeight.Normal,
      fontSize = (28 * s).sp,
      lineHeight = (34 * s).sp
    ),
    headlineSmall = TextStyle(
      fontFamily = PlusJakartaSansFamily,
      fontWeight = FontWeight.SemiBold,
      fontSize = (22 * s).sp,
      lineHeight = (28 * s).sp
    ),
    titleLarge = TextStyle(
      fontFamily = PlusJakartaSansFamily,
      fontWeight = FontWeight.SemiBold,
      fontSize = (19 * s).sp,
      lineHeight = (26 * s).sp
    ),
    titleMedium = TextStyle(
      fontFamily = PlusJakartaSansFamily,
      fontWeight = FontWeight.SemiBold,
      fontSize = (16 * s).sp,
      lineHeight = (22 * s).sp
    ),
    titleSmall = TextStyle(
      fontFamily = PlusJakartaSansFamily,
      fontWeight = FontWeight.Medium,
      fontSize = (14 * s).sp,
      lineHeight = (20 * s).sp
    ),
    bodyLarge = TextStyle(
      fontFamily = PlusJakartaSansFamily,
      fontWeight = FontWeight.Normal,
      fontSize = (15 * s).sp,
      lineHeight = (22 * s).sp
    ),
    bodyMedium = TextStyle(
      fontFamily = PlusJakartaSansFamily,
      fontWeight = FontWeight.Normal,
      fontSize = (13.5f * s).sp,
      lineHeight = (19 * s).sp
    ),
    bodySmall = TextStyle(
      fontFamily = PlusJakartaSansFamily,
      fontWeight = FontWeight.Normal,
      fontSize = (12 * s).sp,
      lineHeight = (16 * s).sp
    ),
    labelLarge = TextStyle(
      fontFamily = PlusJakartaSansFamily,
      fontWeight = FontWeight.SemiBold,
      fontSize = (13.5f * s).sp,
      lineHeight = (18 * s).sp
    ),
    labelMedium = TextStyle(
      fontFamily = PlusJakartaSansFamily,
      fontWeight = FontWeight.Medium,
      fontSize = (12 * s).sp,
      lineHeight = (16 * s).sp
    ),
    labelSmall = TextStyle(
      fontFamily = JetBrainsMonoFamily,
      fontWeight = FontWeight.Medium,
      fontSize = (11 * s).sp,
      lineHeight = (14 * s).sp
    )
  )
}
