package com.roomhero.app.manager

import com.roomhero.app.viewmodel.AppMode
import com.roomhero.app.viewmodel.GameStateManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map

/**
 * Welcome Space 控制器。
 *
 * 由于 WelcomeWindow 在 [Main.kt] 中静态注册，无法直接持有 GameStage 的回调，
 * 因此通过单例状态机传递「用户已选择模式」事件。
 *
 * 流程：
 * 1. 用户在大厅选择模式 → [selectedMode]
 * 2. 自动播放该模式教程视频 → [videoWindowId]
 * 3. 用户关闭/跳过视频 → [dismissed] = true，进入游戏
 */
object WelcomeController {

    enum class Stage {
        Welcome,
        Video,
        Dismissed,
    }

    private val _stage = MutableStateFlow(Stage.Welcome)
    val stage: StateFlow<Stage> = _stage

    private val _selectedMode = MutableStateFlow<AppMode?>(null)
    val selectedMode: StateFlow<AppMode?> = _selectedMode

    private val _videoWindowId = MutableStateFlow<String?>(null)
    val videoWindowId: StateFlow<String?> = _videoWindowId

    private val _dismissed = MutableStateFlow(false)
    val dismissed: StateFlow<Boolean> = _dismissed

    /**
     * 用户在 Welcome Space 选择了模式，进入教程视频阶段。
     */
    fun selectMode(mode: AppMode) {
        GameStateManager.switchMode(mode)
        _selectedMode.value = mode
        _videoWindowId.value = videoWindowIdFor(mode)
        _stage.value = Stage.Video
    }

    /**
     * 用户看完/跳过教程视频，正式进入游戏。
     */
    fun dismiss() {
        _stage.value = Stage.Dismissed
        _videoWindowId.value = null
        _dismissed.value = true
    }

    /**
     * 重置 Welcome Space，下次启动重新显示。
     */
    fun reset() {
        _stage.value = Stage.Welcome
        _selectedMode.value = null
        _videoWindowId.value = null
        _dismissed.value = false
    }

    private fun videoWindowIdFor(mode: AppMode): String = when (mode) {
        AppMode.Clean -> "SpatialVideoClean"
        AppMode.Organize -> "SpatialVideoOrganize"
        AppMode.Furniture -> "SpatialVideoFurniture"
    }
}
