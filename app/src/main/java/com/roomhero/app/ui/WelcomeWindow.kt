package com.roomhero.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.platform.containers.WindowContainerScope
import com.roomhero.app.manager.ProfileManager
import com.roomhero.app.manager.WelcomeController
import com.roomhero.app.viewmodel.AppMode
import java.util.concurrent.TimeUnit

/**
 * Welcome Space — 游戏开始前的欢迎/大厅窗口。
 *
 * 展示应用标题、三种模式卡片、健身档案速览，用户选择后进入对应游戏舞台。
 */
@Composable
fun WindowContainerScope.WelcomeWindow() {
    val profile by ProfileManager.profile.collectAsState()

    PicoTheme {
        Column(
            modifier = Modifier
                .windowConstraints(minWidth = 880.dp, minHeight = 640.dp)
                .padding(40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(text = "🏠 House Hero", fontSize = 56.sp)
            Text(
                text = "把无聊家务变成 MR 游戏",
                fontSize = 28.sp,
            )

            // 健身档案速览卡片
            ProfileQuickStats(profile)

            Text(
                text = "选择一种模式，开始今天的房间冒险",
                fontSize = 22.sp,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                ModeCard(
                    emoji = "🧹",
                    title = "清洁模式",
                    subtitle = "多区域 + 多污渍，吸/擦全屋",
                    color = AppTheme.cleanPrimary,
                    onClick = { WelcomeController.selectMode(AppMode.Clean) },
                )
                ModeCard(
                    emoji = "📦",
                    title = "整理模式",
                    subtitle = "扫描基线，找回乱放物品",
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
private fun ProfileQuickStats(profile: com.roomhero.app.manager.ProfileSnapshot) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.padding(vertical = 8.dp),
    ) {
        QuickStatCard(
            label = "累计卡路里",
            value = "${String.format("%.1f", profile.totalCalories)}",
            unit = "kcal",
            color = AppTheme.cleanPrimary,
        )
        QuickStatCard(
            label = "累计经验",
            value = "${profile.totalXp}",
            unit = "XP",
            color = AppTheme.organizePrimary,
        )
        QuickStatCard(
            label = "总运动时长",
            value = formatMinutes(profile.totalActiveSeconds),
            unit = "分钟",
            color = AppTheme.furniturePrimary,
        )
        QuickStatCard(
            label = "锻炼次数",
            value = "${profile.totalSessions}",
            unit = "次",
            color = AppTheme.neutral,
        )
    }
}

@Composable
private fun QuickStatCard(
    label: String,
    value: String,
    unit: String,
    color: Color,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(text = value, fontSize = 32.sp, color = color)
        Text(text = unit, fontSize = 16.sp)
        Text(text = label, fontSize = 16.sp)
    }
}

@Composable
private fun ModeCard(
    emoji: String,
    title: String,
    subtitle: String,
    color: Color,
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

private fun formatMinutes(seconds: Int): String {
    return TimeUnit.SECONDS.toMinutes(seconds.toLong()).toString()
}
