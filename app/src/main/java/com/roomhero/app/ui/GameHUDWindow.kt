package com.roomhero.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.pico.spatial.ui.platform.containers.WindowContainerScope
import com.pico.spatial.ui.platform.containers.closeWindowContainer
import com.pico.spatial.ui.platform.containers.openWindowContainer
import kotlinx.coroutines.launch
import com.pico.spatial.core.math.Vector3
import com.roomhero.app.manager.Achievement
import com.roomhero.app.manager.AchievementManager
import com.roomhero.app.manager.AppFlowController
import com.roomhero.app.manager.DirtManager
import com.roomhero.app.manager.FurnitureManager
import com.roomhero.app.manager.HandTrackingManager
import com.roomhero.app.manager.MiniMapManager
import com.roomhero.app.manager.MuscleGroup
import com.roomhero.app.manager.OrganizeManager
import com.roomhero.app.manager.PerformanceManager
import com.roomhero.app.manager.ProfileManager
import com.roomhero.app.manager.RoomScanManager
import com.roomhero.app.manager.SettingsManager
import com.roomhero.app.manager.VacuumManager
import com.roomhero.app.model.CleaningEvaluator
import com.roomhero.app.model.PlayMode
import com.roomhero.app.ui.system.GlassPanel
import com.roomhero.app.ui.system.GlowButton
import com.roomhero.app.ui.system.MapTarget
import com.roomhero.app.ui.system.MiniMap
import com.roomhero.app.ui.system.StatusBar
import com.roomhero.app.viewmodel.AppMode
import com.roomhero.app.viewmodel.GamePhase
import com.roomhero.app.viewmodel.GameStateManager
import java.util.concurrent.TimeUnit

/**
 * 游戏主 HUD。
 *
 * 统一风格：状态栏 + 中央大百分比/进度条 + 左侧连击徽章 + 右侧小地图/计时器/工具卡。
 */
