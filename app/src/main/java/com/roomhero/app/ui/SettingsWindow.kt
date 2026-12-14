package com.roomhero.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Switch
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.TextField
import com.pico.spatial.ui.platform.containers.WindowContainerScope
import com.roomhero.app.manager.ParticleDensity
import com.roomhero.app.manager.RoomBaselineManager
import com.roomhero.app.manager.RoomScanManager
import com.roomhero.app.manager.SettingsManager

/**
 * 设置面板窗口。
 *
 * 提供音效、粒子密度、游戏时长、性能 HUD 开关，以及重置所有数据。
 */
@Composable
fun WindowContainerScope.SettingsWindow(
    onClose: () -> Unit = {},
) {
    val settings by SettingsManager.settings.collectAsState()
    val showConfirmReset = remember { mutableStateOf(false) }

    PicoTheme {
        Column(
            modifier = Modifier
                .windowConstraints(minWidth = 560.dp, minHeight = 640.dp)
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(text = "设置", fontSize = 40.sp)

            // 音效开关
            SettingRow(label = "空间音效") {
                Switch(
                    checked = settings.soundEnabled,
                    onCheckedChange = { SettingsManager.setSoundEnabled(it) },
                )
            }

            // 性能 HUD 开关
            SettingRow(label = "性能 HUD") {
                Switch(
                    checked = settings.showPerfHud,
                    onCheckedChange = { SettingsManager.setShowPerfHud(it) },
                )
            }

            // Emulator 演示模式：降低负载，防止模拟器被杀
            SettingRow(label = "Emulator 演示模式") {
                Switch(
                    checked = settings.emulatorDemoMode,
                    onCheckedChange = { SettingsManager.setEmulatorDemoMode(it) },
                )
            }

            // 面板跟随视线开关
            SettingRow(label = "面板跟随视线") {
                Switch(
                    checked = settings.gazeFollowPanels,
                    onCheckedChange = { SettingsManager.setGazeFollowPanels(it) },
                )
            }

            // 粒子密度选择
            Text(text = "粒子密度", fontSize = 24.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ParticleDensity.entries.forEach { density ->
                    Button(
                        onClick = { SettingsManager.setParticleDensity(density) },
                        enabled = settings.particleDensity != density,
                    ) {
                        Text(text = density.label, fontSize = 20.sp)
                    }
                }
            }

            // Tripo API token：公开分发的构建不嵌入开发者密钥，由使用者在此自行填写
            Text(text = "Tripo API Token", fontSize = 24.sp)
            val tokenInput = remember { mutableStateOf(settings.tripoApiToken) }
            TextField(
                value = tokenInput.value,
                onValueChange = { tokenInput.value = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 72.dp),
                placeholder = { Text(text = "输入 tsk_ 开头的 token（可留空）", fontSize = 20.sp) },
                visualTransformation = PasswordVisualTransformation(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = { SettingsManager.setTripoApiToken(tokenInput.value) },
                    enabled = tokenInput.value.trim() != settings.tripoApiToken,
                ) {
                    Text(text = "保存 Token", fontSize = 20.sp)
                }
                Button(
                    onClick = {
                        tokenInput.value = ""
                        SettingsManager.setTripoApiToken("")
                    },
                    enabled = settings.tripoApiToken.isNotBlank(),
                ) {
                    Text(text = "清除", fontSize = 20.sp)
                }
            }

            // 重新扫描房间
            val showConfirmRescan = remember { mutableStateOf(false) }
            if (showConfirmRescan.value) {
                Text(text = "重新扫描会清除当前房间地图，下次进入模式时重新扫描。", fontSize = 22.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Button(onClick = {
                        RoomScanManager.clear()
                        RoomBaselineManager.clear()
                        showConfirmRescan.value = false
                    }) {
                        Text(text = "确认", fontSize = 22.sp)
                    }
                    Button(onClick = { showConfirmRescan.value = false }) {
                        Text(text = "取消", fontSize = 22.sp)
                    }
                }
            } else {
                Button(onClick = { showConfirmRescan.value = true }) {
                    Text(text = "重新扫描房间", fontSize = 24.sp)
                }
            }

            // 重置数据
            if (showConfirmReset.value) {
                Text(text = "确定要清空所有成就、布局和设置吗？", fontSize = 22.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Button(onClick = {
                        SettingsManager.resetAll()
                        showConfirmReset.value = false
                    }) {
                        Text(text = "确认重置", fontSize = 22.sp)
                    }
                    Button(onClick = { showConfirmReset.value = false }) {
                        Text(text = "取消", fontSize = 22.sp)
                    }
                }
            } else {
                Button(onClick = { showConfirmReset.value = true }) {
                    Text(text = "重置所有数据", fontSize = 24.sp)
                }
            }

            Button(onClick = onClose) {
                Text(text = "关闭", fontSize = 24.sp)
            }
        }
    }
}

@Composable
private fun SettingRow(
    label: String,
    control: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, fontSize = 24.sp)
        control()
    }
}
