package com.kronoidz.shh.ui.theme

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

private val ShhDarkColorScheme =
        darkColorScheme(
                primary = Color(0xFF7DD3FC),
                onPrimary = Color(0xFF003547),
                primaryContainer = Color(0xFF004D66),
                onPrimaryContainer = Color(0xFFC4E7FF),
                secondary = Color(0xFFA7F3D0),
                onSecondary = Color(0xFF003828),
                secondaryContainer = Color(0xFF065F46),
                onSecondaryContainer = Color(0xFFC6F6D5),
                background = Color(0xFF0B0F14),
                onBackground = Color(0xFFE6EDF3),
                surface = Color(0xFF11171F),
                onSurface = Color(0xFFE6EDF3),
                surfaceVariant = Color(0xFF1B2430),
                onSurfaceVariant = Color(0xFF9FB0C2),
                outline = Color(0xFF334155),
                error = Color(0xFFFCA5A5),
                onError = Color(0xFF450A0A),
        )

private val ShhLightColorScheme =
        lightColorScheme(
                primary = Color(0xFF0369A1),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFE0F2FE),
                onPrimaryContainer = Color(0xFF0C4A6E),
                secondary = Color(0xFF047857),
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFD1FAE5),
                onSecondaryContainer = Color(0xFF064E3B),
                background = Color(0xFFF8FAFC),
                onBackground = Color(0xFF0F172A),
                surface = Color.White,
                onSurface = Color(0xFF0F172A),
                surfaceVariant = Color(0xFFF1F5F9),
                onSurfaceVariant = Color(0xFF475569),
                outline = Color(0xFFCBD5E1),
        )

@Composable
fun ShhTheme(
        darkTheme: Boolean = isSystemInDarkTheme(),
        dynamicColor: Boolean = true,
        content: @Composable () -> Unit,
) {
    val colorScheme =
            when {
                dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                    val context = LocalContext.current
                    if (darkTheme) dynamicDarkColorScheme(context)
                    else dynamicLightColorScheme(context)
                }
                darkTheme -> ShhDarkColorScheme
                else -> ShhLightColorScheme
            }

    MaterialTheme(
            colorScheme = colorScheme,
            content = content,
    )
}
