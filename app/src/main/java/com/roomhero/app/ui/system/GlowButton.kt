package com.roomhero.app.ui.system

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Text
import com.roomhero.app.ui.AppTheme

/**
 * 发光描边按钮。
 *
 * 用于配置面板、返回、开始等交互，替代原生 Button 的矩形外观。
 */
@Composable
fun GlowButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accentColor: Color = AppTheme.glowCyan,
    filled: Boolean = false,
) {
    val shape = RoundedCornerShape(20.dp)
    val brush = Brush.linearGradient(
        colors = if (enabled) {
            listOf(accentColor.copy(alpha = 0.8f), accentColor.copy(alpha = 0.25f))
        } else {
            listOf(AppTheme.textMuted.copy(alpha = 0.3f), AppTheme.textMuted.copy(alpha = 0.1f))
        },
    )

    Box(
        modifier = modifier
            .clip(shape)
            .background(
                if (filled && enabled) accentColor.copy(alpha = 0.2f) else AppTheme.surfaceGlass.copy(alpha = 0.5f),
            )
            .border(
                width = 2.dp,
                brush = brush,
                shape = shape,
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 20.sp,
            color = if (enabled) AppTheme.textPrimary else AppTheme.textMuted,
        )
    }
}
