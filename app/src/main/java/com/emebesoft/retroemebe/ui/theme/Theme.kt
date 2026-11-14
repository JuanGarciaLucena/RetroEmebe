package com.emebesoft.retroemebe.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun RetroEmebeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFFD9FC8F),
            onPrimary = Color(0xFF152009),
            secondary = Color(0xFF97A9C9),
            background = Color(0xFF090D16),
            onBackground = Color(0xFFF3F5FA),
            surface = Color(0xFF171E2E),
            onSurface = Color(0xFFF3F5FA),
            onSurfaceVariant = Color(0xFFACB9D0),
            error = Color(0xFFFFABAE),
        ),
        typography = Typography,
        content = content,
    )
}