@Composable
fun WindowContainerScope.GameHUDWindow() {
    val gameState by GameStateManager.gameState.collectAsState()
    val checklist by GameStateManager.checklist.collectAsState()
    val activeEvent by com.roomhero.app.manager.SurpriseEventManager.activeEvent.collectAsState()
    val fps by PerformanceManager.fps.collectAsState()
    val frameTimeMs by PerformanceManager.frameTimeMs.collectAsState()
    val entityCount by PerformanceManager.entityCount.collectAsState()
    val newUnlocks by AchievementManager.newUnlocks.collectAsState()
    val settings by SettingsManager.settings.collectAsState()
    val scope = rememberCoroutineScope()
    val navigator = LocalSpatialNavigator.current
    val themeColor = AppTheme.primaryFor(gameState.mode)

    var combo by remember { mutableIntStateOf(0) }
    LaunchedEffect(gameState.phase, gameState.mode) {
        while (true) {
            combo = when (gameState.mode) {
                AppMode.Clean -> DirtManager.currentCombo()
                AppMode.Organize -> OrganizeManager.currentCombo()
                else -> 0
            }
            delay(100)
        }
    }

    // 小地图目标点实时刷新（清洁/整理模式）
    val scanCenter = RoomScanManager.getResult()?.center
    LaunchedEffect(gameState.phase, gameState.mode, scanCenter) {
        if (scanCenter == null) return@LaunchedEffect
        while (isActive) {
            val targets = when (gameState.mode) {
                AppMode.Clean -> MiniMapManager.projectTargets(
                    positions = DirtManager.remainingPositions().map { AppTheme.accentOrange to it },
                    center = scanCenter,
                    scale = 2f,
                )
                AppMode.Organize -> MiniMapManager.projectTargets(
                    positions = OrganizeManager.remainingItems().map { (pos, color4) ->
                        androidx.compose.ui.graphics.Color(
                            color4.red.coerceIn(0f, 1f),
                            color4.green.coerceIn(0f, 1f),
                            color4.blue.coerceIn(0f, 1f),
                        ) to pos
                    },
                    center = scanCenter,
                    scale = 2f,
                )
                else -> emptyList()
            }
            MiniMapManager.setTargets(
                if (gameState.phase == GamePhase.Playing || gameState.phase == GamePhase.Ready) targets else emptyList(),
            )
            delay(500)
        }
    }

    PicoTheme {
        Box(
            modifier = Modifier
                .windowConstraints(
                    minWidth = 960.dp, minHeight = 560.dp,
                    maxWidth = 960.dp, maxHeight = 560.dp,
                )
                .fillMaxSize()
                .background(Color.Transparent)
                .padding(20.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                StatusBar(title = statusTitleFor(gameState.mode))

                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    val backToLobby: () -> Unit = {
                        scope.launch {
                            navigator.closeWindowContainer("HUD")
                            AppFlowController.returnToLobbyFromGame()
                        }
                        Unit
                    }

                    when (gameState.phase) {
                        GamePhase.Scanning -> ScanningPanel(
                            onBackToLobby = backToLobby,
                        )
                        GamePhase.Ready -> ReadyPanel(
                            mode = gameState.mode,
                            totalTargets = gameState.totalTargets,
                            onStart = { GameStateManager.startGame() },
                            onBackToLobby = backToLobby,
                        )
                        GamePhase.Playing -> PlayingPanel(
                            mode = gameState.mode,
                            progress = gameState.progressPercent,
                            completed = gameState.completedTargets,
                            total = gameState.totalTargets,
                            combo = combo,
                            checklist = checklist,
                            activeEvent = activeEvent,
                            onFinish = {
                                // 结束清洁：结算并进入总结面板
                                GameStateManager.finishGame()
                            },
                            onBackToLobby = backToLobby,
                        )
                        GamePhase.Finished -> FinishedPanel(
                            gameState = gameState,
                            onReplay = { GameStateManager.reset() },
                            onBackToLobby = backToLobby,
                        )
                        else -> {}
                    }
                }
            }

            // 右侧悬浮信息区
            RightInfoColumn(
                mode = gameState.mode,
                phase = gameState.phase,
                elapsedSeconds = gameState.elapsedSeconds,
                score = gameState.score,
                themeColor = themeColor,
                modifier = Modifier.align(Alignment.TopEnd),
            )

            // 左下角连击（仅清洁/整理 Playing）
            if (gameState.phase == GamePhase.Playing && combo > 1 && gameState.mode != AppMode.Furniture) {
                ComboBadge(
                    combo = combo,
                    modifier = Modifier.align(Alignment.CenterStart),
                )
            }

            // 清洁指引：明确告诉用户最近的污渍在哪里、该往哪个方向清洁
            if (gameState.mode == AppMode.Clean && gameState.phase == GamePhase.Playing) {
                GuideCard(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        // 底部是操作按钮行，指引卡上移避免与按钮重叠
                        .padding(start = 8.dp, bottom = 104.dp),
                )
            }

            // 右下角当前工具卡（仅清洁）
            if (gameState.mode == AppMode.Clean) {
                ToolCard(
                    toolName = VacuumManager.currentTool().label,
                    modifier = Modifier.align(Alignment.BottomEnd),
                )
            }
            // 手势提示
            HandGestureHint(gameState)

            // 成就提示
            AchievementToast(newUnlocks)

            // Perf HUD
            if (settings.showPerfHud) {
                Text(
                    text = "FPS $fps | ${String.format("%.1f", frameTimeMs)}ms | Entities $entityCount",
                    fontSize = 14.sp,
                    color = AppTheme.textMuted,
                    modifier = Modifier.align(Alignment.BottomStart),
                )
            }
        }
    }
}

@Composable
private fun RightInfoColumn(
    mode: AppMode,
    phase: GamePhase,
    elapsedSeconds: Int,
    score: Int,
    themeColor: Color,
    modifier: Modifier = Modifier,
) {
    val mapData by MiniMapManager.data.collectAsState()

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MiniMap(
            roomOutline = mapData.outline,
            scanPoints = mapData.scanPoints,
            targets = mapData.targets,
            headingDegrees = mapData.heading,
            glowColor = themeColor,
        )

        if (phase == GamePhase.Playing || phase == GamePhase.Finished) {
            CircularTimer(
                elapsedSeconds = elapsedSeconds,
                themeColor = themeColor,
                mode = mode,
            )
        }

        if (phase == GamePhase.Playing || phase == GamePhase.Finished) {
            InfoCard(
                label = "当前得分",
                value = "$score",
                accentColor = themeColor,
            )
        }
    }
}

