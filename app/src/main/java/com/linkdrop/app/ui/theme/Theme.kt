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
    primaryContainer = Color(0xFF0A2E23),
    onPrimaryContainer = Color(0xFF6EE7B7),
    secondary = Color(0xFF34D399),
    onSecondary = Color(0xFF06291D),
    secondaryContainer = Color(0xFF132D25),
    onSecondaryContainer = Color(0xFFA7F3D0),
    tertiary = Color(0xFF2DD4BF),
    background = Color(0xFF0E1113),
    onBackground = Color(0xFFECF1F4),
    surface = Color(0xFF14181C),
    onSurface = Color(0xFFECF1F4),
    surfaceVariant = Color(0xFF1B2126),
    onSurfaceVariant = Color(0xFF9BA7B0),
    outline = Color(0xFF37424A),
    outlineVariant = Color(0xFF283138),
    error = Color(0xFFF87171)
)

private val ObsidianMintLightColors = lightColorScheme(
    primary = Color(0xFF059669),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD1FAE5),
    onPrimaryContainer = Color(0xFF022C22),
    secondary = Color(0xFF10B981),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFF6F9F8),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFE9F0ED),
    onSurfaceVariant = Color(0xFF475569),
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