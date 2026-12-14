package com.roomhero.app.viewmodel

import com.roomhero.app.model.CleaningConfig
import com.roomhero.app.model.CleaningGrade
import com.roomhero.app.model.CleaningEvaluator
import com.roomhero.app.model.PlayMode
import com.roomhero.app.model.ChecklistItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * 应用模式。
 */
enum class AppMode {
    /** 清洁模式 */
    Clean,
    /** 整理模式 */
    Organize,
    /** 自由摆放家具模式 */
    Furniture,
}

/**
 * 游戏阶段。
 */
enum class GamePhase {
    /** 配置阶段：选择区域/污渍/工具 */
    Config,
    /** 初始/扫描中 */
    Scanning,
    /** 扫描完成，等待用户开始 */
    Ready,
    /** 游戏中 */
    Playing,
    /** 游戏结束 */
    Finished,
}

/**
 * 应用状态数据类。
 *
 * 同时支持清洁模式与整理模式。
 */
data class GameState(
    val mode: AppMode = AppMode.Clean,
    val phase: GamePhase = GamePhase.Config,
    val elapsedSeconds: Int = 0,
    val score: Int = 0,
    val totalTargets: Int = 0,
    val completedTargets: Int = 0,
    val cleaningConfig: CleaningConfig = CleaningConfig(),
    val xpGained: Int = 0,
    val baselineItemCount: Int = 0,
    /** 清洁模式下的整体清洁度（0~100），包含"正在清洁中的部分进度"。 */
    val cleanPercent: Int = 0,
    /** 结算评级（结束时计算）。 */
    val grade: CleaningGrade? = null,
    /** 游戏模式：职业模式计时评级，自由模式无压力解压。 */
    val playMode: PlayMode = PlayMode.CAREER,
) {
    val isPlaying: Boolean get() = phase == GamePhase.Playing
    val isFinished: Boolean get() = phase == GamePhase.Finished
    val progressPercent: Int
        get() = if (mode == AppMode.Clean && cleanPercent > 0) {
            cleanPercent
        } else if (totalTargets > 0) {
            completedTargets * 100 / totalTargets
        } else {
            0
        }
}

/**
 * 单例游戏状态管理器。
 *
 * 同时被空间舞台与 SpatialUI 窗口访问，作为共享状态源。
 */
object GameStateManager {
    private val _gameState = MutableStateFlow(GameState())
    val gameState: StateFlow<GameState> = _gameState

    private val _sessionId = MutableStateFlow(0)
    val sessionId: StateFlow<Int> = _sessionId

    /** 本局任务清单（按区域逐项打勾），由清洁循环刷新。 */
    private val _checklist = MutableStateFlow<List<ChecklistItem>>(emptyList())
    val checklist: StateFlow<List<ChecklistItem>> = _checklist

    fun setChecklist(items: List<ChecklistItem>) {
        _checklist.value = items
    }

    /**
     * 切换应用模式。切换后重置状态并触发 SpatialView 重建。
     */
    fun switchMode(mode: AppMode) {
        _gameState.value = GameState(mode = mode, phase = GamePhase.Config)
        restartSession()
    }

    /**
     * 从 Welcome Space 进入清洁模式，已在大厅完成配置。
     */
    fun prepareCleanMode(
        config: CleaningConfig,
        totalTargets: Int,
        playMode: PlayMode = PlayMode.CAREER,
    ) {
        _gameState.value = GameState(
            mode = AppMode.Clean,
            phase = GamePhase.Ready,
            elapsedSeconds = 0,
            totalTargets = totalTargets,
            cleaningConfig = config,
            playMode = playMode,
        )
        restartSession()
    }

    /** 切换清洁玩法模式（职业/自由）。 */
    fun setPlayMode(playMode: PlayMode) {
        _gameState.update { current -> current.copy(playMode = playMode) }
    }

    /**
     * 从 Welcome Space 进入整理模式，已在大厅完成基线处理。
     */
    fun prepareOrganizeMode(totalTargets: Int, baselineItemCount: Int = 0) {
        _gameState.value = GameState(
            mode = AppMode.Organize,
            phase = GamePhase.Ready,
            elapsedSeconds = 0,
            totalTargets = totalTargets,
            baselineItemCount = baselineItemCount,
        )
        restartSession()
    }