@Composable
private fun CircularTimer(
    elapsedSeconds: Int,
    themeColor: Color,
    mode: AppMode,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(88.dp)
            .drawBehind {
                drawCircle(
                    color = AppTheme.textSecondary.copy(alpha = 0.10f),
                    radius = size.minDimension / 2f,
                )
                drawArc(
                    color = themeColor,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
                    size = Size(size.width, size.height),
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = formatElapsed(elapsedSeconds),
                fontSize = 20.sp,
                color = AppTheme.textPrimary,
            )
            Text(
                text = modeShortLabel(mode),
                fontSize = 11.sp,
                color = themeColor,
            )
        }
    }
}

@Composable
private fun InfoCard(
    label: String,
    value: String,
    accentColor: Color,
) {
    GlassPanel(
        modifier = Modifier.width(140.dp),
        glowColor = accentColor.copy(alpha = 0.3f),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                fontSize = 26.sp,
                color = accentColor,
            )
            Text(
                text = label,
                fontSize = 13.sp,
                color = AppTheme.textSecondary,
            )
        }
    }
}

@Composable
private fun ComboBadge(combo: Int, modifier: Modifier = Modifier) {
    GlassPanel(
        modifier = modifier.size(110.dp),
        highlighted = true,
        glowColor = AppTheme.accentOrange,
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "连击",
                fontSize = 16.sp,
                color = AppTheme.textSecondary,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "x",
                    fontSize = 22.sp,
                    color = AppTheme.accentOrange,
                )
                Text(
                    text = "$combo",
                    fontSize = 42.sp,
                    color = AppTheme.accentOrange,
                )
            }
        }
    }
}

@Composable
private fun ToolCard(toolName: String, modifier: Modifier = Modifier) {
    val remaining by DirtManager.remainingCountFlow.collectAsState()
    val gameState by GameStateManager.gameState.collectAsState()
    val cleanPercent = gameState.cleanPercent
    GlassPanel(
        modifier = modifier.width(160.dp),
        glowColor = AppTheme.glowCyanDim,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "当前工具",
                fontSize = 14.sp,
                color = AppTheme.textSecondary,
            )
            Text(
                text = toolName,
                fontSize = 24.sp,
                color = AppTheme.textPrimary,
            )
            Text(
                text = "剩余 $remaining 处",
                fontSize = 14.sp,
                color = AppTheme.textSecondary,
            )
            // 整体清洁度进度条
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .drawBehind {
                        drawRoundRect(
                            color = AppTheme.textSecondary.copy(alpha = 0.2f),
                            size = Size(size.width, 6.dp.toPx()),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                        )
                        drawRoundRect(
                            color = AppTheme.glowCyan,
                            size = Size(size.width * cleanPercent / 100f, 6.dp.toPx()),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                        )
                    },
            )
        }
    }
}

@Composable
private fun ScanningPanel(
    onBackToLobby: () -> Unit,
) {
    val scanProgress by RoomScanManager.scanProgress.collectAsState()
    val scanStats by RoomScanManager.scanStats.collectAsState()
    val percent = (scanProgress * 100).toInt().coerceIn(0, 100)

    GlassPanel(
        modifier = Modifier.width(460.dp),
        glowColor = AppTheme.glowCyan,
    ) {
        Column(
            modifier = Modifier.padding(40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(150.dp)
                    .drawBehind {
                        drawCircle(
                            color = AppTheme.glowCyan.copy(alpha = 0.15f),
                            radius = size.minDimension / 2f,
                            style = Stroke(width = 8.dp.toPx()),
                        )
                        drawArc(
                            color = AppTheme.glowCyan,
                            startAngle = -90f,
                            sweepAngle = 360f * (scanProgress.coerceIn(0f, 1f)),
                            useCenter = false,
                            style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round),
                            size = Size(size.width, size.height),
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "$percent%",
                    fontSize = 34.sp,
                    color = AppTheme.glowCyan,
                )
            }
            Text(
                text = "正在扫描房间…",
                fontSize = 28.sp,
                color = AppTheme.textPrimary,
            )
            Text(
                text = "请缓慢环顾四周，让设备看清地面与家具",
                fontSize = 18.sp,
                color = AppTheme.textSecondary,
            )
            Text(
                text = "地面平面 ${scanStats.planeCount} · 空间网格 ${scanStats.meshCount} · 采样点 ${scanStats.pointCount}",
                fontSize = 16.sp,
                color = AppTheme.textMuted,
            )
            if (scanStats.usingFallback) {
                Text(
                    text = "尚未识别到真实地面，先按虚拟地面演示",
                    fontSize = 16.sp,
                    color = AppTheme.warning,
                )
            }
            GlowButton(
                text = "返回大厅",
                onClick = onBackToLobby,
                accentColor = AppTheme.textSecondary,
            )
        }
    }
}

