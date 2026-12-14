package com.roomhero.app.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.pico.spatial.ui.platform.containers.WindowContainerScope
import com.pico.spatial.ui.platform.containers.openWindowContainer
import com.roomhero.app.manager.AppFlowController
import com.roomhero.app.manager.ChallengeManager
import com.roomhero.app.manager.CharacterManager
import com.roomhero.app.manager.CleaningTaskManager
import com.roomhero.app.manager.MiniMapManager
import com.roomhero.app.manager.ProfileManager
import com.roomhero.app.manager.RoomBaselineManager
import com.roomhero.app.model.CleaningZone
import com.roomhero.app.model.PlayMode
import com.roomhero.app.model.StainType
import com.roomhero.app.ui.system.ConfirmDialog
import com.roomhero.app.ui.system.GlassPanel
import com.roomhero.app.ui.system.GlowButton
import com.roomhero.app.ui.system.MiniMap
import com.roomhero.app.ui.system.ModeCard
import com.roomhero.app.ui.system.StatusBar
import com.roomhero.app.viewmodel.AppMode
import com.roomhero.app.viewmodel.GameStateManager
import java.util.concurrent.TimeUnit

/**
 * Welcome Space — 游戏大厅 / 模式选择窗口。
 *
 * 匹配新版概念图：状态栏 + 今日目标环 + 三张大模式卡 + 右侧小地图。
 */
