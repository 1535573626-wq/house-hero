package com.roomhero.app.ui.system

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
 * 大厅用的大号模式卡片。
 *
 * 深空蓝灰玻璃底 + 渐变发光描边 + 模式名 + 今日完成计数。
 */
@Composable
fun ModeCard(
    title: String,
    subtitle: String,
    accentColor: Color,
    completedToday: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(28.dp)
    val brush = Brush.linearGradient(
        colors = listOf(
            accentColor.copy(alpha = 0.7f),
            accentColor.copy(alpha = 0.2f),
        ),
    )

    Box(
        modifier = modifier
            .clip(shape)
            .background(AppTheme.surfaceGlass)
            .border(
                width = 2.dp,
                brush = brush,
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                fontSize = 36.sp,
                color = AppTheme.textPrimary,
            )
            Text(
                text = subtitle,
                fontSize = 18.sp,
                color = AppTheme.textSecondary,
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(accentColor.copy(alpha = 0.15f))
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
                Text(
                    text = "今日完成 $completedToday",
                    fontSize = 16.sp,
                    color = accentColor,
                )
            }
        }
    }
}
