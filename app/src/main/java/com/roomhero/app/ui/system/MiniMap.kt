package com.roomhero.app.ui.system

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.roomhero.app.ui.AppTheme

/**
 * 圆形房间小地图。
 *
 * 显示真实扫描出的房间点云与轮廓、当前朝向（三角形）以及目标点。
 * 数据由 [MiniMapManager] 提供；无扫描数据时显示占位网格。
 */
@Composable
fun MiniMap(
    modifier: Modifier = Modifier,
    roomOutline: List<Offset> = emptyList(),
    scanPoints: List<Offset> = emptyList(),
    targets: List<MapTarget> = emptyList(),
    headingDegrees: Float = 0f,
    glowColor: Color = AppTheme.glowCyan,
) {
    Box(
        modifier = modifier
            .size(140.dp)
            .clip(CircleShape)
            .drawBehind {
                drawCircle(color = AppTheme.surfaceGlass.copy(alpha = 0.7f))
                drawCircle(
                    color = glowColor.copy(alpha = 0.6f),
                    style = Stroke(width = 3.dp.toPx()),
                )
                drawCircle(
                    color = glowColor.copy(alpha = 0.15f),
                    radius = size.minDimension * 0.42f,
                    style = Stroke(width = 1.dp.toPx()),
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(140.dp)) {
            val center = Offset(size.width / 2, size.height / 2)
            val scale = size.minDimension * 0.35f

            // 真实扫描点云
            if (scanPoints.isNotEmpty()) {
                scanPoints.forEach { point ->
                    drawCircle(
                        color = glowColor.copy(alpha = 0.35f),
                        radius = 1.6.dp.toPx(),
                        center = Offset(
                            center.x + point.x * scale,
                            center.y + point.y * scale,
                        ),
                    )
                }
            }

            // 房间轮廓
            if (roomOutline.size >= 3) {
                val path = Path().apply {
                    val first = roomOutline.first()
                    moveTo(center.x + first.x * scale, center.y + first.y * scale)
                    roomOutline.drop(1).forEach {
                        lineTo(center.x + it.x * scale, center.y + it.y * scale)
                    }
                    close()
                }
                drawPath(
                    path = path,
                    color = glowColor.copy(alpha = 0.75f),
                    style = Stroke(width = 2.dp.toPx()),
                )
            } else if (scanPoints.isEmpty()) {
                // 占位网格
                drawCircle(
                    color = AppTheme.textSecondary.copy(alpha = 0.12f),
                    radius = scale,
                    style = Stroke(width = 1.dp.toPx()),
                )
                drawLine(
                    color = AppTheme.textSecondary.copy(alpha = 0.10f),
                    start = Offset(center.x - scale, center.y),
                    end = Offset(center.x + scale, center.y),
                    strokeWidth = 1.dp.toPx(),
                )
                drawLine(
                    color = AppTheme.textSecondary.copy(alpha = 0.10f),
                    start = Offset(center.x, center.y - scale),
                    end = Offset(center.x, center.y + scale),
                    strokeWidth = 1.dp.toPx(),
                )
            }

            // 目标点
            targets.forEach { target ->
                drawCircle(
                    color = target.color,
                    radius = 5.dp.toPx(),
                    center = Offset(
                        center.x + target.x * scale,
                        center.y + target.y * scale,
                    ),
                )
            }

            // 当前朝向箭头
            val headingRad = Math.toRadians((headingDegrees - 90).toDouble())
            val arrowLen = scale * 0.55f
            val arrowX = center.x + kotlin.math.cos(headingRad).toFloat() * arrowLen
            val arrowY = center.y + kotlin.math.sin(headingRad).toFloat() * arrowLen
            drawLine(
                color = AppTheme.textPrimary,
                start = center,
                end = Offset(arrowX, arrowY),
                strokeWidth = 2.dp.toPx(),
            )
            drawCircle(
                color = AppTheme.textPrimary,
                radius = 4.dp.toPx(),
                center = center,
            )
        }
    }
}

/**
 * 小地图目标点。
 */
data class MapTarget(
    val x: Float,
    val y: Float,
    val color: Color = AppTheme.accentOrange,
)
