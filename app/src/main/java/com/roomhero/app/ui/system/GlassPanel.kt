package com.roomhero.app.ui.system

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.roomhero.app.ui.AppTheme

/**
 * 统一毛玻璃面板。
 *
 * 深空蓝灰底 + 青色发光描边，支持高亮状态（暖橙）。
 */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    glowColor: Color = if (highlighted) AppTheme.accentOrange else AppTheme.glowCyan,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(AppTheme.surfaceGlass)
            .border(
                width = 2.dp,
                color = glowColor.copy(alpha = 0.6f),
                shape = shape,
            ),
        content = content,
    )
}
