package com.roomhero.app.model

import kotlin.random.Random

/**
 * 清洁过程中的「意外事件」（借鉴《家务大冒险》的风险/惊喜设计）。
 *
 * 原本清洁是匀速、无变化的，久了会单调。这里加入小概率触发的事件：
 * - 正面：额外加分、连击奖励翻倍
 * - 负面：污渍"反弹"提示（仅视觉与分数惩罚，不真的增加污渍，避免破坏已清进度）
 *
 * 事件通过 [SurpriseEventEngine] 调度，产生 [ActiveEvent] 供 HUD 显示限时提示。
 */
enum class SurpriseEvent(
    val id: String,
    val title: String,
    val description: String,
    val isPositive: Boolean,
    /** 对分数的影响：正数加分、负数扣分（在触发瞬间结算）。 */
    val scoreDelta: Int,
    /** 提示持续秒数。 */
    val durationSeconds: Int,
) {
    BONUS_DROP("bonus_drop", "意外收获", "发现一枚金币！+30 分", true, 30, 3),
    COMBO_RUSH("combo_rush", "手感火热", "连击奖励翻倍 8 秒", true, 0, 8),
    DUST_BURST("dust_burst", "灰尘飞扬", "视线受阻，-10 分", false, -10, 3),
    SLIP("slip", "手滑了", "差点打翻水桶，-15 分", false, -15, 3),
}

/** 当前正在展示的事件提示。 */
data class ActiveEvent(
    val event: SurpriseEvent,
    val remainingSeconds: Int,
)

/**
 * 意外事件调度引擎（纯逻辑，便于单元测试）。
 *
 * 每隔 [checkIntervalSeconds] 判定一次，命中概率 [triggerChance]，
 * 避免过于频繁打扰玩家。事件效果由调用方按 [SurpriseEvent.scoreDelta] 结算。
 */
class SurpriseEventEngine(
    private val triggerChance: Float = 0.25f,
    private val checkIntervalSeconds: Int = 20,
    private val random: Random = Random.Default,
) {
    private var secondsSinceCheck = 0

    /**
     * 每次游戏 tick（1 秒）调用。返回本次是否触发了事件。
     */
    fun tick(): SurpriseEvent? {
        secondsSinceCheck++
        if (secondsSinceCheck < checkIntervalSeconds) return null
        secondsSinceCheck = 0
        if (random.nextFloat() >= triggerChance) return null
        return SurpriseEvent.entries[random.nextInt(SurpriseEvent.entries.size)]
    }

    /** 强制重置计时（新一局开始时调用）。 */
    fun reset() {
        secondsSinceCheck = 0
    }
}