@Composable
private fun ReadyPanel(
    mode: AppMode,
    totalTargets: Int,
    onStart: () -> Unit,
    onBackToLobby: () -> Unit,
) {
    val themeColor = AppTheme.primaryFor(mode)
    GlassPanel(
        modifier = Modifier.width(420.dp),
        glowColor = themeColor.copy(alpha = 0.3f),
    ) {
        Column(
            modifier = Modifier.padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = modeReadyLabel(mode, totalTargets),
                fontSize = 26.sp,
                color = AppTheme.textPrimary,
            )
            Text(
                text = "捏合右手或点击按钮开始",
                fontSize = 18.sp,
                color = AppTheme.textSecondary,
            )
            Button(
                onClick = onStart,
                colors = ButtonDefaults.buttonColors(
                    containerColor = themeColor,
                    contentColor = Color.White,
                ),
                size = ButtonDefaults.Regular,
            ) {
                Text(text = modeStartLabel(mode), fontSize = 24.sp)
            }
            GlowButton(
                text = "返回大厅",
                onClick = onBackToLobby,
                accentColor = AppTheme.textSecondary,
            )
        }
    }
}

@Composable
private fun PlayingPanel(
    mode: AppMode,
    progress: Int,
    completed: Int,
    total: Int,
    combo: Int,
    checklist: List<com.roomhero.app.model.ChecklistItem>,
    activeEvent: com.roomhero.app.model.ActiveEvent?,
    onFinish: () -> Unit,
    onBackToLobby: () -> Unit,
) {
    val themeColor = AppTheme.primaryFor(mode)
    Box(modifier = Modifier.fillMaxSize()) {
        // 意外事件提示条（家务大冒险式惊喜/风险）
        if (activeEvent != null) {
            val ev = activeEvent.event
            GlassPanel(
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 16.dp),
                glowColor = if (ev.isPositive) AppTheme.cleanPrimary else AppTheme.warning,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text = "⚡ ${ev.title}", fontSize = 24.sp, color = themeColor)
                    Text(text = ev.description, fontSize = 18.sp, color = AppTheme.textPrimary)
                }
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState())
                .drawBehind {
                    drawRoundRect(
                        color = AppTheme.surfaceDeep.copy(alpha = 0.45f),
                        size = Size(size.width + 48.dp.toPx(), size.height + 32.dp.toPx()),
                        topLeft = Offset(-24.dp.toPx(), -16.dp.toPx()),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(24.dp.toPx(), 24.dp.toPx()),
                    )
                }
                .padding(horizontal = 32.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = modeProgressLabel(mode),
                fontSize = 22.sp,
                color = AppTheme.textSecondary,
            )
            Text(
                text = "$progress%",
                fontSize = 72.sp,
                color = themeColor,
            )
            if (mode != AppMode.Furniture) {
                Text(
                    text = "已清洁 $completed / $total 处",
                    fontSize = 20.sp,
                    color = AppTheme.textSecondary,
                )
            }
            Box(
                modifier = Modifier
                    .width(320.dp)
                    .padding(top = 8.dp)
                    .drawBehind {
                        drawRoundRect(
                            color = AppTheme.textSecondary.copy(alpha = 0.15f),
                            size = Size(size.width, 10.dp.toPx()),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                        )
                        drawRoundRect(
                            color = themeColor,
                            size = Size(size.width * progress / 100f, 10.dp.toPx()),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                        )
                    },
            )
            // 本局任务清单（家务大冒险式 To-Do）：逐项打勾
            if (mode == AppMode.Clean && checklist.isNotEmpty()) {
                Text(
                    text = "本局清单",
                    fontSize = 18.sp,
                    color = AppTheme.textSecondary,
                    modifier = Modifier.padding(top = 12.dp),
                )
                checklist.forEach { item ->
                    Text(
                        text = "${if (item.isDone) "✓" else "○"} ${item.zone.label} · ${item.stainType.label} " +
                            "(${item.cleaned}/${item.total})",
                        fontSize = 16.sp,
                        color = if (item.isDone) AppTheme.cleanPrimary else AppTheme.textPrimary,
                    )
                }
            }
        }

        // 底部操作区：结束清洁（进入结算总结）与返回大厅
        Row(
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            GlowButton(
                text = "结束清洁",
                onClick = onFinish,
                accentColor = themeColor,
            )
            GlowButton(
                text = "返回大厅",
                onClick = onBackToLobby,
                accentColor = AppTheme.textSecondary,
            )
        }
    }
}

