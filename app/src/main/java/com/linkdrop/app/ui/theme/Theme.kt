package com.linkdrop.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.linkdrop.app.domain.model.SocialPlatform

private val ObsidianMintDarkColors = darkColorScheme(
    primary = Color(0xFF10B981),
    onPrimary = Color(0xFF032217),
    primaryContainer = Color(0xFF0D382B),
    onPrimaryContainer = Color(0xFFA7F3D0),
    secondary = Color(0xFF34D399),
    onSecondary = Color(0xFF06291D),
    secondaryContainer = Color(0xFF14352B),
    onSecondaryContainer = Color(0xFFD1FAE5),
    tertiary = Color(0xFF2DD4BF),
    onTertiary = Color(0xFF042F2E),
    background = Color(0xFF0C0F12),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF111519),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1E252C),
    onSurfaceVariant = Color(0xFFB4C0C8),
    surfaceTint = Color(0xFF10B981),
    surfaceContainerLowest = Color(0xFF090C0E),
    surfaceContainerLow = Color(0xFF111519),
    surfaceContainer = Color(0xFF161B20),
    surfaceContainerHigh = Color(0xFF1C2228),
    surfaceContainerHighest = Color(0xFF232A31),
    outline = Color(0xFF475569),
    outlineVariant = Color(0xFF2A333C),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A)
)

private val ObsidianMintLightColors = lightColorScheme(
    primary = Color(0xFF059669),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD1FAE5),
    onPrimaryContainer = Color(0xFF022C22),
    secondary = Color(0xFF10B981),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE2F7EF),
    onSecondaryContainer = Color(0xFF064E3B),
    background = Color(0xFFF5F8F7),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE6EFEA),
    onSurfaceVariant = Color(0xFF334155),
    surfaceTint = Color(0xFF059669),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8FBFA),
    surfaceContainer = Color(0xFFF0F5F3),
    surfaceContainerHigh = Color(0xFFE7EFEC),
    surfaceContainerHighest = Color(0xFFDEE8E4),
    outline = Color(0xFF94A3B8),
    outlineVariant = Color(0xFFCBD5E1)
)

fun platformBrandColor(platform: SocialPlatform): Color = when (platform) {
    SocialPlatform.INSTAGRAM -> Color(0xFFE1306C)
    SocialPlatform.TIKTOK -> Color(0xFF25F4EE)
    SocialPlatform.TWITTER_X -> Color(0xFF94A3B8)
    SocialPlatform.YOUTUBE -> Color(0xFFFF4E45)
    SocialPlatform.REDDIT -> Color(0xFFFF5700)
    SocialPlatform.FACEBOOK -> Color(0xFF3B82F6)
    SocialPlatform.THREADS -> Color(0xFFE2E8F0)
    SocialPlatform.GENERIC -> Color(0xFF10B981)
}

@Composable
fun LinkDropTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> ObsidianMintDarkColors
        else -> ObsidianMintLightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}