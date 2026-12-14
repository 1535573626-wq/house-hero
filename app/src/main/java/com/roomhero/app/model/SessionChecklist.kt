package com.roomhero.app.model

/**
 * 本局任务清单（借鉴《家务大冒险》的 To-Do 清单驱动玩法）。
 *
 * 把玩家在配置阶段选的区域/污渍转成一张可视化清单，每项有独立的完成状态：
 * 清洁时随各区域剩余污渍数逐项打勾，全部完成时给一张「清单已完成」的结算提示。
 * 这让"清洁哪些地方"变成明确的目标列表，而不是笼统的一个百分比。
 */
data class ChecklistItem(
    val zone: CleaningZone,
    val stainType: StainType,
    val tool: CleaningTool,
    val total: Int,
    val remaining: Int,
) {
    val isDone: Boolean get() = remaining <= 0
    val cleaned: Int get() = (total - remaining).coerceAtLeast(0)
    val percent: Int get() = if (total <= 0) 100 else (cleaned * 100 / total).coerceIn(0, 100)
}

/** 清单计算器：把配置与当前进度合成清单项。纯逻辑，便于单元测试。 */
object SessionChecklist {

    /**
     * @param config 本局配置（区域/污渍/工具）
     * @param totalByZone 各区域实际生成的污渍数（面积换算后的真实值，作为分母）
     * @param remainingByZone 各区域当前剩余污渍数（来自 DirtManager）
     */
    fun build(
        config: CleaningConfig,
        totalByZone: Map<CleaningZone, Int>,
        remainingByZone: Map<CleaningZone, Int>,
    ): List<ChecklistItem> = config.tasks.map { task ->
        ChecklistItem(
            zone = task.zone,
            stainType = task.stainType,
            tool = task.tool,
            total = totalByZone[task.zone] ?: task.targetCount,
            remaining = remainingByZone[task.zone] ?: 0,
        )
    }

    /** 清单是否全部完成。 */
    fun allDone(items: List<ChecklistItem>): Boolean = items.isNotEmpty() && items.all { it.isDone }

    /** 已完成项数。 */
    fun doneCount(items: List<ChecklistItem>): Int = items.count { it.isDone }
}
