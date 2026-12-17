package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme =
  darkColorScheme(
    primary = SophisticatedPrimary,
    onPrimary = SophisticatedOnPrimary,
    secondary = SophisticatedPrimary.copy(alpha = 0.8f),
    onSecondary = SophisticatedOnPrimary,
    tertiary = Pink80,
    background = SophisticatedBg,
    surface = SophisticatedSurface,
    onBackground = SophisticatedOnBackground,
    onSurface = SophisticatedOnBackground,
    surfaceVariant = SophisticatedSurface,
    onSurfaceVariant = SophisticatedSecondaryText,
    outline = SophisticatedBorder,
    outlineVariant = SophisticatedBorder
  )

private val LightColorScheme = DarkColorScheme // Force sophisticated dark for consistent elegant styling


@Composable
fun MyApplicationTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  // Use our customized brand scheme by default
  dynamicColor: Boolean = false,
  content: @Composable () -> Unit,
) {
  val colorScheme =
    when {
      dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
        val context = LocalContext.current
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
      }

      darkTheme -> DarkColorScheme
      else -> LightColorScheme
    }

  MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
}
