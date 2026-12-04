package com.roomhero.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.platform.containers.WindowContainerScope
import com.roomhero.app.manager.ChallengeManager
import com.roomhero.app.manager.ChallengeProgress

/**
 * 每日挑战 / 任务窗口。
 *
 * 显示今日 5 个挑战目标及当前进度，完成后显示 ✅。
 */
@Composable
fun WindowContainerScope.DailyChallengesWindow(
    onClose: () -> Unit = {},
) {
    val progress by ChallengeManager.progress.collectAsState()
    val completedCount = progress.count { it.isCompleted }

    PicoTheme {
        Column(
            modifier = Modifier
                .windowConstraints(minWidth = 560.dp, minHeight = 600.dp)
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(text = "每日挑战", fontSize = 40.sp)
            Text(
                text = "已完成 $completedCount / ${progress.size}",
                fontSize = 24.sp,
            )

            progress.forEach { item ->
                ChallengeItemRow(item)
            }

            Button(onClick = onClose) {
                Text(text = "关闭", fontSize = 24.sp)
            }
        }
    }
}

@Composable
private fun ChallengeItemRow(item: ChallengeProgress) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${if (item.isCompleted) "✅" else "⬜"} ${item.type.title}",
                fontSize = 24.sp,
            )
            Text(
                text = item.type.description,
                fontSize = 18.sp,
            )
        }
        Text(
            text = "${item.current}/${item.type.target}",
            fontSize = 24.sp,
        )
    }
}
