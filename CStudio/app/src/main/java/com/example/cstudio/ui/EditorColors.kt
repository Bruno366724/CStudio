package com.example.cstudio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

internal object EditorColors {
    val background = Color(0xD9616161)
    val panelHeader = Color(0xD95A5A5A)
    val button = Color(0xFF3A3A3A)
    val border = Color.Black
    val accent = Color(0xFFFFBC1F)
    val content = Color.White

    val colorScheme = darkColorScheme(
        primary = accent,
        onPrimary = Color.Black,
        secondary = button,
        onSecondary = content,
        tertiary = accent,
        background = background,
        onBackground = content,
        surface = background,
        onSurface = content,
        surfaceVariant = button,
        onSurfaceVariant = content,
        outline = border,
        primaryContainer = button,
        onPrimaryContainer = content,
        secondaryContainer = button,
        onSecondaryContainer = content
    )
}

@Composable
internal fun EditorTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    TextButton(
        onClick = onClick,
        modifier = modifier
            .background(EditorColors.button)
            .border(1.dp, EditorColors.border),
        enabled = enabled,
        colors = ButtonDefaults.textButtonColors(contentColor = EditorColors.content),
        content = content
    )
}
