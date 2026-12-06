package com.roomhero.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.platform.containers.openWindowContainer
import kotlinx.coroutines.launch
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.platform.containers.WindowContainerScope
import com.roomhero.app.manager.Achievement
import com.roomhero.app.manager.AchievementManager
import com.roomhero.app.manager.CleaningTaskManager
import com.roomhero.app.manager.FurnitureManager
import com.roomhero.app.manager.HandTrackingManager
import com.roomhero.app.manager.MuscleGroup
import com.roomhero.app.manager.PerformanceManager
import com.roomhero.app.manager.ProfileManager
import com.roomhero.app.manager.RewardManager
import com.roomhero.app.manager.RoomBaselineManager
import com.roomhero.app.manager.SettingsManager
import com.roomhero.app.model.CleaningTool
import com.roomhero.app.model.CleaningZone
import com.roomhero.app.model.StainType
import com.roomhero.app.viewmodel.AppMode
import com.roomhero.app.viewmodel.GamePhase
import com.roomhero.app.viewmodel.GameStateManager

/**
 * 游戏主 HUD / 菜单窗口。
 *
 * 作为独立的 SpatialUI [WindowContainer] 显示在空中，支持手追踪/注视点交互。
 */
@Composable
fun WindowContainerScope.GameHUDWindow() {
    val gameState by GameStateManager.gameState.collectAsState()
    val fps by PerformanceManager.fps.collectAsState()
    val frameTimeMs by PerformanceManager.frameTimeMs.collectAsState()
    val entityCount by PerformanceManager.entityCount.collectAsState()
    val drawCalls by PerformanceManager.estimatedDrawCalls.collectAsState()
    val triangles by PerformanceManager.estimatedTriangles.collectAsState()
    val newUnlocks by AchievementManager.newUnlocks.collectAsState()
    val settings by SettingsManager.settings.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    PicoTheme {
        Column(
            modifier = Modifier
                .windowConstraints(minWidth = 720.dp, minHeight = 480.dp)
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val themeColor = AppTheme.primaryFor(gameState.mode)

            Text(
                text = "House Hero",
                fontSize = 48.sp,
                color = themeColor,
            )

            // 模式标签
            Text(
                text = modeLabel(gameState.mode),
                fontSize = 22.sp,
                color = AppTheme.secondaryFor(gameState.mode),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { context.openWindowContainer("Achievements") }) {
                    Text(text = "成就", fontSize = 18.sp)
                }
                Button(onClick = { context.openWindowContainer("DailyChallenges") }) {
                    Text(text = "挑战", fontSize = 18.sp)
                }
                Button(onClick = { context.openWindowContainer("FurnitureLibrary") }) {
                    Text(text = "家具库", fontSize = 18.sp)
                }
                Button(onClick = { context.openWindowContainer("Profile") }) {
                    Text(text = "健身档案", fontSize = 18.sp)
                }
                Button(onClick = { context.openWindowContainer("Settings") }) {
                    Text(text = "设置", fontSize = 18.sp)
                }
                Button(onClick = { context.openWindowContainer("Help") }) {
                    Text(text = "帮助", fontSize = 18.sp)
                }
            }

            // 模式选择：配置、扫描、就绪、结束阶段都可以切换模式，无需重启应用
            if (gameState.phase != GamePhase.Playing) {
                ModeSelector(currentMode = gameState.mode)
            }

            when (gameState.mode) {
                AppMode.Clean -> CleanHUD(gameState, scope)
                AppMode.Organize -> OrganizeHUD(gameState, scope)
                AppMode.Furniture -> FurnitureHUD(gameState, scope)
            }

            HandGestureHint(gameState)
            AchievementToast(newUnlocks)

            if (settings.showPerfHud) {
                Text(
                    text = "FPS: $fps | Frame: ${String.format("%.1f", frameTimeMs)}ms | Entities: $entityCount",
                    fontSize = 16.sp,
                )
                Text(
                    text = "DrawCalls(估): $drawCalls | Triangles(估): $triangles",
                    fontSize = 16.sp,
                )
            }
        }
    }
}

@Composable
private fun HandGestureHint(gameState: com.roomhero.app.viewmodel.GameState) {
    if (!HandTrackingManager.isTracking) return

    val hint = when (gameState.phase) {
        GamePhase.Ready -> "👌 捏合右手开始游戏"
        GamePhase.Playing -> {
            if (gameState.mode == AppMode.Furniture && FurnitureManager.isGrabbing()) {
                "👌 捏合右手放下家具"
            } else {
                null
            }
        }
        GamePhase.Finished -> "👌 捏合右手再玩一次"
        else -> null
    }

    hint?.let {
        Text(text = it, fontSize = 20.sp)
    }
}

