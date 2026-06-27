package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme =
  darkColorScheme(
    primary = NeonCrimson,
    secondary = LightGray,
    tertiary = CardBorder,
    background = DeepBlack,
    surface = DarkGray,
    onPrimary = DeepBlack,
    onSecondary = LightSilver,
    onBackground = GhostWhite,
    onSurface = LightSilver
  )

@Composable
fun MyApplicationTheme(
  darkTheme: Boolean = true, // Force dark theme for NETHER
  dynamicColor: Boolean = false, // Disable dynamic material colors to preserve signature neon-crimson look
  content: @Composable () -> Unit,
) {
  val colorScheme = DarkColorScheme

  MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
}
