package com.roomhero.app.manager

import com.roomhero.app.viewmodel.AppMode
import com.roomhero.app.viewmodel.GameStateManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Welcome Space 控制器。
 *
 * 由于 WelcomeWindow 在 [Main.kt] 中静态注册，无法直接持有 GameStage 的回调，
 * 因此通过单例状态机传递「用户已选择模式」事件。
 */
object WelcomeController {
    private val _dismissed = MutableStateFlow(false)
    val dismissed: StateFlow<Boolean> = _dismissed

    /**
     * 用户在 Welcome Space 选择了模式。
     */
    fun selectMode(mode: AppMode) {
        GameStateManager.switchMode(mode)
        _dismissed.value = true
    }

    /**
     * 重置 Welcome Space，下次启动重新显示。
     */
    fun reset() {
        _dismissed.value = false
    }
}