@Composable
private fun ModeSelector(currentMode: AppMode) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        ModeButton(
            label = "清洁模式",
            mode = AppMode.Clean,
            currentMode = currentMode,
        )
        ModeButton(
            label = "整理模式",
            mode = AppMode.Organize,
            currentMode = currentMode,
        )
        ModeButton(
            label = "摆家具",
            mode = AppMode.Furniture,
            currentMode = currentMode,
        )
    }
}

@Composable
private fun ModeButton(
    label: String,
    mode: AppMode,
    currentMode: AppMode,
) {
    val isSelected = mode == currentMode
    val color = AppTheme.primaryFor(mode)
    Button(
        onClick = { GameStateManager.switchMode(mode) },
        enabled = !isSelected,
    ) {
        Text(
            text = if (isSelected) "● $label" else label,
            fontSize = 24.sp,
            color = if (isSelected) color else Color.Unspecified,
        )
    }
}

private fun modeLabel(mode: AppMode): String = when (mode) {
    AppMode.Clean -> "🧹 清洁模式"
    AppMode.Organize -> "📦 整理模式"
    AppMode.Furniture -> "🛋️ 摆家具模式"
}

@Composable
private fun CleaningConfigPanel() {
    val selectedZones by CleaningTaskManager.selectedZones.collectAsState()
    val config by CleaningTaskManager.config.collectAsState()

    Text(text = "选择要清洁的区域", fontSize = 24.sp)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CleaningZone.entries.chunked(2).forEach { rowZones ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                rowZones.forEach { zone ->
                    val isSelected = zone in selectedZones
                    val stain = CleaningTaskManager.stainForZone(zone)
                    val tool = stain.requiredTool
                    Button(
                        onClick = { CleaningTaskManager.toggleZone(zone) },
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "${if (isSelected) "✅" else "⬜"} ${zone.emoji} ${zone.label}",
                                fontSize = 20.sp,
                            )
                            if (isSelected) {
                                Text(
                                    text = "${stain.emoji} ${tool.emoji}",
                                    fontSize = 16.sp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // 对已选区域显示可单独修改的污渍类型
    if (selectedZones.isNotEmpty()) {
        Text(text = "为每个区域选择污渍", fontSize = 24.sp)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            selectedZones.chunked(2).forEach { rowZones ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    rowZones.forEach { zone ->
                        val currentStain = CleaningTaskManager.stainForZone(zone)
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "${zone.emoji} ${zone.label}",
                                fontSize = 18.sp,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                StainType.entries.forEach { stain ->
                                    val isSelected = currentStain == stain
                                    Button(
                                        onClick = { CleaningTaskManager.setZoneStain(zone, stain) },
                                    ) {
                                        Text(
                                            text = if (isSelected) "✅ ${stain.emoji}" else stain.emoji,
                                            fontSize = 18.sp,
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

    val totalTargets = config.totalTargets
    Button(
        onClick = {
            GameStateManager.setCleaningConfig(config)
            GameStateManager.confirmCleaningConfig(totalTargets)
        },
        enabled = !config.isEmpty,
    ) {
        Text(
            text = if (config.isEmpty) "请先选择清洁区域" else "确认并开始（$totalTargets 处）",
            fontSize = 24.sp,
        )
    }
}

@Composable
private fun OrganizeConfigPanel() {
    val hasBaseline = RoomBaselineManager.hasBaseline()
    val baseline = if (hasBaseline) RoomBaselineManager.loadBaseline() else null
    val itemCount = baseline?.items?.size ?: 0

    Text(text = "整理模式设置", fontSize = 28.sp, color = AppTheme.organizePrimary)

    if (hasBaseline) {
        Text(
            text = "✅ 已记录整洁基线（共 $itemCount 件物品）",
            fontSize = 22.sp,
        )
        Text(
            text = "开始后会自动对比当前房间，找出乱放物品。",
            fontSize = 18.sp,
        )
        Button(
            onClick = {
                GameStateManager.confirmOrganizeConfig(
                    totalTargets = RoomBaselineManager.detectMisplacedItems().size,
                    baselineItemCount = itemCount,
                )
            },
        ) {
            Text(text = "开始整理", fontSize = 24.sp)
        }
        Button(
            onClick = {
                RoomBaselineManager.scanAndSaveBaseline()
                val count = RoomBaselineManager.loadBaseline()?.items?.size ?: 0
                GameStateManager.confirmOrganizeConfig(
                    totalTargets = RoomBaselineManager.detectMisplacedItems().size,
                    baselineItemCount = count,
                )
            },
        ) {
            Text(text = "重新扫描基线", fontSize = 22.sp)
        }
    } else {
        Text(
            text = "🆕 首次使用整理模式",
            fontSize = 22.sp,
        )
        Text(
            text = "请先整理房间到满意状态，再扫描作为后续对比的「整洁基线」。",
            fontSize = 18.sp,
        )
        Button(
            onClick = {
                RoomBaselineManager.scanAndSaveBaseline()
                val count = RoomBaselineManager.loadBaseline()?.items?.size ?: 0
                GameStateManager.confirmOrganizeConfig(
                    totalTargets = RoomBaselineManager.detectMisplacedItems().size,
                    baselineItemCount = count,
                )
            },
        ) {
            Text(text = "扫描整洁基线并开始", fontSize = 24.sp)
        }
    }
}

@Composable
private fun PhaseHeader(phase: GamePhase, color: Color) {
    val label = when (phase) {
        GamePhase.Config -> "配置中"
        GamePhase.Scanning -> "准备中"
        GamePhase.Ready -> "就绪"
        GamePhase.Playing -> "进行中"
        GamePhase.Finished -> "已结束"
    }
    Text(
        text = "● $label",
        fontSize = 22.sp,
        color = color,
    )
}

/**
 * 本局锻炼结算卡片。
 *
 * 游戏结束时展示：得分、完成率、本次卡路里、耗时、获得 XP、激活肌肉群。
 */
@Composable
private fun WorkoutSummaryCard(
    gameState: com.roomhero.app.viewmodel.GameState,
) {
    val calories by ProfileManager.currentSessionCalories.collectAsState()
    val muscles by ProfileManager.currentSessionMuscles.collectAsState()
    val elapsedSeconds = (com.roomhero.app.viewmodel.defaultGameDuration - gameState.timeRemaining).coerceAtLeast(0)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(16.dp),
    ) {
        Text(
            text = "🎉 本局完成！",
            fontSize = 36.sp,
            color = AppTheme.primaryFor(gameState.mode),
        )
        Text(
            text = "得分 ${gameState.score}  |  完成率 ${gameState.progressPercent}%",
            fontSize = 26.sp,
        )
        Text(
            text = "🔥 消耗 ${String.format("%.1f", calories)} kcal  |  ⏱️ ${elapsedSeconds}s  |  ✨ +${gameState.xpGained} XP",
            fontSize = 22.sp,
            color = AppTheme.cleanPrimary,
        )
        if (muscles.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                muscles.forEach { muscle ->
                    Text(
                        text = "${muscle.emoji} ${muscle.displayName}",
                        fontSize = 20.sp,
                        color = AppTheme.cleanPrimary,
                    )
                }
            }
        }
    }
}

@Composable
private fun CleanHUD(
    gameState: com.roomhero.app.viewmodel.GameState,
    scope: kotlinx.coroutines.CoroutineScope,
) {
    PhaseHeader(phase = gameState.phase, color = AppTheme.cleanPrimary)
    when (gameState.phase) {
        GamePhase.Config -> {
            CleaningConfigPanel()
        }
        GamePhase.Scanning -> {
            Text(text = "扫描地面中，请缓慢环顾四周…", fontSize = 28.sp)
        }
        GamePhase.Ready -> {
            Text(text = "已找到地面，共 ${gameState.totalTargets} 处污渍", fontSize = 24.sp)
            Button(onClick = { GameStateManager.startGame() }) {
                Text(text = "开始清洁", fontSize = 28.sp)
            }
        }
        GamePhase.Playing -> {
            Text(text = "时间: ${gameState.timeRemaining}s", fontSize = 32.sp)
            Text(text = "分数: ${gameState.score}", fontSize = 28.sp)
            Text(text = "清洁率: ${gameState.progressPercent}%", fontSize = 28.sp)
            val remaining = gameState.totalTargets - gameState.completedTargets
            Text(text = "剩余: $remaining", fontSize = 24.sp)
            val combo = com.roomhero.app.manager.DirtManager.currentCombo()
            if (combo > 1) {
                Text(
                    text = "🔥 连击 x$combo",
                    fontSize = 30.sp,
                    color = AppTheme.cleanPrimary,
                )
            }
        }
        GamePhase.Finished -> {
            WorkoutSummaryCard(gameState = gameState)
            Button(onClick = { scope.launch { RewardManager.spawnReward(gameState.score, gameState.progressPercent) } }) {
                Text(text = "生成 3D 奖励", fontSize = 28.sp)
            }
            Button(onClick = { GameStateManager.reset() }) {
                Text(text = "再玩一次", fontSize = 28.sp)
            }
        }
    }
}

@Composable
private fun OrganizeHUD(
    gameState: com.roomhero.app.viewmodel.GameState,
    scope: kotlinx.coroutines.CoroutineScope,
) {
    PhaseHeader(phase = gameState.phase, color = AppTheme.organizePrimary)
    when (gameState.phase) {
        GamePhase.Config -> {
            OrganizeConfigPanel()
        }
        GamePhase.Scanning -> {
            Text(text = "扫描桌面中，请注视桌面…", fontSize = 28.sp)
        }
        GamePhase.Ready -> {
            Text(text = "已找到桌面，共 ${gameState.totalTargets} 件物品", fontSize = 24.sp)
            Text(text = "移动 HMD 光标把物品拖入虚线框", fontSize = 20.sp)
            Button(onClick = { GameStateManager.startGame() }) {
                Text(text = "开始整理", fontSize = 28.sp)
            }
        }
        GamePhase.Playing -> {
            Text(text = "时间: ${gameState.timeRemaining}s", fontSize = 32.sp)
            Text(text = "分数: ${gameState.score}", fontSize = 28.sp)
            Text(text = "整理进度: ${gameState.progressPercent}%", fontSize = 28.sp)
            val remaining = gameState.totalTargets - gameState.completedTargets
            Text(text = "剩余: $remaining", fontSize = 24.sp)
            val combo = com.roomhero.app.manager.OrganizeManager.currentCombo()
            if (combo > 1) {
                Text(
                    text = "🔥 连击 x$combo",
                    fontSize = 30.sp,
                    color = AppTheme.organizePrimary,
                )
            }
        }
        GamePhase.Finished -> {
            WorkoutSummaryCard(gameState = gameState)
            Button(onClick = { scope.launch { RewardManager.spawnReward(gameState.score, gameState.progressPercent) } }) {
                Text(text = "生成 3D 奖励", fontSize = 28.sp)
            }
            Button(onClick = { GameStateManager.reset() }) {
                Text(text = "再玩一次", fontSize = 28.sp)
            }
        }
    }
}


@Composable
private fun FurnitureHUD(
    gameState: com.roomhero.app.viewmodel.GameState,
    scope: kotlinx.coroutines.CoroutineScope,
) {
    PhaseHeader(phase = gameState.phase, color = AppTheme.furniturePrimary)
    when (gameState.phase) {
        GamePhase.Config -> {
            Text(text = "请选择模式后开始", fontSize = 24.sp)
        }
        GamePhase.Scanning -> {
            Text(text = "扫描地面中，准备物理世界…", fontSize = 28.sp)
        }
        GamePhase.Ready -> {
            Text(text = "物理世界已就绪", fontSize = 24.sp)
            Text(text = "移动光标靠近家具即可抓起，点放下后家具会受重力落下", fontSize = 18.sp)
            Button(onClick = { GameStateManager.startGame() }) {
                Text(text = "开始摆放", fontSize = 28.sp)
            }
        }
        GamePhase.Playing -> {
            Text(text = "时间: ${gameState.timeRemaining}s", fontSize = 32.sp)
            if (FurnitureManager.isGrabbing()) {
                Button(onClick = { FurnitureManager.release() }) {
                    Text(text = "放下家具", fontSize = 28.sp)
                }
            } else {
                Text(text = "靠近家具并移动光标抓起", fontSize = 24.sp)
            }
        }
        GamePhase.Finished -> {
            WorkoutSummaryCard(gameState = gameState)
            Button(onClick = { scope.launch { RewardManager.spawnReward(gameState.score, gameState.progressPercent) } }) {
                Text(text = "生成 3D 奖励", fontSize = 28.sp)
            }
            Button(onClick = { GameStateManager.reset() }) {
                Text(text = "再玩一次", fontSize = 28.sp)
            }
        }
    }
}

@Composable
private fun AchievementToast(newUnlocks: List<Achievement>) {
    val visible = newUnlocks.isNotEmpty()

    LaunchedEffect(newUnlocks) {
        if (newUnlocks.isNotEmpty()) {
            delay(5000)
            AchievementManager.consumeNewUnlocks()
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = scaleIn(initialScale = 0.5f),
        exit = scaleOut(targetScale = 0.5f),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 16.dp),
        ) {
            Text(
                text = "🏆 新成就解锁",
                fontSize = 30.sp,
                color = AppTheme.organizePrimary,
            )
            newUnlocks.forEach { achievement ->
                Text(
                    text = "${achievement.title} — ${achievement.description}",
                    fontSize = 22.sp,
                    color = AppTheme.neutral,
                )
            }
        }
    }
}
