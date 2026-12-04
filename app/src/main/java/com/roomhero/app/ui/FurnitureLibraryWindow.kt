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
import com.roomhero.app.manager.FurnitureManager
import com.roomhero.app.manager.FurnitureType

/**
 * 家具库 / 物品栏窗口。
 *
 * 在自由整理模式中，用户可从这里选择程序化家具模型，
 * 生成到当前 HMD 光标前方地面上，然后拖动试摆。
 */
@Composable
fun WindowContainerScope.FurnitureLibraryWindow(
    onClose: () -> Unit = {},
) {
    PicoTheme {
        Column(
            modifier = Modifier
                .windowConstraints(minWidth = 640.dp, minHeight = 560.dp)
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(text = "家具库", fontSize = 40.sp)
            Text(
                text = "选择模型生成到光标前方，抓起后可拖动试摆",
                fontSize = 20.sp,
            )

            FurnitureType.entries.chunked(2).forEach { rowTypes ->
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    rowTypes.forEach { type ->
                        Button(
                            onClick = { FurnitureManager.spawnProceduralFurniture(type) },
                        ) {
                            Text(text = type.label, fontSize = 22.sp)
                        }
                    }
                }
            }

            Button(onClick = { FurnitureManager.clearProceduralFurniture() }) {
                Text(text = "清空程序化家具", fontSize = 22.sp)
            }

            Button(onClick = onClose) {
                Text(text = "关闭", fontSize = 24.sp)
            }
        }
    }
}
