package com.roomhero.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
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
import com.pico.spatial.ui.platform.containers.closeWindowContainer
import com.pico.spatial.ui.platform.containers.openWindowContainer
import kotlinx.coroutines.launch
import com.roomhero.app.manager.Achievement
import com.roomhero.app.manager.AchievementManager
import com.roomhero.app.manager.FurnitureManager
import com.roomhero.app.manager.HandTrackingManager
import com.roomhero.app.manager.MuscleGroup
import com.roomhero.app.manager.PerformanceManager
import com.roomhero.app.manager.ProfileManager
import com.roomhero.app.manager.RewardManager
import com.roomhero.app.manager.SettingsManager
import com.roomhero.app.manager.WelcomeController
import com.roomhero.app.viewmodel.AppMode
import com.roomhero.app.viewmodel.GamePhase
import com.roomhero.app.viewmodel.GameStateManager
import java.util.concurrent.TimeUnit

/**
 * 游戏主 HUD。
 *
 * 游戏中保持极简：Playing 阶段只显示大百分比 + 右上角圆形计时器，
 * Finished 阶段显示简短结算。配置与模式选择全部交给 Welcome Space。
 */
@Composable
fun WindowContainerScope.GameHUDWindow() {
    val gameState by GameStateManager.gameState.collectAsState()
    val fps by PerformanceManager.fps.collectAsState()
    val frameTimeMs by PerformanceManager.frameTimeMs.collectAsState()
    val entityCount by PerformanceManager.entityCount.collectAsState()
    val newUnlocks by AchievementManager.newUnlocks.collectAsState()
    val settings by SettingsManager.settings.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val navigator = LocalSpatialNavigator.current
    val themeColor = AppTheme.primaryFor(gameState.mode)

    PicoTheme {
        Box(
            modifier = Modifier
                .windowConstraints(minWidth = 420.dp, minHeight = 220.dp)
                .fillMaxSize()
                .background(Color.Transparent)
                .padding(20.dp),
        ) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                when (gameState.phase) {
                    GamePhase.Ready -> ReadyPanel(
                        mode = gameState.mode,
                        totalTargets = gameState.totalTargets,
                        onStart = { GameStateManager.startGame() },
                    )
                    GamePhase.Playing -> PlayingPanel(
                        mode = gameState.mode,
                        progress = gameState.progressPercent,
                    )
                    GamePhase.Finished -> FinishedPanel(
                        gameState = gameState,
                        onReplay = { GameStateManager.reset() },
                        onBackToLobby = {
                            scope.launch {
                                navigator.closeWindowContainer("HUD")
                                context.openWindowContainer("Welcome")
                                WelcomeController.reset()
                            }
                        },
                    )
                    else -> {}
                }

                HandGestureHint(gameState)
                AchievementToast(newUnlocks)

                if (settings.showPerfHud) {
                    Text(
                        text = "FPS $fps | ${String.format("%.1f", frameTimeMs)}ms | Entities $entityCount",
                        fontSize = 14.sp,
                        color = Color.White.copy(alpha = 0.5f),
                    )
                }
            }

            if (gameState.phase == GamePhase.Playing) {
                CircularTimer(
                    modifier = Modifier.align(Alignment.TopEnd),
                    elapsedSeconds = gameState.elapsedSeconds,
                    themeColor = themeColor,
                    mode = gameState.mode,
                )
            }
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
            .size(96.dp)
            .drawBehind {
                drawCircle(
                    color = Color.White.copy(alpha = 0.10f),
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
                fontSize = 22.sp,
                color = Color.White,
            )
            Text(
                text = modeShortLabel(mode),
                fontSize = 12.sp,
                color = themeColor,
            )
        }
    }
}

@Composable
private fun ReadyPanel(
    mode: AppMode,
    totalTargets: Int,
    onStart: () -> Unit,
) {
    val themeColor = AppTheme.primaryFor(mode)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = modeReadyLabel(mode, totalTargets),
            fontSize = 26.sp,
            color = Color.White,
        )
        Text(
            text = "捏合右手或点击按钮开始",
            fontSize = 18.sp,
            color = Color.White.copy(alpha = 0.6f),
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
    }
}

@Composable
private fun PlayingPanel(
    mode: AppMode,
    progress: Int,
) {
    val themeColor = AppTheme.primaryFor(mode)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "$progress%",
            fontSize = 72.sp,
            color = themeColor,
        )
        Text(
            text = modeProgressLabel(mode),
            fontSize = 20.sp,
            color = Color.White.copy(alpha = 0.7f),
        )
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

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "完成",
            fontSize = 44.sp,
            color = themeColor,
        )
        Text(
            text = "${gameState.progressPercent}%  |  ${formatElapsed(gameState.elapsedSeconds)}",
            fontSize = 28.sp,
            color = Color.White,
        )
        if (gameState.mode != AppMode.Furniture) {
            Text(
                text = "${String.format("%.1f", calories)} kcal  |  +${gameState.xpGained} XP",
                fontSize = 20.sp,
                color = Color.White.copy(alpha = 0.8f),
            )
        }
        if (muscles.isNotEmpty()) {
            Text(
                text = muscles.joinToString(" / ") { it.displayName },
                fontSize = 18.sp,
                color = AppTheme.secondaryFor(gameState.mode),
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = onReplay,
                colors = ButtonDefaults.buttonColors(
                    containerColor = themeColor,
                    contentColor = Color.White,
                ),
                size = ButtonDefaults.Regular,
            ) {
                Text(text = "再玩一次", fontSize = 22.sp)
            }
            Button(
                onClick = onBackToLobby,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White.copy(alpha = 0.12f),
                    contentColor = Color.White,
                ),
                size = ButtonDefaults.Regular,
            ) {
                Text(text = "返回大厅", fontSize = 22.sp)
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
        Text(text = it, fontSize = 18.sp, color = Color.White.copy(alpha = 0.6f))
    }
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
    AppMode.Furniture -> "摆家具"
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
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 12.dp),
        ) {
            Text(
                text = "新成就解锁",
                fontSize = 26.sp,
                color = AppTheme.organizePrimary,
            )
            newUnlocks.forEach { achievement ->
                Text(
                    text = "${achievement.title} - ${achievement.description}",
                    fontSize = 18.sp,
                    color = AppTheme.neutral,
                )
            }
        }
    }
}
