package dev.ma.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.ma.app.R

/*
 * Zen Old Mincho: a brush-born serif for titles and verse. Zen Kaku Gothic New: a calm,
 * slightly humanist sans for reading. Both carry Latin, Cyrillic and Japanese, so a
 * haiku, a line of Tyutchev and a Machado verse share one voice. JetBrains Mono for
 * domains and digits.
 */
val Mincho = FontFamily(
    Font(R.font.zen_old_mincho_regular, FontWeight.Normal),
    Font(R.font.zen_old_mincho_medium, FontWeight.Medium),
)

val Gothic = FontFamily(
    Font(R.font.zen_kaku_gothic_new_light, FontWeight.Light),
    Font(R.font.zen_kaku_gothic_new_regular, FontWeight.Normal),
    Font(R.font.zen_kaku_gothic_new_medium, FontWeight.Medium),
)

val Mono = FontFamily(Font(R.font.jetbrains_mono, FontWeight.Normal))

val MaTypography = Typography(
    displaySmall = TextStyle(fontFamily = Mincho, fontSize = 34.sp, lineHeight = 44.sp, letterSpacing = 0.4.sp),
    headlineMedium = TextStyle(fontFamily = Mincho, fontSize = 30.sp, lineHeight = 38.sp, letterSpacing = 0.3.sp),
    headlineSmall = TextStyle(fontFamily = Mincho, fontSize = 24.sp, lineHeight = 32.sp, letterSpacing = 0.2.sp),
    titleLarge = TextStyle(fontFamily = Mincho, fontSize = 20.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontFamily = Gothic, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 0.15.sp),
    titleSmall = TextStyle(fontFamily = Gothic, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp),
    bodyLarge = TextStyle(fontFamily = Gothic, fontSize = 16.sp, lineHeight = 26.sp, letterSpacing = 0.2.sp),
    bodyMedium = TextStyle(fontFamily = Gothic, fontSize = 14.sp, lineHeight = 22.sp, letterSpacing = 0.2.sp),
    bodySmall = TextStyle(fontFamily = Gothic, fontSize = 12.sp, lineHeight = 18.sp, letterSpacing = 0.3.sp),
    labelLarge = TextStyle(fontFamily = Gothic, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.6.sp),
    labelMedium = TextStyle(fontFamily = Gothic, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.8.sp),
    labelSmall = TextStyle(fontFamily = Gothic, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 16.sp, letterSpacing = 1.2.sp),
)