@Composable
fun WindowContainerScope.WelcomeWindow() {
    val profile by ProfileManager.profile.collectAsState()
    val challenges by ChallengeManager.progress.collectAsState()
    val activeCharacter by CharacterManager.activeCharacter.collectAsState()
    val context = LocalContext.current
    val navigator = LocalSpatialNavigator.current
    val selectedMode = remember { mutableStateOf<AppMode?>(null) }
    val showBackConfirm = remember { mutableStateOf(false) }
    val showConfigBackConfirm = remember { mutableStateOf(false) }
    val todayProgress = remember(challenges) {
        val completed = challenges.count { it.isCompleted }
        if (challenges.isEmpty()) 0f else completed / challenges.size.toFloat()
    }

    PicoTheme {
        GlassPanel(
            modifier = Modifier
                .windowConstraints(
                    minWidth = 960.dp, minHeight = 560.dp,
                    maxWidth = 960.dp, maxHeight = 560.dp,
                )
                .fillMaxSize()
                .padding(24.dp),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    StatusBar(title = "House Hero 家务英雄")

                    Box(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        when (val mode = selectedMode.value) {
                            null -> LobbyLayout(
                                todayProgress = todayProgress,
                                characterName = activeCharacter?.name ?: "",
                                onSelectMode = { selectedMode.value = it },
                            )
                            AppMode.Clean -> CleanConfigPanel(
                                onBack = { showConfigBackConfirm.value = true },
                                onStart = { config, totalTargets, playMode ->
                                    GameStateManager.prepareCleanMode(config, totalTargets, playMode)
                                    AppFlowController.startGame()
                                },
                            )
                            AppMode.Organize -> OrganizeConfigPanel(
                                onBack = { showConfigBackConfirm.value = true },
                                onStart = { totalTargets, baselineItemCount ->
                                    GameStateManager.prepareOrganizeMode(totalTargets, baselineItemCount)
                                    AppFlowController.startGame()
                                },
                            )
                            AppMode.Furniture -> FurnitureConfigPanel(
                                onBack = { showConfigBackConfirm.value = true },
                                onStart = {
                                    GameStateManager.prepareFurnitureMode()
                                    AppFlowController.startGame()
                                },
                            )
                        }
                    }

                    // 底部：左侧返回角色选择，右侧齿轮设置 + 个人主页
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlowButton(
                            text = "返回角色",
                            onClick = { showBackConfirm.value = true },
                            accentColor = AppTheme.textSecondary,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            SettingsGearButton(
                                onClick = { context.openWindowContainer("Settings") },
                            )
                            GlowButton(
                                text = "个人主页",
                                onClick = { context.openWindowContainer("Profile") },
                                accentColor = AppTheme.accentOrange,
                            )
                        }
                    }
                }

                // 返回角色选择确认弹窗
                if (showBackConfirm.value) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        ConfirmDialog(
                            title = "返回角色选择？",
                            message = "当前进度已保存，返回后可切换或新建角色。",
                            confirmText = "返回",
                            cancelText = "取消",
                            onConfirm = {
                                showBackConfirm.value = false
                                navigator.closeWindowContainer("Settings")
                                AppFlowController.backToCharacterSelect()
                            },
                            onCancel = { showBackConfirm.value = false },
                        )
                    }
                }

                if (showConfigBackConfirm.value) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        ConfirmDialog(
                            title = "返回大厅？",
                            message = "模式配置不会保存，确认返回大厅？",
                            confirmText = "返回",
                            cancelText = "取消",
                            onConfirm = {
                                showConfigBackConfirm.value = false
                                selectedMode.value = null
                            },
                            onCancel = { showConfigBackConfirm.value = false },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsGearButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(56.dp)
            .clip(CircleShape)
            .drawBehind {
                drawCircle(color = AppTheme.surfaceGlass.copy(alpha = 0.9f))
                drawCircle(
                    color = AppTheme.glowCyan.copy(alpha = 0.6f),
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        GearIcon(
            color = AppTheme.glowCyan,
            modifier = Modifier.size(28.dp),
        )
    }
}

/**
 * 简单齿轮图标（6 齿）。
 */
@Composable
private fun GearIcon(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val center = androidx.compose.ui.geometry.Offset(size.width / 2, size.height / 2)
        val outerRadius = size.minDimension * 0.45f
        val innerRadius = size.minDimension * 0.28f
        val holeRadius = size.minDimension * 0.10f
        val teeth = 6

        for (i in 0 until teeth * 2) {
            val angle = Math.toRadians(i * 360.0 / (teeth * 2))
            val radius = if (i % 2 == 0) outerRadius else innerRadius
            val x = center.x + kotlin.math.cos(angle).toFloat() * radius
            val y = center.y + kotlin.math.sin(angle).toFloat() * radius
            if (i == 0) {
                // nothing
            }
        }

        // 外圈
        drawCircle(
            color = color,
            radius = outerRadius,
            style = Stroke(width = 4.dp.toPx()),
            center = center,
        )
        // 内圈
        drawCircle(
            color = color,
            radius = innerRadius,
            style = Stroke(width = 3.dp.toPx()),
            center = center,
        )
        // 中心孔
        drawCircle(
            color = color,
            radius = holeRadius,
            center = center,
        )
        // 6 条辐条
        for (i in 0 until teeth) {
            val angle = Math.toRadians(i * 360.0 / teeth)
            val startX = center.x + kotlin.math.cos(angle).toFloat() * innerRadius
            val startY = center.y + kotlin.math.sin(angle).toFloat() * innerRadius
            val endX = center.x + kotlin.math.cos(angle).toFloat() * outerRadius
            val endY = center.y + kotlin.math.sin(angle).toFloat() * outerRadius
            drawLine(
                color = color,
                start = androidx.compose.ui.geometry.Offset(startX, startY),
                end = androidx.compose.ui.geometry.Offset(endX, endY),
                strokeWidth = 3.dp.toPx(),
            )
        }
    }
}

@Composable
private fun LobbyLayout(
    todayProgress: Float,
    characterName: String,
    onSelectMode: (AppMode) -> Unit,
) {
    val mapData by MiniMapManager.data.collectAsState()

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
            modifier = Modifier.weight(1f),
        ) {
            TodayGoalRing(progress = todayProgress)

            Row(
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                ModeCard(
                    title = "清洁模式",
                    subtitle = "吸尘 / 洗地 / 擦玻璃",
                    accentColor = AppTheme.cleanPrimary,
                    completedToday = "1/3",
                    modifier = Modifier.weight(1f),
                    onClick = { onSelectMode(AppMode.Clean) },
                )
                ModeCard(
                    title = "整理模式",
                    subtitle = "找回乱放物品的位置",
                    accentColor = AppTheme.organizePrimary,
                    completedToday = "1/3",
                    modifier = Modifier.weight(1f),
                    onClick = { onSelectMode(AppMode.Organize) },
                )
                ModeCard(
                    title = "设计模式",
                    subtitle = "MR 试摆家具布局",
                    accentColor = AppTheme.furniturePrimary,
                    completedToday = "1/3",
                    modifier = Modifier.weight(1f),
                    onClick = { onSelectMode(AppMode.Furniture) },
                )
            }
        }

        MiniMap(
            roomOutline = mapData.outline,
            targets = mapData.targets,
            headingDegrees = mapData.heading,
            glowColor = AppTheme.glowCyan,
        )
    }
}

