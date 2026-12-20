package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Immutable
data class ZappChatColors(
    val sentBubble: Color,
    val onSentBubble: Color,
    val receivedBubble: Color,
    val onReceivedBubble: Color,
    val onlineIndicator: Color,
    val statusRingActive: Color,
    val unreadBadge: Color,
    val onUnreadBadge: Color,
)

private val LightChatColors = ZappChatColors(
    sentBubble = LightSentBubble,
    onSentBubble = LightOnSentBubble,
    receivedBubble = LightReceivedBubble,
    onReceivedBubble = LightOnReceivedBubble,
    onlineIndicator = ZappEmerald,
    statusRingActive = ZappEmerald,
    unreadBadge = ZappEmerald,
    onUnreadBadge = Color.White,
)

private val DarkChatColors = ZappChatColors(
    sentBubble = DarkSentBubble,
    onSentBubble = DarkOnSentBubble,
    receivedBubble = DarkReceivedBubble,
    onReceivedBubble = DarkOnReceivedBubble,
    onlineIndicator = ZappEmeraldBright,
    statusRingActive = ZappEmeraldBright,
    unreadBadge = ZappEmeraldBright,
    onUnreadBadge = ZappDeepForest,
)

val LocalZappChatColors = staticCompositionLocalOf { LightChatColors }

private val ZappDarkColorScheme = darkColorScheme(
    primary = ZappEmeraldBright,
    onPrimary = ZappDeepForest,
    primaryContainer = Color(0xFF0A3B28),
    onPrimaryContainer = Color(0xFFA7F3D0),
    secondary = ZappTealBright,
    onSecondary = Color(0xFF05222E),
    secondaryContainer = Color(0xFF0C3B4D),
    onSecondaryContainer = Color(0xFFBAE6FD),
    tertiary = ZappAmber,
    onTertiary = Color(0xFF2B1B00),
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainer = DarkSurfaceContainer,
    outline = DarkOutline,
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
)

private val ZappLightColorScheme = lightColorScheme(
    primary = ZappEmerald,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD1FAE5),
    onPrimaryContainer = Color(0xFF022C22),
    secondary = ZappTeal,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCFFAFE),
    onSecondaryContainer = Color(0xFF083344),
    tertiary = ZappAmber,
    onTertiary = Color(0xFF2B1B00),
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainer = LightSurfaceContainer,
    outline = LightOutline,
    error = ZappCoral,
    onError = Color.White,
)

val ZappShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun ZappMessengerTheme(
    themeMode: String = "system",
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> ZappDarkColorScheme
        else -> ZappLightColorScheme
    }
    val chatColors = if (darkTheme) DarkChatColors else LightChatColors

    CompositionLocalProvider(LocalZappChatColors provides chatColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ZappTypography,
            shapes = ZappShapes,
            content = content,
        )
    }
}
