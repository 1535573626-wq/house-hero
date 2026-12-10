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
 * 统一设计系统颜色。
 *
 * 新版视觉：深空蓝灰底 + 青色发光描边 + 暖橙点缀。
 * 三种模式仅在点缀色上区分，整体保持统一科幻 MR 风格。
 */
object AppTheme {
    // 背景
    val surfaceDeep = Color(0xFF0B1218)       // 最深层背景
    val surfaceGlass = Color(0xCC162029)      // 毛玻璃面板（80% 不透明）
    val surfaceGlassLight = Color(0xE61E2D38) // 稍亮玻璃

    // 发光与描边
    val glowCyan = Color(0xFF2EC4B6)
    val glowCyanDim = Color(0x662EC4B6)
    val accentOrange = Color(0xFFFF8C42)
    val accentOrangeDim = Color(0x66FF8C42)

    // 文字
    val textPrimary = Color(0xFFFFFFFF)
    val textSecondary = Color(0xB3FFFFFF)
    val textMuted = Color(0x66FFFFFF)

    // 模式点缀色（用于进度、工具卡、模式卡高亮）
    val cleanPrimary = accentOrange
    val cleanSecondary = Color(0xFFFFB088)

    val organizePrimary = glowCyan
    val organizeSecondary = Color(0xFF7EDDD4)

    val furniturePrimary = Color(0xFF59C36A)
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

    fun glowFor(mode: AppMode): Color = primaryFor(mode).copy(alpha = 0.35f)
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