@Composable
private fun TodayGoalRing(progress: Float) {
    val percentage = (progress * 100).toInt()
    Box(
        modifier = Modifier
            .size(140.dp)
            .drawBehind {
                drawCircle(
                    color = AppTheme.textSecondary.copy(alpha = 0.12f),
                    radius = size.minDimension / 2f,
                    style = Stroke(width = 10.dp.toPx()),
                )
                drawArc(
                    color = AppTheme.accentOrange,
                    startAngle = -90f,
                    sweepAngle = 360f * progress,
                    useCenter = false,
                    style = Stroke(width = 10.dp.toPx()),
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$percentage%",
                fontSize = 38.sp,
                color = AppTheme.accentOrange,
            )
            Text(
                text = "今日目标",
                fontSize = 16.sp,
                color = AppTheme.textSecondary,
            )
        }
    }
}

@Composable
private fun CleanConfigPanel(
    onBack: () -> Unit,
    onStart: (com.roomhero.app.model.CleaningConfig, Int, PlayMode) -> Unit,
) {
    val selectedZones by CleaningTaskManager.selectedZones.collectAsState()
    val config by CleaningTaskManager.config.collectAsState()
    val playMode by CleaningTaskManager.playMode.collectAsState()

    GlassPanel(
        modifier = Modifier.fillMaxSize().padding(8.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(28.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(
                text = "选择清洁区域和污渍",
                fontSize = 28.sp,
                color = AppTheme.textPrimary,
            )

            // 玩法模式切换（借鉴《大力水冲》职业/自由双轨）
            Text(
                text = "玩法模式",
                fontSize = 20.sp,
                color = AppTheme.glowCyan,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PlayMode.entries.forEach { mode ->
                    GlowButton(
                        text = mode.label,
                        onClick = { CleaningTaskManager.setPlayMode(mode) },
                        accentColor = if (playMode == mode) AppTheme.accentOrange else AppTheme.textMuted,
                        filled = playMode == mode,
                    )
                }
            }
            Text(
                text = playMode.description,
                fontSize = 16.sp,
                color = AppTheme.textSecondary,
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.weight(1f),
            ) {
                // 区域选择
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "清洁区域",
                        fontSize = 20.sp,
                        color = AppTheme.glowCyan,
                    )
                    CleaningZone.entries.chunked(2).forEach { rowZones ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            rowZones.forEach { zone ->
                                ZoneToggle(
                                    zone = zone,
                                    selected = zone in selectedZones,
                                    onToggle = { CleaningTaskManager.toggleZone(zone) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                // 污渍选择：选中区域多时会超高，允许独立滚动
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "污渍类型",
                        fontSize = 20.sp,
                        color = AppTheme.glowCyan,
                    )
                    selectedZones.forEach { zone ->
                        val currentStain = CleaningTaskManager.stainForZone(zone)
                        GlassPanel(
                            modifier = Modifier.fillMaxWidth(),
                            glowColor = AppTheme.glowCyanDim,
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = zone.label,
                                    fontSize = 18.sp,
                                    color = AppTheme.textPrimary,
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(top = 8.dp),
                                ) {
                                    StainType.entries.forEach { stain ->
                                        val selected = currentStain == stain
                                        GlowButton(
                                            text = stain.label,
                                            onClick = { CleaningTaskManager.setZoneStain(zone, stain) },
                                            accentColor = if (selected) AppTheme.accentOrange else AppTheme.textMuted,
                                            filled = selected,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                GlowButton(
                    text = "返回",
                    onClick = onBack,
                    accentColor = AppTheme.textSecondary,
                )
                GlowButton(
                    text = if (config.isEmpty) "请先选择区域" else "开始清洁（${config.totalTargets} 处）",
                    onClick = { onStart(config, config.totalTargets, playMode) },
                    enabled = !config.isEmpty,
                    accentColor = AppTheme.cleanPrimary,
                    filled = true,
                )
            }
        }
    }
}

@Composable
private fun ZoneToggle(
    zone: CleaningZone,
    selected: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassPanel(
        modifier = modifier,
        highlighted = selected,
        glowColor = if (selected) AppTheme.cleanPrimary else AppTheme.glowCyanDim,
    ) {
        Button(
            onClick = onToggle,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Transparent,
                contentColor = AppTheme.textPrimary,
            ),
            size = ButtonDefaults.Regular,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = zone.label,
                        fontSize = 20.sp,
                        color = AppTheme.textPrimary,
                    )
                    Text(
                        text = zone.supportedTools.joinToString(" / ") { it.label },
                        fontSize = 14.sp,
                        color = AppTheme.textSecondary,
                    )
                }
                CheckIndicator(selected = selected, color = AppTheme.cleanPrimary)
            }
        }
    }
}

@Composable
private fun CheckIndicator(selected: Boolean, color: Color) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .drawBehind {
                drawCircle(
                    color = if (selected) color else AppTheme.textSecondary.copy(alpha = 0.3f),
                    style = Stroke(width = 2.dp.toPx()),
                )
                if (selected) {
                    drawCircle(
                        color = color.copy(alpha = 0.3f),
                        radius = size.minDimension * 0.35f,
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Text(
                text = "",
                fontSize = 16.sp,
                color = color,
            )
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

    GlassPanel(
        modifier = Modifier.fillMaxSize().padding(8.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(
                text = "整理模式",
                fontSize = 32.sp,
                color = AppTheme.organizePrimary,
            )

            if (hasBaseline) {
                Text(
                    text = "已记录整洁基线（共 $itemCount 件物品）",
                    fontSize = 22.sp,
                    color = AppTheme.textPrimary,
                )
                Text(
                    text = "开始后会自动对比当前房间，找出乱放物品。",
                    fontSize = 18.sp,
                    color = AppTheme.textSecondary,
                )
            } else {
                Text(
                    text = "首次使用整理模式",
                    fontSize = 22.sp,
                    color = AppTheme.textPrimary,
                )
                Text(
                    text = "请先整理房间到满意状态，再扫描作为后续对比的整洁基线。",
                    fontSize = 18.sp,
                    color = AppTheme.textSecondary,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                GlowButton(
                    text = "返回",
                    onClick = onBack,
                    accentColor = AppTheme.textSecondary,
                )
                GlowButton(
                    text = if (hasBaseline) "开始整理" else "扫描基线并开始",
                    onClick = {
                        if (!hasBaseline) {
                            RoomBaselineManager.scanAndSaveBaseline()
                        }
                        val count = RoomBaselineManager.loadBaseline()?.items?.size ?: 0
                        val targets = RoomBaselineManager.detectMisplacedItems().size
                        onStart(targets, count)
                    },
                    accentColor = AppTheme.organizePrimary,
                    filled = true,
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
    GlassPanel(
        modifier = Modifier.fillMaxSize().padding(8.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(
                text = "设计模式",
                fontSize = 32.sp,
                color = AppTheme.furniturePrimary,
            )
            Text(
                text = "在 MR 中自由摆放家具模型，预览新布局。",
                fontSize = 20.sp,
                color = AppTheme.textSecondary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                GlowButton(
                    text = "返回",
                    onClick = onBack,
                    accentColor = AppTheme.textSecondary,
                )
                GlowButton(
                    text = "开始摆放",
                    onClick = onStart,
                    accentColor = AppTheme.furniturePrimary,
                    filled = true,
                )
            }
        }
    }
}

private fun formatMinutes(seconds: Int): String {
    return TimeUnit.SECONDS.toMinutes(seconds.toLong()).toString()
}
