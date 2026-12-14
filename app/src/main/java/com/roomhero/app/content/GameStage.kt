package com.roomhero.app.content

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.pico.spatial.ui.platform.containers.closeWindowContainer
import com.pico.spatial.ui.platform.containers.openWindowContainer
import com.roomhero.app.manager.AchievementManager
import com.roomhero.app.manager.AppFlowController
import com.roomhero.app.manager.ChallengeManager
import com.roomhero.app.manager.DirtManager
import com.roomhero.app.manager.FeedbackManager
import com.roomhero.app.manager.FurnitureAnchorManager
import com.roomhero.app.manager.FurnitureManager
import com.roomhero.app.manager.HandTrackingManager
import com.roomhero.app.manager.MiniMapManager
import com.roomhero.app.manager.OrganizeManager
import com.roomhero.app.manager.PerformanceManager
import com.roomhero.app.manager.ProfileManager
import com.roomhero.app.manager.RewardManager
import com.roomhero.app.manager.RoomBaselineManager
import com.roomhero.app.manager.RoomScanManager
import com.roomhero.app.manager.RoomSurfaceManager
import com.roomhero.app.manager.ScanEffectManager
import com.roomhero.app.manager.SpatialPermissionManager
import com.roomhero.app.manager.StainAssetManager
import com.roomhero.app.manager.SurpriseEventManager
import com.roomhero.app.manager.VacuumManager
import com.roomhero.app.manager.VacuumTrailManager
import com.roomhero.app.model.PlayMode
import com.roomhero.app.model.SessionChecklist
import com.roomhero.app.viewmodel.AppMode
import com.roomhero.app.viewmodel.GamePhase
import com.roomhero.app.viewmodel.GameStateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Composable
fun GameStage() {
    val sessionId by GameStateManager.sessionId.collectAsState()
    val flowStage by AppFlowController.stage.collectAsState()
    val gameState by GameStateManager.gameState.collectAsState()
    val backgroundScanning by RoomScanManager.isScanning.collectAsState()
    var hasPaused by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val navigator = LocalSpatialNavigator.current
    val context = LocalContext.current

    // 空间数据权限：未授权时平面检测/空间网格不会返回任何锚点
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        SpatialPermissionManager.logResult(SpatialPermissionManager.SPATIAL_DATA, granted)
        if (AppFlowController.stage.value == AppFlowController.Stage.CharacterSelect) {
            // 应用刚启动时的自动扫描：只更新房间数据，不打断当前的流程
            startBackgroundScan()
        } else {
            // 无论授权与否都继续扫描：被拒绝时以虚拟地面兜底，保证流程可完成
            startRoomScan()
        }
    }

    // 进入应用即自动扫描空间：不用等用户创建完角色再去手动扫描，
    // 打开应用的同时后台就把房间扫好，用户环视几秒即可完成。
    LaunchedEffect(Unit) {
        if (!RoomScanManager.hasScan()) {
            if (SpatialPermissionManager.needsSpatialData(context)) {
                permissionLauncher.launch(SpatialPermissionManager.SPATIAL_DATA)
            } else {
                startBackgroundScan()
            }
        }
    }

    // 模式切换时显示过渡画面（首次启动不触发）
    LaunchedEffect(sessionId) {
        if (sessionId > 0 && flowStage == AppFlowController.Stage.Game) {
            navigator.openWindowContainer("Transition")
        }
    }

    // 根据全局流程阶段切换窗口与状态
    LaunchedEffect(flowStage) {
        when (flowStage) {
            AppFlowController.Stage.CharacterSelect -> {
                navigator.closeWindowContainer("HUD")
                navigator.closeWindowContainer("Welcome")
                navigator.closeWindowContainer("ModeConfig")
                navigator.openWindowContainer("CharacterSelect")
            }
            AppFlowController.Stage.RoomScan -> {
                navigator.closeWindowContainer("CharacterSelect")
                navigator.closeWindowContainer("Welcome")
                navigator.openWindowContainer("HUD")
                if (!RoomScanManager.hasScan()) {
                    GameStateManager.startScanning()
                    // 平面检测/空间网格依赖运行时权限 SPATIAL_DATA：
                    // 未授权时系统不会下发任何环境锚点，必须先取得授权再扫描。
                    if (SpatialPermissionManager.needsSpatialData(context)) {
                        permissionLauncher.launch(SpatialPermissionManager.SPATIAL_DATA)
                    } else {
                        startRoomScan()
                    }
                } else {
                    AppFlowController.onRoomScanFinished()
                }
            }
            AppFlowController.Stage.Lobby -> {
                navigator.closeWindowContainer("CharacterSelect")
                navigator.closeWindowContainer("HUD")
                navigator.closeWindowContainer("ModeConfig")
                navigator.openWindowContainer("Welcome")
            }
            AppFlowController.Stage.ModeConfig -> {
                // ModeConfig 与 Lobby 共用 Welcome 窗口，由 WelcomeWindow 内部状态管理
                navigator.closeWindowContainer("HUD")
                navigator.openWindowContainer("Welcome")
            }
            AppFlowController.Stage.Game -> {
                navigator.closeWindowContainer("Welcome")
                navigator.closeWindowContainer("ModeConfig")
                navigator.openWindowContainer("HUD")
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> hasPaused = true
                Lifecycle.Event.ON_RESUME -> {
                    if (hasPaused) {
                        hasPaused = false
                        GameStateManager.restartSession()
                    }
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (gameState.phase == GamePhase.Scanning) {
        // 扫描阶段：渲染 3D 扫描特效（扩散光环 + 扫描射线 + 真实扫描点）
        ScanningStage()
        return
    }
    // 应用启动时的后台扫描：同样展示 3D 扫描特效，但不影响角色选择流程
    if (backgroundScanning && flowStage == AppFlowController.Stage.CharacterSelect) {
        ScanningStage()
        return
    }
    if (flowStage == AppFlowController.Stage.Game) {
        key(sessionId) {
            MainStageContent()
        }
    }
}

/**
 * 执行房间扫描，并在结束后回到大厅。
 *
 * 扫描为挂起流程，需在协程中调用；这里统一封装，避免重复的协程管理代码。
 */
private fun startRoomScan() {
    GameStateManager.startScanning()
    CoroutineScope(Dispatchers.Main).launch {
        RoomScanManager.scan()
        GameStateManager.setReady(0)
        AppFlowController.onRoomScanFinished()
    }
}

/**
 * 应用启动时的后台扫描。
 *
 * 只更新房间扫描结果（小地图底图、平面/网格缓存），不改变当前应用流程，
 * 用户仍然停留在角色选择界面，可以边创建角色边环视房间。
 */
private fun startBackgroundScan() {
    CoroutineScope(Dispatchers.Main).launch {
        RoomScanManager.scan()
    }
}

/**
 * 扫描阶段的空间舞台：地面扫描光环、旋转扫描射线与真实扫描点。
 */
@Composable
private fun ScanningStage() {
    SpatialView(
        update = { _, _ ->
            ScanEffectManager.update(AnimationDt)
            PerformanceManager.onFrame()
        },
        initial = { content, _ ->
            content.addEntity(ScanEffectManager.root)
            val surface = RoomSurfaceManager.awaitFloor(timeoutMillis = 5000L)
            ScanEffectManager.start(surface.position, surface.floorY)
        },
    )
}

@Composable
private fun MainStageContent() {
    val mode = GameStateManager.gameState.value.mode
    when (mode) {
        AppMode.Clean -> CleanModeStage()
        AppMode.Organize -> OrganizeModeStage()
        AppMode.Furniture -> FurnitureModeStage()
    }
}

private val AnimationDt = 1f / 60f

/**
 * 处理手部捏合“确认”事件。
 *
 * - Ready 阶段：捏合 = 开始游戏
 * - Playing 阶段：仅家具模式且正抓取时，捏合 = 放下家具
 * - Finished 阶段：捏合 = 再玩一次
 */
private fun processHandClick() {
    if (!HandTrackingManager.onPinchDown) return

    val state = GameStateManager.gameState.value
    when (state.phase) {
        GamePhase.Ready -> GameStateManager.startGame()
        GamePhase.Playing -> {
            if (state.mode == AppMode.Furniture && FurnitureManager.isGrabbing()) {
                FurnitureManager.release()
            }
        }
        GamePhase.Finished -> GameStateManager.reset()
        else -> {}
    }
}

@Composable
private fun CleanModeStage() {
    SpatialView(
        update = { _, _ ->
            processHandClick()
            PerformanceManager.onFrame()
            FeedbackManager.updateAnimations(AnimationDt)
            RewardManager.update(AnimationDt)
            VacuumTrailManager.update(AnimationDt)
        },
        initial = { content, _ ->
            content.addEntity(DirtManager.root)
            content.addEntity(VacuumManager.root)
            content.addEntity(VacuumTrailManager.root)
            content.addEntity(RewardManager.root)

            // 若已从 Welcome Space 完成配置（phase 为 Ready 或更后），则跳过配置等待。
            if (GameStateManager.gameState.value.phase == GamePhase.Config) {
                GameStateManager.enterConfig()
                while (GameStateManager.gameState.value.phase == GamePhase.Config) {
                    delay(100)
                }
            }

            // 开始扫描并生成污渍
            val config = GameStateManager.gameState.value.cleaningConfig
            val surface = RoomSurfaceManager.awaitFloor(timeoutMillis = 5000L)
            HandTrackingManager.start()
            VacuumManager.start(config.primaryTool)
            VacuumTrailManager.setTool(config.primaryTool)

            // 预加载本次需要的 Tripo 污渍模型；失败或超时时使用程序化 fallback
            val stainTypes = config.tasks.map { it.stainType }.toSet()
            val stainMeshes = if (stainTypes.isNotEmpty()) {
                StainAssetManager.preload(stainTypes, timeoutMs = 12_000L)
            } else {
                emptyMap()
            }
            DirtManager.spawnWithConfig(surface, config, stainMeshes = stainMeshes)
            // 锚点失效：家具被挪动/移除时销毁对应污渍，避免悬空（简洁版，不重建）
            RoomSurfaceManager.onAnchorInvalidated = { uuid -> DirtManager.onAnchorInvalidated(uuid) }
            ProfileManager.startSession(
                mode = AppMode.Clean,
                tool = config.primaryTool,
                stain = config.tasks.firstOrNull()?.stainType,
            )
            GameStateManager.setReady(DirtManager.totalCount())
            GameStateManager.startGame()
            SurpriseEventManager.startSession()

            coroutineScope {
                launch {
                    while (isActive) {
                        val state = GameStateManager.gameState.value
                        if (state.isPlaying) {
                            val vacuumPos = VacuumManager.currentPosition

                            // 自动根据光标附近污渍所属区域切换对应工具
                            val nearestZone = DirtManager.nearestZone(vacuumPos, radius = 0.6f)
                            val desiredTool = nearestZone?.let { config.toolForZone(it) }
                            if (desiredTool != null && desiredTool != VacuumManager.currentTool()) {
                                VacuumManager.switchTool(desiredTool)
                                VacuumTrailManager.setTool(desiredTool)
                                ProfileManager.updateCurrentTool(desiredTool)
                            }

                            VacuumTrailManager.spawn(vacuumPos)

                            // 更新清洁指引：把最近的污渍标记出来，告诉用户对准哪里
                            DirtManager.updateGuide(vacuumPos)

                            // 渐进式清洁：工具必须持续作用在同一处污渍上才会清干净，
                            // 因此这里传入本帧的时间步长，让进度按"停留时间"累积。
                            val cleaned = DirtManager.cleanAt(
                                vacuumPos,
                                radius = 0.32f,
                                tool = VacuumManager.currentTool(),
                                dtSeconds = 0.05f,
                            )
                            if (cleaned > 0) {
                                val combo = DirtManager.currentCombo()
                                var scorePerStain = 10 + (combo - 1) * 3
                                // 意外事件「手感火热」：连击奖励翻倍
                                if (SurpriseEventManager.comboBoostActive()) scorePerStain *= 2
                                GameStateManager.addScoreWithMultiplier(cleaned, scorePerStain)
                                ProfileManager.addActivityCalories(cleaned, AppMode.Clean)
                                if (DirtManager.remainingCount() == 0) {
                                    if (state.playMode == PlayMode.FREE) {
                                        // 自由模式：清完不结束，原地补充一批继续解压
                                        DirtManager.respawnForFreeMode()
                                    } else {
                                        GameStateManager.finishGame()
                                    }
                                }
                            }
                            // 整体清洁度（含正在清洁中的部分进度）
                            GameStateManager.setCleanPercent(DirtManager.cleanlinessPercent())
                            // 刷新本局任务清单（按区域逐项打勾）
                            if (state.mode == AppMode.Clean) {
                                GameStateManager.setChecklist(
                                    SessionChecklist.build(
                                        config = config,
                                        totalByZone = DirtManager.spawnedByZone(),
                                        remainingByZone = DirtManager.remainingByZone(),
                                    ),
                                )
                            }
                        }
                        delay(50)
                    }
                }

                launch {
                    while (isActive) {
                        val previous = GameStateManager.gameState.value
                        if (previous.isPlaying) {
                            delay(1000)
                            GameStateManager.tick()
                            // 意外事件：仅清洁职业模式触发，效果为加分/扣分（不改动污渍本身）
                            if (previous.mode == AppMode.Clean && previous.playMode == PlayMode.CAREER) {
                                SurpriseEventManager.tick()?.let { event ->
                                    if (event.scoreDelta != 0) {
                                        GameStateManager.addScoreWithMultiplier(1, event.scoreDelta)
                                    }
                                }
                            }
                            ProfileManager.tickCalories(
                                mode = AppMode.Clean,
                                tool = VacuumManager.currentTool(),
                                stain = config.tasks.firstOrNull()?.stainType,
                            )
                            val current = GameStateManager.gameState.value
                            if (!previous.isFinished && current.isFinished) {
                                FeedbackManager.playFinish(VacuumManager.currentPosition)
                                RewardManager.prepare(
                                    score = current.score,
                                    progress = current.progressPercent,
                                    hmdPosition = VacuumManager.currentPosition,
                                    floorY = surface.floorY,
                                )
                                ProfileManager.finishSession(
                                    mode = AppMode.Clean,
                                    score = current.score,
                                    progressPercent = current.progressPercent,
                                    elapsedSeconds = current.elapsedSeconds,
                                    xpGained = current.xpGained,
                                )
                                AchievementManager.onGameFinished(
                                    mode = AppMode.Clean,
                                    score = current.score,
                                    progressPercent = current.progressPercent,
                                    elapsedSeconds = current.elapsedSeconds,
                                    completedCount = current.completedTargets,
                                )
                                ChallengeManager.onDirtCleaned(current.completedTargets)
                                ChallengeManager.onGameFinished(AppMode.Clean)
                            }
                        } else {
                            delay(100)
                        }
                    }
                }
            }

            DirtManager.reset()
            VacuumManager.stop()
            VacuumTrailManager.reset()
            HandTrackingManager.stop()
            RewardManager.reset()
            RoomSurfaceManager.onAnchorInvalidated = null
            RoomSurfaceManager.stop()
        }
    )
}

@Composable
private fun OrganizeModeStage() {
    SpatialView(
        update = { _, _ ->
            processHandClick()
            PerformanceManager.onFrame()
            FeedbackManager.updateAnimations(AnimationDt)
            RewardManager.update(AnimationDt)
        },
        initial = { content, _ ->
            content.addEntity(OrganizeManager.root)
            content.addEntity(VacuumManager.root)
            content.addEntity(RewardManager.root)

            // 若已从 Welcome Space 完成配置，则跳过配置等待。
            if (GameStateManager.gameState.value.phase == GamePhase.Config) {
                GameStateManager.enterConfig()
                while (GameStateManager.gameState.value.phase == GamePhase.Config) {
                    delay(100)
                }
            }

            // 如果没有整洁基线，先扫描并保存
            val baseline = RoomBaselineManager.loadBaseline()
            if (baseline == null) {
                RoomBaselineManager.scanAndSaveBaseline()
            }

            // 3. 检测乱放物品并生成整理任务
            val surface = RoomSurfaceManager.awaitTable(timeoutMillis = 5000L)
            val misplaced = RoomBaselineManager.detectMisplacedItems()
            if (misplaced.isNotEmpty()) {
                OrganizeManager.spawnFromBaseline(misplaced)
            } else {
                OrganizeManager.spawnItems(surface)
            }

            HandTrackingManager.start()
            VacuumManager.start()
            ProfileManager.startSession(mode = AppMode.Organize)
            GameStateManager.setReady(OrganizeManager.totalCount())
            GameStateManager.startGame()

            coroutineScope {
                launch {
                    while (isActive) {
                        val state = GameStateManager.gameState.value
                        if (state.isPlaying) {
                            val cursorPos = VacuumManager.currentPosition
                            val organized = OrganizeManager.checkPlacement(cursorPos)
                            if (organized > 0) {
                                val combo = OrganizeManager.currentCombo()
                                val xp = organized * (15 + (combo - 1) * 5)
                                GameStateManager.addScore(organized)
                                GameStateManager.addXp(xp)
                                ProfileManager.addActivityCalories(organized, AppMode.Organize)
                                if (OrganizeManager.remainingCount() == 0) {
                                    GameStateManager.finishGame()
                                }
                            }
                        }
                        delay(50)
                    }
                }

                launch {
                    while (isActive) {
                        val previous = GameStateManager.gameState.value
                        if (previous.isPlaying) {
                            delay(1000)
                            GameStateManager.tick()
                            ProfileManager.tickCalories(mode = AppMode.Organize)
                            val current = GameStateManager.gameState.value
                            if (!previous.isFinished && current.isFinished) {
                                FeedbackManager.playFinish(VacuumManager.currentPosition)
                                RewardManager.prepare(
                                    score = current.score,
                                    progress = current.progressPercent,
                                    hmdPosition = VacuumManager.currentPosition,
                                    floorY = surface.position.y,
                                )
                                ProfileManager.finishSession(
                                    mode = AppMode.Organize,
                                    score = current.score,
                                    progressPercent = current.progressPercent,
                                    elapsedSeconds = current.elapsedSeconds,
                                    xpGained = current.xpGained,
                                )
                                AchievementManager.onGameFinished(
                                    mode = AppMode.Organize,
                                    score = current.score,
                                    progressPercent = current.progressPercent,
                                    elapsedSeconds = current.elapsedSeconds,
                                    completedCount = current.completedTargets,
                                )
                                ChallengeManager.onItemsOrganized(current.completedTargets)
                                ChallengeManager.onGameFinished(AppMode.Organize)
                            }
                        } else {
                            delay(100)
                        }
                    }
                }
            }

            OrganizeManager.reset()
            VacuumManager.stop()
            HandTrackingManager.stop()
            RewardManager.reset()
            RoomSurfaceManager.stop()
        }
    )
}


@Composable
private fun FurnitureModeStage() {
    SpatialView(
        update = { _, _ ->
            processHandClick()
            PerformanceManager.onFrame()
            FeedbackManager.updateAnimations(AnimationDt)
            RewardManager.update(AnimationDt)
        },
        initial = { content, _ ->
            content.addEntity(FurnitureManager.root)
            content.addEntity(VacuumManager.root)
            content.addEntity(RewardManager.root)

            val surface = RoomSurfaceManager.awaitFloor(timeoutMillis = 5000L)
            val savedLayout = FurnitureAnchorManager.loadLayout()
            FurnitureManager.spawnFurniture(surface, savedLayout)
            HandTrackingManager.start()
            VacuumManager.start()
            ProfileManager.startSession(mode = AppMode.Furniture)
            GameStateManager.setReady(0)
            GameStateManager.startGame()

            coroutineScope {
                launch {
                    while (isActive) {
                        val state = GameStateManager.gameState.value
                        if (state.isPlaying) {
                            val cursorPos = VacuumManager.currentPosition
                            FurnitureManager.checkDrag(cursorPos)
                        }
                        delay(50)
                    }
                }

                launch {
                    while (isActive) {
                        val previous = GameStateManager.gameState.value
                        if (previous.isPlaying) {
                            delay(1000)
                            GameStateManager.tick()
                            ProfileManager.tickCalories(mode = AppMode.Furniture)
                            val current = GameStateManager.gameState.value
                            if (!previous.isFinished && current.isFinished) {
                                FeedbackManager.playFinish(VacuumManager.currentPosition)
                                FurnitureAnchorManager.saveLayout(FurnitureManager.snapshot())
                                AchievementManager.onFurnitureLayoutSaved()
                                ChallengeManager.onLayoutSaved()
                                ChallengeManager.onGameFinished(AppMode.Furniture)
                                ProfileManager.finishSession(
                                    mode = AppMode.Furniture,
                                    score = current.score,
                                    progressPercent = current.progressPercent,
                                    elapsedSeconds = current.elapsedSeconds,
                                    xpGained = current.xpGained,
                                )
                                RewardManager.prepare(
                                    score = current.score,
                                    progress = current.progressPercent,
                                    hmdPosition = VacuumManager.currentPosition,
                                    floorY = surface.floorY,
                                )
                            }
                        } else {
                            delay(100)
                        }
                    }
                }
            }

            FurnitureManager.reset()
            VacuumManager.stop()
            HandTrackingManager.stop()
            RewardManager.reset()
            RoomSurfaceManager.stop()
        }
    )
}
