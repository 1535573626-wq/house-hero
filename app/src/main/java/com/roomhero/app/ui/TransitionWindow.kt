package com.roomhero.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.pico.spatial.ui.platform.containers.WindowContainerScope
import com.roomhero.app.manager.WelcomeController
import com.roomhero.app.viewmodel.AppMode
import com.roomhero.app.viewmodel.GameStateManager
import kotlinx.coroutines.delay

/**
 * 模式切换过渡画面。
 *
 * 当用户在 Welcome Space 或 HUD 中切换清洁/整理/摆家具模式时，
 * 短暂显示一个居中全屏的过渡卡片，展示模式名称与主题色，
 * 减少场景切换的跳跃感，提升整体视觉连贯性。
 */
@Composable
fun WindowContainerScope.TransitionWindow() {
    val gameState by GameStateManager.gameState.collectAsState()
    val mode = gameState.mode
    val navigator = LocalSpatialNavigator.current
    var visible by remember { mutableStateOf(true) }

    LaunchedEffect(mode) {
        delay(600)
        visible = false
        delay(250)
        navigator.closeWindowContainer("Transition")
    }

    val themeColor = AppTheme.primaryFor(mode)
    val (emoji, label) = when (mode) {
        AppMode.Clean -> "🧹" to "清洁模式"
        AppMode.Organize -> "📦" to "整理模式"
        AppMode.Furniture -> "🛋️" to "摆家具模式"
    }

    PicoTheme {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn() + scaleIn(initialScale = 0.85f),
            exit = fadeOut() + scaleOut(targetScale = 1.1f),
        ) {
            Column(
                modifier = Modifier
                    .windowConstraints(minWidth = 520.dp, minHeight = 360.dp)
                    .padding(48.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
            ) {
                Text(
                    text = emoji,
                    fontSize = 96.sp,
                )
                Text(
                    text = label,
                    fontSize = 48.sp,
                    color = themeColor,
                )
                Text(
                    text = "准备中…",
                    fontSize = 28.sp,
                    color = AppTheme.neutral,
                )
            }
        }
    }
}
