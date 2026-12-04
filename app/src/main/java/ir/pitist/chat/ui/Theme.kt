package ir.pitist.chat.ui

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection

private val Brand = Color(0xFF1E6FD9)

private val LightColors = lightColorScheme(primary = Brand)
private val DarkColors = darkColorScheme(primary = Color(0xFF8AB4F8))

/**
 * فونت B Yekan را (اگر فایلش در assets/fonts/BYekan.ttf باشد) بارگذاری می‌کند.
 * اگر نبود، فونت پیش‌فرض سیستم برای فارسی استفاده می‌شود و اپ خراب نمی‌شود.
 */
private fun loadFont(context: Context): FontFamily? = runCatching {
    val tf = android.graphics.Typeface.createFromAsset(context.assets, "fonts/BYekan.ttf")
    FontFamily(androidx.compose.ui.text.font.Typeface(tf))
}.getOrNull()

private fun Typography.withFont(f: FontFamily) = Typography(
    displayLarge = displayLarge.copy(fontFamily = f),
    displayMedium = displayMedium.copy(fontFamily = f),
    displaySmall = displaySmall.copy(fontFamily = f),
    headlineLarge = headlineLarge.copy(fontFamily = f),
    headlineMedium = headlineMedium.copy(fontFamily = f),
    headlineSmall = headlineSmall.copy(fontFamily = f),
    titleLarge = titleLarge.copy(fontFamily = f),
    titleMedium = titleMedium.copy(fontFamily = f),
    titleSmall = titleSmall.copy(fontFamily = f),
    bodyLarge = bodyLarge.copy(fontFamily = f),
    bodyMedium = bodyMedium.copy(fontFamily = f),
    bodySmall = bodySmall.copy(fontFamily = f),
    labelLarge = labelLarge.copy(fontFamily = f),
    labelMedium = labelMedium.copy(fontFamily = f),
    labelSmall = labelSmall.copy(fontFamily = f),
)

@Composable
fun PitistTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val family = remember { loadFont(context) }
    val typography = remember(family) {
        if (family != null) Typography().withFont(family) else Typography()
    }
    // کل اپ راست‌به‌چپ است
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
            typography = typography,
            content = content,
        )
    }
}
