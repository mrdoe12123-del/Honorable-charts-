package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class AirChatExtendedColors(
    val onlineDot: Color,
    val outgoingBubble: Color,
    val onOutgoingBubble: Color,
    val incomingBubble: Color,
    val onIncomingBubble: Color,
    val radarRing: Color,
    val heroBannerBg: Color,
    val cardBorder: Color,
    val readReceiptBlue: Color,
    val outgoingTickRead: Color,
    val replyAccent: Color,
    val wallpaperTint: Color
)

private val LightExtendedColors = AirChatExtendedColors(
    onlineDot = Color(0xFF00B884),
    outgoingBubble = MintDeep,
    onOutgoingBubble = Color.White,
    incomingBubble = MistLight,
    onIncomingBubble = InkDark,
    radarRing = MintDeep,
    heroBannerBg = Color(0xFF0B1B26),
    cardBorder = MistBorderLight,
    readReceiptBlue = Color(0xFF1B9EE0),
    outgoingTickRead = Color(0xFF7BE3FF),
    replyAccent = MintDeep,
    wallpaperTint = Color(0xFF008767).copy(alpha = 0.055f)
)

private val DarkExtendedColors = AirChatExtendedColors(
    onlineDot = MintElectric,
    outgoingBubble = MintContainerDark,
    onOutgoingBubble = MintOnContainerDark,
    incomingBubble = NavySurfaceHigh,
    onIncomingBubble = InkLight,
    radarRing = MintElectric,
    heroBannerBg = Color(0xFF0B1B26),
    cardBorder = NavyBorderDark,
    readReceiptBlue = Color(0xFF53C6FF),
    outgoingTickRead = Color(0xFF53C6FF),
    replyAccent = MintElectric,
    wallpaperTint = Color(0xFF00D69F).copy(alpha = 0.06f)
)

val LocalAirChatColors = staticCompositionLocalOf { LightExtendedColors }

private val LightColorScheme = lightColorScheme(
    primary = MintDeep,
    onPrimary = Color.White,
    primaryContainer = MintContainerLight,
    onPrimaryContainer = MintOnContainerLight,
    secondary = OceanSlate,
    onSecondary = Color.White,
    secondaryContainer = OceanContainerLight,
    onSecondaryContainer = InkDark,
    tertiary = CoralSignal,
    onTertiary = Color.White,
    tertiaryContainer = CoralContainerLight,
    onTertiaryContainer = Color(0xFF3E0B02),
    background = ChalkLight,
    onBackground = InkDark,
    surface = PureWhite,
    onSurface = InkDark,
    surfaceVariant = MistLight,
    onSurfaceVariant = InkMutedDark,
    outline = MistBorderLight,
    error = ErrorLight
)

private val DarkColorScheme = darkColorScheme(
    primary = MintElectric,
    onPrimary = Color(0xFF003828),
    primaryContainer = MintContainerDark,
    onPrimaryContainer = MintOnContainerDark,
    secondary = OceanSoft,
    onSecondary = Color(0xFF082738),
    secondaryContainer = OceanContainerDark,
    onSecondaryContainer = InkLight,
    tertiary = CoralBright,
    onTertiary = Color(0xFF420D03),
    tertiaryContainer = CoralContainerDark,
    onTertiaryContainer = Color(0xFFFFDAD2),
    background = NavyMidnight,
    onBackground = InkLight,
    surface = NavySurface,
    onSurface = InkLight,
    surfaceVariant = NavySurfaceHigh,
    onSurfaceVariant = InkMutedLight,
    outline = NavyBorderDark,
    error = ErrorDark
)

val AirChatShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AirChatTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalAirChatColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AirChatTypography,
            shapes = AirChatShapes,
            content = content
        )
    }
}
