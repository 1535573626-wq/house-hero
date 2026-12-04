package com.roomhero.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.platform.containers.WindowContainerScope
import com.roomhero.app.manager.WelcomeController
import com.roomhero.app.viewmodel.AppMode

/**
 * Welcome Space — 游戏开始前的欢迎/大厅窗口。
 *
 * 展示应用标题、三种模式卡片，用户选择后进入对应游戏舞台。
 */
@Composable
fun WindowContainerScope.WelcomeWindow() {
    PicoTheme {
        Column(
            modifier = Modifier
                .windowConstraints(minWidth = 800.dp, minHeight = 560.dp)
                .padding(40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Text(text = "🏠 House Hero", fontSize = 56.sp)
            Text(
                text = "把无聊家务变成 MR 游戏",
                fontSize = 28.sp,
            )
            Text(
                text = "选择一种模式，开始今天的房间冒险",
                fontSize = 22.sp,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                ModeCard(
                    emoji = "🧹",
                    title = "清洁模式",
                    subtitle = "吸走地面的派对彩带",
                    color = AppTheme.cleanPrimary,
                    onClick = { WelcomeController.selectMode(AppMode.Clean) },
                )
                ModeCard(
                    emoji = "📦",
                    title = "整理模式",
                    subtitle = "把物品拖入收纳虚线框",
                    color = AppTheme.organizePrimary,
                    onClick = { WelcomeController.selectMode(AppMode.Organize) },
                )
                ModeCard(
                    emoji = "🛋️",
                    title = "摆家具",
                    subtitle = "在 MR 里试摆新布局",
                    color = AppTheme.furniturePrimary,
                    onClick = { WelcomeController.selectMode(AppMode.Furniture) },
                )
            }
        }
    }
}

@Composable
private fun ModeCard(
    emoji: String,
    title: String,
    subtitle: String,
    color: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Button(onClick = onClick) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(12.dp),
            ) {
                Text(text = emoji, fontSize = 48.sp)
                Text(text = title, fontSize = 26.sp, color = color)
                Text(text = subtitle, fontSize = 18.sp)
            }
        }
    }
}