/**
 * 清洁指引卡片。
 *
 * 显示离工具光标最近的污渍类型、距离与方向，告诉用户"对准哪里"。
 */
@Composable
private fun GuideCard(modifier: Modifier = Modifier) {
    val guide by DirtManager.guide.collectAsState()
    val target = guide ?: return

    val cursor = VacuumManager.currentPosition
    val forward = VacuumManager.viewForward
    val relX = target.position.x - cursor.x
    val relZ = target.position.z - cursor.z
    val dot = relX * forward.x + relZ * forward.z
    val cross = forward.x * relZ - forward.z * relX
    val front = if (dot >= 0f) "前方" else "后方"
    val side = when {
        cross > 0.35f -> "右"
        cross < -0.35f -> "左"
        else -> ""
    }

    GlassPanel(
        modifier = modifier.width(300.dp),
        glowColor = AppTheme.accentOrange.copy(alpha = 0.6f),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "清洁指引",
                fontSize = 18.sp,
                color = AppTheme.accentOrange,
            )
            Text(
                text = "最近污渍：${target.stainType.label}",
                fontSize = 22.sp,
                color = AppTheme.textPrimary,
            )
            Text(
                text = "距离 ${String.format("%.1f", target.distance)} m · $front$side",
                fontSize = 18.sp,
                color = AppTheme.textSecondary,
            )
            Text(
                text = "移动视线对准地面高亮圆环即可清洁",
                fontSize = 15.sp,
                color = AppTheme.textMuted,
            )
        }
    }
}

@Composable
private fun FinishedPanel(
    gameState: com.roomhero.app.viewmodel.GameState,
    onReplay: () -> Unit,
    onBackToLobby: () -> Unit,
) {
    val calories by ProfileManager.currentSessionCalories.collectAsState()
    val muscles by ProfileManager.currentSessionMuscles.collectAsState()
    val themeColor = AppTheme.primaryFor(gameState.mode)
    val grade = gameState.grade

    GlassPanel(
        modifier = Modifier.width(460.dp),
        glowColor = themeColor.copy(alpha = 0.3f),
    ) {
        Column(
            modifier = Modifier.padding(32.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = if (gameState.playMode == PlayMode.FREE) "放松完成" else "完成",
                fontSize = 44.sp,
                color = themeColor,
            )
            if (gameState.playMode == PlayMode.FREE) {
                Text(
                    text = "自由模式 · 不计评级，随时再来一局",
                    fontSize = 20.sp,
                    color = AppTheme.textMuted,
                )
            }
            if (grade != null) {
                // 评级（参考 Steam 同类清洁游戏：完成率 + 用时的综合评定）
                Text(
                    text = "评级 ${grade.label} · ${grade.description}",
                    fontSize = 28.sp,
                    color = AppTheme.accentOrange,
                )
            }
            Text(
                text = "${gameState.progressPercent}%  |  ${formatElapsed(gameState.elapsedSeconds)}",
                fontSize = 28.sp,
                color = AppTheme.textPrimary,
            )
            if (gameState.mode == AppMode.Clean && gameState.playMode == PlayMode.CAREER) {
                val target = CleaningEvaluator.targetSeconds(gameState.totalTargets)
                Text(
                    text = "标准工时 ${formatElapsed(target)}",
                    fontSize = 18.sp,
                    color = AppTheme.textMuted,
                )
            }
            if (gameState.mode != AppMode.Furniture) {
                Text(
                    text = "已清洁 ${gameState.completedTargets} / ${gameState.totalTargets} 处  |  得分 ${gameState.score}",
                    fontSize = 20.sp,
                    color = AppTheme.textPrimary,
                )
                // 未清理完就结束时要明确说明，避免用户误以为已全部完成
                if (gameState.completedTargets < gameState.totalTargets) {
                    Text(
                        text = "本次提前结束，还有 ${gameState.totalTargets - gameState.completedTargets} 处未清理",
                        fontSize = 18.sp,
                        color = AppTheme.warning,
                    )
                }
                Text(
                    text = "${String.format("%.1f", calories)} kcal  |  +${gameState.xpGained} XP",
                    fontSize = 20.sp,
                    color = AppTheme.textSecondary,
                )
            }
            if (muscles.isNotEmpty()) {
                Text(
                    text = muscles.joinToString(" / ") { it.displayName },
                    fontSize = 18.sp,
                    color = AppTheme.secondaryFor(gameState.mode),
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Button(
                    onClick = onReplay,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = themeColor,
                        contentColor = Color.White,
                    ),
                    size = ButtonDefaults.Regular,
                ) {
                    Text(text = "再玩一次", fontSize = 26.sp)
                }
                Button(
                    onClick = onBackToLobby,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppTheme.surfaceGlass,
                        contentColor = Color.White,
                    ),
                    size = ButtonDefaults.Regular,
                ) {
                    Text(text = "返回大厅", fontSize = 26.sp)
                }
            }
        }
    }
}

