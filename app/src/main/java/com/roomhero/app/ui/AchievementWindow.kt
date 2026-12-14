package com.roomhero.app.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.roomhero.app.manager.Achievement
import com.roomhero.app.manager.AchievementManager

/**
 * 成就面板窗口。
 *
 * 以独立 [WindowContainer] 显示，列出所有成就及解锁状态。
 */
@Composable
fun WindowContainerScope.AchievementWindow(
    onClose: () -> Unit = {},
) {
    val unlockedAchievements = AchievementManager.allAchievements()
        .filter { it.second }
        .map { it.first }

    PicoTheme {
        Column(
            modifier = Modifier
                .windowConstraints(
                    minWidth = 560.dp, minHeight = 640.dp,
                    maxWidth = 560.dp, maxHeight = 720.dp,
                )
                .padding(32.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(text = "成就", fontSize = 40.sp)

            Text(
                text = "已解锁 ${unlockedAchievements.size} 个",
                fontSize = 24.sp,
            )

            if (unlockedAchievements.isEmpty()) {
                Text(
                    text = "完成一局清洁或整理即可解锁成就",
                    fontSize = 20.sp,
                )
            } else {
                unlockedAchievements.forEach { achievement ->
                    AchievementRow(achievement)
                }
            }

            Button(onClick = onClose) {
                Text(text = "关闭", fontSize = 24.sp)
            }
        }
    }
}

@Composable
private fun AchievementRow(
    achievement: Achievement,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = achievement.title,
                fontSize = 24.sp,
            )
            Text(
                text = achievement.description,
                fontSize = 18.sp,
            )
        }
    }
}
