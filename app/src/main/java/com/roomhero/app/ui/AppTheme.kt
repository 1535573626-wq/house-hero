package com.roomhero.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import com.roomhero.app.viewmodel.AppMode

/**
 * 应用级颜色 token。
 *
 * 不修改 SpatialUI 系统 [PicoTheme]，只在内容层使用自定义语义颜色。
 */
object AppTheme {
    val cleanPrimary = Color(0xFFFF8C42) // 暖橙
    val cleanSecondary = Color(0xFFFFB088)

    val organizePrimary = Color(0xFF2EC4B6) // 青蓝
    val organizeSecondary = Color(0xFF7EDDD4)

    val furniturePrimary = Color(0xFF59C36A) // 自然绿
    val furnitureSecondary = Color(0xFF9DE0A8)

    val neutral = Color(0xFFE0E0E0)
    val warning = Color(0xFFFF5252)

    fun primaryFor(mode: AppMode): Color = when (mode) {
        AppMode.Clean -> cleanPrimary
        AppMode.Organize -> organizePrimary
        AppMode.Furniture -> furniturePrimary
    }

    fun secondaryFor(mode: AppMode): Color = when (mode) {
        AppMode.Clean -> cleanSecondary
        AppMode.Organize -> organizeSecondary
        AppMode.Furniture -> furnitureSecondary
    }
}

/**
 * 模式切换时的缩放进入动画包装。
 */
@Composable
fun ModeAnimatedContent(
    visible: Boolean,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + scaleIn(initialScale = 0.92f),
        exit = fadeOut() + scaleOut(targetScale = 0.92f),
    ) {
        content()
    }
}

/**
 * 成就/提示弹出时的脉冲缩放动画。
 */
@Composable
fun pulseScale(target: Float): Float {
    val scale by animateFloatAsState(
        targetValue = target,
        label = "pulseScale",
    )
    return scale
}