@Composable
private fun HandGestureHint(gameState: com.roomhero.app.viewmodel.GameState) {
    if (!HandTrackingManager.isTracking) return

    val hint = when (gameState.phase) {
        GamePhase.Ready -> "捏合右手开始"
        GamePhase.Playing -> {
            if (gameState.mode == AppMode.Furniture && FurnitureManager.isGrabbing()) {
                "捏合右手放下家具"
            } else {
                null
            }
        }
        GamePhase.Finished -> "捏合右手再玩一次"
        else -> null
    }

    hint?.let {
        GlassPanel(
            modifier = Modifier.padding(bottom = 80.dp),
            glowColor = AppTheme.glowCyanDim,
        ) {
            Text(
                text = it,
                fontSize = 18.sp,
                color = AppTheme.textSecondary,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            )
        }
    }
}

private fun statusTitleFor(mode: AppMode): String = when (mode) {
    AppMode.Clean -> "清洁模式"
    AppMode.Organize -> "整理模式"
    AppMode.Furniture -> "设计模式"
}

private fun modeReadyLabel(mode: AppMode, totalTargets: Int): String = when (mode) {
    AppMode.Clean -> "已就绪，共 $totalTargets 处污渍"
    AppMode.Organize -> "已就绪，共 $totalTargets 件物品"
    AppMode.Furniture -> "物理世界已就绪"
}

private fun modeStartLabel(mode: AppMode): String = when (mode) {
    AppMode.Clean -> "开始清洁"
    AppMode.Organize -> "开始整理"
    AppMode.Furniture -> "开始摆放"
}

private fun modeProgressLabel(mode: AppMode): String = when (mode) {
    AppMode.Clean -> "清洁进度"
    AppMode.Organize -> "整理进度"
    AppMode.Furniture -> "摆放中"
}

private fun modeShortLabel(mode: AppMode): String = when (mode) {
    AppMode.Clean -> "清洁"
    AppMode.Organize -> "整理"
    AppMode.Furniture -> "设计"
}

private fun formatElapsed(seconds: Int): String {
    val minutes = TimeUnit.SECONDS.toMinutes(seconds.toLong())
    val secs = seconds - TimeUnit.MINUTES.toSeconds(minutes)
    return String.format("%02d:%02d", minutes, secs)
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
        GlassPanel(
            modifier = Modifier.padding(top = 80.dp),
            highlighted = true,
            glowColor = AppTheme.organizePrimary,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
            ) {
                Text(
                    text = "新成就解锁",
                    fontSize = 24.sp,
                    color = AppTheme.organizePrimary,
                )
                newUnlocks.forEach { achievement ->
                    Text(
                        text = "${achievement.title} - ${achievement.description}",
                        fontSize = 16.sp,
                        color = AppTheme.textSecondary,
                    )
                }
            }
        }
    }
}
