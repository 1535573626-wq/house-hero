package com.roomhero.app.manager

import com.roomhero.app.model.ActiveEvent
import com.roomhero.app.model.SurpriseEvent
import com.roomhero.app.model.SurpriseEventEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 意外事件管理器：在清洁模式每秒 tick 中调度事件，并维护限时提示的倒计时。
 *
 * 事件分数由 [GameStateManager] 结算；这里只负责"触发什么、显示多久"。
 */
object SurpriseEventManager {

    private var engine = SurpriseEventEngine()
    private val _activeEvent = MutableStateFlow<ActiveEvent?>(null)
    val activeEvent: StateFlow<ActiveEvent?> = _activeEvent

    /** 连击奖励翻倍事件是否正在生效（COMBO_RUSH 提示未过期）。 */
    fun comboBoostActive(): Boolean =
        _activeEvent.value?.event == com.roomhero.app.model.SurpriseEvent.COMBO_RUSH

    /** 新一局开始：重置调度器与当前提示。 */
    fun startSession() {
        engine = SurpriseEventEngine()
        _activeEvent.value = null
    }

    /**
     * 游戏每秒 tick 时调用。
     * @return 本次触发的事件（供调用方结算分数）；无触发返回 null。
     */
    fun tick(): SurpriseEvent? {
        // 先递减正在显示的提示
        val current = _activeEvent.value
        if (current != null) {
            val remaining = current.remainingSeconds - 1
            _activeEvent.value = if (remaining > 0) current.copy(remainingSeconds = remaining) else null
        }
        return engine.tick()?.also { triggered ->
            _activeEvent.value = ActiveEvent(triggered, triggered.durationSeconds)
        }
    }
}
