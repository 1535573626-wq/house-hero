package com.roomhero.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonColors
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.platform.containers.WindowContainerScope
import com.pico.spatial.ui.platform.containers.openWindowContainer
import com.roomhero.app.manager.CleaningTaskManager
import com.roomhero.app.manager.ProfileManager
import com.roomhero.app.manager.RoomBaselineManager
import com.roomhero.app.manager.WelcomeController
import com.roomhero.app.model.CleaningZone
import com.roomhero.app.model.StainType
import com.roomhero.app.viewmodel.AppMode
import com.roomhero.app.viewmodel.GameStateManager
import java.util.concurrent.TimeUnit

/**
 * Welcome Space — 游戏大厅 / 模式选择窗口。
 *
 * 布局：左侧为设置/帮助入口，中间为模式选择或对应配置面板，右侧为个人主页入口。
 * 整体居中、简洁，不使用 emoji。
 */
@Composable
fun WindowContainerScope.WelcomeWindow() {
    val profile by ProfileManager.profile.collectAsState()
    val context = LocalContext.current
    val selectedMode = remember { mutableStateOf<AppMode?>(null) }

    PicoTheme {
        Row(
            modifier = Modifier
                .windowConstraints(minWidth = 1080.dp, minHeight = 640.dp)
                .fillMaxSize()
                .padding(32.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 左侧：设置、帮助
            SideBar {
                SmallRoundButton(
                    label = "设置",
                    onClick = { context.openWindowContainer("Settings") },
                )
                SmallRoundButton(
                    label = "帮助",
                    onClick = { context.openWindowContainer("Help") },
                )
            }

            // 中间：模式选择或配置面板
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
                modifier = Modifier.weight(1f),
            ) {
                HeaderTitle(
                    title = "House Hero",
                    subtitle = "把家务变成 MR 游戏",
                )

                when (val mode = selectedMode.value) {
                    null -> ModeSelectionGrid(onSelectMode = { selectedMode.value = it })
                    AppMode.Clean -> CleanConfigPanel(
                        onBack = { selectedMode.value = null },
                        onStart = { config, totalTargets ->
                            GameStateManager.prepareCleanMode(config, totalTargets)
                            WelcomeController.selectMode(AppMode.Clean)
                        },
                    )
                    AppMode.Organize -> OrganizeConfigPanel(
                        onBack = { selectedMode.value = null },
                        onStart = { totalTargets, baselineItemCount ->
                            GameStateManager.prepareOrganizeMode(totalTargets, baselineItemCount)
                            WelcomeController.selectMode(AppMode.Organize)
                        },
                    )
                    AppMode.Furniture -> FurnitureConfigPanel(
                        onBack = { selectedMode.value = null },
                        onStart = {
                            GameStateManager.prepareFurnitureMode()
                            WelcomeController.selectMode(AppMode.Furniture)
                        },
                    )
                }
            }

            // 右侧：个人主页
            SideBar {
                ProfileCube(
                    totalCalories = profile.totalCalories,
                    totalXp = profile.totalXp,
                    totalActiveSeconds = profile.totalActiveSeconds,
                    onClick = { context.openWindowContainer("Profile") },
                )
            }
        }
    }
}

@Composable
private fun SideBar(content: @Composable ColumnScope.() -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        modifier = Modifier
            .width(160.dp)
            .fillMaxHeight(),
        content = content,
    )
}

@Composable
private fun HeaderTitle(title: String, subtitle: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = title,
            fontSize = 56.sp,
            color = Color.White,
        )
        Text(
            text = subtitle,
            fontSize = 22.sp,
            color = Color.White.copy(alpha = 0.7f),
        )
    }
}

@Composable
private fun ModeSelectionGrid(onSelectMode: (AppMode) -> Unit) {
    Text(
        text = "选择模式",
        fontSize = 20.sp,
        color = Color.White.copy(alpha = 0.6f),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        ModeCard(
            title = "清洁",
            subtitle = "吸尘 / 洗地 / 擦玻璃",
            color = AppTheme.cleanPrimary,
            onClick = { onSelectMode(AppMode.Clean) },
        )
        ModeCard(
            title = "整理",
            subtitle = "找回乱放物品的位置",
            color = AppTheme.organizePrimary,
            onClick = { onSelectMode(AppMode.Organize) },
        )
        ModeCard(
            title = "摆家具",
            subtitle = "MR 试摆布局",
            color = AppTheme.furniturePrimary,
            onClick = { onSelectMode(AppMode.Furniture) },
        )
    }
}

@Composable
private fun ModeCard(
    title: String,
    subtitle: String,
    color: Color,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White),
        size = ButtonDefaults.Regular,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .width(180.dp)
                .padding(horizontal = 16.dp, vertical = 18.dp),
        ) {
            Text(text = title, fontSize = 30.sp, color = Color.White)
            Text(
                text = subtitle,
                fontSize = 15.sp,
                color = Color.White.copy(alpha = 0.85f),
            )
        }
    }
}

@Composable
private fun SmallRoundButton(label: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.White.copy(alpha = 0.12f),
            contentColor = Color.White,
        ),
        size = ButtonDefaults.Small,
    ) {
        Text(text = label, fontSize = 20.sp)
    }
}

@Composable
private fun ProfileCube(
    totalCalories: Float,
    totalXp: Int,
    totalActiveSeconds: Int,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = AppTheme.cleanPrimary.copy(alpha = 0.9f),
            contentColor = Color.White,
        ),
        size = ButtonDefaults.Regular,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(16.dp),
        ) {
            Text(text = "个人主页", fontSize = 22.sp, color = Color.White)
            Text(
                text = "${String.format("%.1f", totalCalories)} kcal",
                fontSize = 18.sp,
                color = Color.White.copy(alpha = 0.9f),
            )
            Text(
                text = "$totalXp XP",
                fontSize = 18.sp,
                color = Color.White.copy(alpha = 0.9f),
            )
            Text(
                text = "${formatMinutes(totalActiveSeconds)} 分钟",
                fontSize = 18.sp,
                color = Color.White.copy(alpha = 0.9f),
            )
        }
    }
}