    /**
     * 从 Welcome Space 进入摆家具模式。
     */
    fun prepareFurnitureMode() {
        _gameState.value = GameState(
            mode = AppMode.Furniture,
            phase = GamePhase.Ready,
            elapsedSeconds = 0,
        )
        restartSession()
    }

    fun setReady(totalTargets: Int) {
        _gameState.update { current ->
            current.copy(
                phase = GamePhase.Ready,
                elapsedSeconds = 0,
                score = 0,
                totalTargets = totalTargets,
                completedTargets = 0,
                xpGained = 0,
                cleanPercent = 0,
                grade = null,
            )
        }
    }

    fun setCleaningConfig(config: CleaningConfig) {
        _gameState.update { current ->
            current.copy(cleaningConfig = config)
        }
    }

    fun enterConfig() {
        _gameState.update { current ->
            current.copy(phase = GamePhase.Config)
        }
    }

    /**
     * 进入房间扫描阶段。
     */
    fun startScanning() {
        _gameState.update { current ->
            current.copy(phase = GamePhase.Scanning)
        }
    }

    /**
     * 用户确认清洁配置后，从 Config 进入 Ready。
     */
    fun confirmCleaningConfig(totalTargets: Int) {
        _gameState.update { current ->
            current.copy(
                phase = GamePhase.Ready,
                elapsedSeconds = 0,
                score = 0,
                totalTargets = totalTargets,
                completedTargets = 0,
                xpGained = 0,
                cleanPercent = 0,
                grade = null,
            )
        }
    }

    /**
     * 整理模式确认配置（扫描基线或使用已有基线）后进入 Ready。
     */
    fun confirmOrganizeConfig(totalTargets: Int, baselineItemCount: Int = 0) {
        _gameState.update { current ->
            current.copy(
                phase = GamePhase.Ready,
                elapsedSeconds = 0,
                score = 0,
                totalTargets = totalTargets,
                completedTargets = 0,
                xpGained = 0,
                baselineItemCount = baselineItemCount,
            )
        }
    }

    /**
     * 增加本次会话经验值。
     */
    fun addXp(amount: Int) {
        _gameState.update { current ->
            current.copy(xpGained = current.xpGained + amount)
        }
    }

    fun startGame() {
        _gameState.update { current ->
            current.copy(phase = GamePhase.Playing)
        }
    }

    /**
     * 提前结束当前游戏（例如所有目标已完成）。
     */
    fun finishGame() {
        _gameState.update { current ->
            // 自由模式纯解压，不计时评级；职业模式的清洁模式才计算 S/A/B/C/D
            val grade = if (current.mode == AppMode.Clean && current.playMode == PlayMode.CAREER) {
                CleaningEvaluator.grade(
                    completed = current.completedTargets,
                    total = current.totalTargets,
                    elapsedSeconds = current.elapsedSeconds,
                )
            } else {
                null
            }
            current.copy(phase = GamePhase.Finished, grade = grade)
        }
    }

    /**
     * 更新清洁模式下的整体清洁度（0~100，含正在清洁中的部分进度）。
     */
    fun setCleanPercent(percent: Int) {
        _gameState.update { current ->
            if (current.cleanPercent == percent) current
            else current.copy(cleanPercent = percent.coerceIn(0, 100))
        }
    }

    /**
     * 完成 [count] 个目标，每个 +10 分。
     */
    fun addScore(count: Int) {
        addScoreWithMultiplier(count, 10)
    }

    /**
     * 完成 [count] 个目标，每个 [pointsPerItem] 分（支持连击加成）。
     */
    fun addScoreWithMultiplier(count: Int, pointsPerItem: Int) {
        _gameState.update { current ->
            current.copy(
                score = current.score + count * pointsPerItem,
                completedTargets = current.completedTargets + count,
            )
        }
    }

    /**
     * 正计时：每秒 +1，不限时。
     */
    fun tick() {
        _gameState.update { current ->
            current.copy(elapsedSeconds = current.elapsedSeconds + 1)
        }
    }

    fun reset() {
        _gameState.value = GameState()
        restartSession()
    }

    fun restartSession() {
        _sessionId.update { it + 1 }
    }
}
