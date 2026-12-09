package com.roomhero.app.manager

import com.roomhero.app.viewmodel.AppMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Welcome Space 控制器。
 *
 * 由于 WelcomeWindow 在 [Main.kt] 中静态注册，无法直接持有 GameStage 的回调，
 * 因此通过单例状态机传递「用户已选择模式」事件。
 *
 * 流程：
 * 1. 用户在大厅选择模式 → [selectedMode]
 * 2. 直接关闭大厅进入游戏（已去掉教程视频）
 */
object WelcomeController {

    enum class Stage {
        Welcome,
        Dismissed,
    }

    private val _stage = MutableStateFlow(Stage.Welcome)
    val stage: StateFlow<Stage> = _stage

    private val _selectedMode = MutableStateFlow<AppMode?>(null)
    val selectedMode: StateFlow<AppMode?> = _selectedMode

    private val _dismissed = MutableStateFlow(false)
    val dismissed: StateFlow<Boolean> = _dismissed

    /**
     * 用户在 Welcome Space 完成配置并选择模式，直接进入游戏。
     * 游戏状态已由 WelcomeWindow 通过 GameStateManager.prepareXxxMode 设置好。
     */
    fun selectMode(mode: AppMode) {
        _selectedMode.value = mode
        _stage.value = Stage.Dismissed
        _dismissed.value = true
    }

    /**
     * 重置 Welcome Space，下次启动重新显示。
     */
    fun reset() {
        _stage.value = Stage.Welcome
        _selectedMode.value = null
        _dismissed.value = false
    }
}