@Composable
private fun CleanConfigPanel(
    onBack: () -> Unit,
    onStart: (com.roomhero.app.model.CleaningConfig, Int) -> Unit,
) {
    val selectedZones by CleaningTaskManager.selectedZones.collectAsState()
    val config by CleaningTaskManager.config.collectAsState()

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(text = "选择要清洁的区域和污渍", fontSize = 26.sp, color = Color.White)

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CleaningZone.entries.chunked(2).forEach { rowZones ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    rowZones.forEach { zone ->
                        val isSelected = zone in selectedZones
                        val stain = CleaningTaskManager.stainForZone(zone)
                        val tool = stain.requiredTool
                        val bgColor = if (isSelected) AppTheme.cleanPrimary else Color.White.copy(alpha = 0.10f)
                        Button(
                            onClick = { CleaningTaskManager.toggleZone(zone) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = bgColor,
                                contentColor = Color.White,
                            ),
                            size = ButtonDefaults.Small,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "${if (isSelected) "[已选] " else ""}${zone.label}",
                                    fontSize = 20.sp,
                                )
                                if (isSelected) {
                                    Text(
                                        text = "${stain.label} / ${tool.label}",
                                        fontSize = 14.sp,
                                        color = Color.White.copy(alpha = 0.8f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (selectedZones.isNotEmpty()) {
            Text(text = "为每个区域选择污渍", fontSize = 20.sp, color = Color.White.copy(alpha = 0.8f))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                selectedZones.chunked(2).forEach { rowZones ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        rowZones.forEach { zone ->
                            val currentStain = CleaningTaskManager.stainForZone(zone)
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(text = zone.label, fontSize = 18.sp, color = Color.White.copy(alpha = 0.7f))
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    StainType.entries.forEach { stain ->
                                        val isSelected = currentStain == stain
                                        val bg = if (isSelected) AppTheme.cleanSecondary else Color.White.copy(alpha = 0.08f)
                                        Button(
                                            onClick = { CleaningTaskManager.setZoneStain(zone, stain) },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = bg,
                                                contentColor = Color.White,
                                            ),
                                            size = ButtonDefaults.Min,
                                        ) {
                                            Text(
                                                text = if (isSelected) "[${stain.label}]" else stain.label,
                                                fontSize = 16.sp,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            SmallRoundButton(label = "返回", onClick = onBack)
            Button(
                onClick = { onStart(config, config.totalTargets) },
                enabled = !config.isEmpty,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppTheme.cleanPrimary,
                    contentColor = Color.White,
                ),
                size = ButtonDefaults.Regular,
            ) {
                Text(
                    text = if (config.isEmpty) "请先选择区域" else "开始清洁（${config.totalTargets} 处）",
                    fontSize = 22.sp,
                )
            }
        }
    }
}

@Composable
private fun OrganizeConfigPanel(
    onBack: () -> Unit,
    onStart: (Int, Int) -> Unit,
) {
    val hasBaseline = RoomBaselineManager.hasBaseline()
    val baseline = if (hasBaseline) RoomBaselineManager.loadBaseline() else null
    val itemCount = baseline?.items?.size ?: 0

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(text = "整理模式", fontSize = 28.sp, color = AppTheme.organizePrimary)

        if (hasBaseline) {
            Text(
                text = "已记录整洁基线（共 $itemCount 件物品）",
                fontSize = 22.sp,
                color = Color.White,
            )
            Text(
                text = "开始后会自动对比当前房间，找出乱放物品。",
                fontSize = 18.sp,
                color = Color.White.copy(alpha = 0.7f),
            )
        } else {
            Text(
                text = "首次使用整理模式",
                fontSize = 22.sp,
                color = Color.White,
            )
            Text(
                text = "请先整理房间到满意状态，再扫描作为后续对比的整洁基线。",
                fontSize = 18.sp,
                color = Color.White.copy(alpha = 0.7f),
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            SmallRoundButton(label = "返回", onClick = onBack)
            Button(
                onClick = {
                    if (!hasBaseline) {
                        RoomBaselineManager.scanAndSaveBaseline()
                    }
                    val count = RoomBaselineManager.loadBaseline()?.items?.size ?: 0
                    val targets = RoomBaselineManager.detectMisplacedItems().size
                    onStart(targets, count)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppTheme.organizePrimary,
                    contentColor = Color.White,
                ),
                size = ButtonDefaults.Regular,
            ) {
                Text(
                    text = if (hasBaseline) "开始整理" else "扫描基线并开始",
                    fontSize = 24.sp,
                )
            }
        }
    }
}

@Composable
private fun FurnitureConfigPanel(
    onBack: () -> Unit,
    onStart: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(text = "摆家具模式", fontSize = 28.sp, color = AppTheme.furniturePrimary)
        Text(
            text = "在 MR 中自由摆放家具模型，预览新布局。",
            fontSize = 20.sp,
            color = Color.White.copy(alpha = 0.7f),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            SmallRoundButton(label = "返回", onClick = onBack)
            Button(
                onClick = onStart,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppTheme.furniturePrimary,
                    contentColor = Color.White,
                ),
                size = ButtonDefaults.Regular,
            ) {
                Text(text = "开始摆放", fontSize = 24.sp)
            }
        }
    }
}

private fun formatMinutes(seconds: Int): String {
    return TimeUnit.SECONDS.toMinutes(seconds.toLong()).toString()
}
