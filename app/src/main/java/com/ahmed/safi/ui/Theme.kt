package com.ahmed.safi.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.SouthWest
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.ahmed.safi.R

// ─── Obsidian Minimal Palette ────────────────────────────────
val ObsidianBg = Color(0xFF0B0C0E)
val ObsidianSurface = Color(0xFF15171A)
val ObsidianSurfaceElevated = Color(0xFF1E2126)
val ObsidianOutline = Color(0xFF262A30)
val ObsidianMuted = Color(0xFF8E929B)

val LightBg = Color(0xFFF7F8FA)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceElevated = Color(0xFFECEEF2)
val LightOutline = Color(0xFFE2E5EB)
val LightMuted = Color(0xFF6B7280)

val SafiMint = Color(0xFF34D399)
val SafiCoral = Color(0xFFF87171)
val SafiAmber = Color(0xFFFBBF24)
val SafiBlue = Color(0xFF60A5FA)
val SafiPurple = Color(0xFFA78BFA)

val CairoFamily = FontFamily(
    Font(R.font.cairo_regular, FontWeight.Normal),
    Font(R.font.cairo_regular, FontWeight.Medium),
    Font(R.font.cairo_bold, FontWeight.SemiBold),
    Font(R.font.cairo_bold, FontWeight.Bold)
)

private val SafiDarkScheme = darkColorScheme(
    primary = Color.White,
    onPrimary = ObsidianBg,
    secondary = SafiMint,
    onSecondary = ObsidianBg,
    tertiary = SafiAmber,
    background = ObsidianBg,
    onBackground = Color.White,
    surface = ObsidianSurface,
    onSurface = Color.White,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = ObsidianMuted,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutline,
    error = SafiCoral,
    onError = ObsidianBg
)

private val SafiLightScheme = lightColorScheme(
    primary = Color(0xFF111318),
    onPrimary = Color.White,
    secondary = Color(0xFF059669),
    onSecondary = Color.White,
    tertiary = Color(0xFFD97706),
    background = LightBg,
    onBackground = Color(0xFF111318),
    surface = LightSurface,
    onSurface = Color(0xFF111318),
    surfaceVariant = LightSurfaceElevated,
    onSurfaceVariant = LightMuted,
    outline = LightOutline,
    outlineVariant = LightOutline,
    error = Color(0xFFDC2626),
    onError = Color.White
)

private val SafiTypography = Typography(
    displayMedium = TextStyle(fontFamily = CairoFamily, fontWeight = FontWeight.Bold, fontSize = 38.sp, lineHeight = 46.sp),
    headlineSmall = TextStyle(fontFamily = CairoFamily, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 32.sp),
    titleLarge = TextStyle(fontFamily = CairoFamily, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontFamily = CairoFamily, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = CairoFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = CairoFamily, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = CairoFamily, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = CairoFamily, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = CairoFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontFamily = CairoFamily, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = CairoFamily, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp)
)

val LocalHideAmounts = compositionLocalOf { false }

data class CategoryVisual(val icon: ImageVector, val tint: Color)

fun categoryVisual(category: String): CategoryVisual = when (category) {
    "أكل وشرب" -> CategoryVisual(Icons.Default.Restaurant, Color(0xFFFB923C))
    "مواصلات" -> CategoryVisual(Icons.Default.DirectionsCar, SafiBlue)
    "فواتير" -> CategoryVisual(Icons.Default.ReceiptLong, SafiAmber)
    "تسوق" -> CategoryVisual(Icons.Default.ShoppingBag, Color(0xFFF472B6))
    "ترفيه" -> CategoryVisual(Icons.Default.Movie, SafiPurple)
    "صحة" -> CategoryVisual(Icons.Default.LocalHospital, SafiCoral)
    "تعليم" -> CategoryVisual(Icons.Default.School, Color(0xFF38BDF8))
    "شغل" -> CategoryVisual(Icons.Default.Work, Color(0xFF94A3B8))
    "اشتراكات" -> CategoryVisual(Icons.Default.Autorenew, SafiPurple)
    "سداد كارت" -> CategoryVisual(Icons.Default.CreditCard, SafiBlue)
    "مرتب" -> CategoryVisual(Icons.Default.AccountBalanceWallet, SafiMint)
    "تحويل وارد" -> CategoryVisual(Icons.Default.SouthWest, SafiMint)
    "تحويل داخلي" -> CategoryVisual(Icons.Default.SwapHoriz, ObsidianMuted)
    "استرداد" -> CategoryVisual(Icons.Default.Replay, SafiMint)
    else -> CategoryVisual(Icons.Default.Category, ObsidianMuted)
}

@Composable
fun SafiTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) SafiDarkScheme else SafiLightScheme,
        typography = SafiTypography,
        content = content
    )
}
