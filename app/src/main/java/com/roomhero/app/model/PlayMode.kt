package com.roomhero.app.model

/**
 * 游戏模式（借鉴《大力水冲》的职业模式 + 自由模式双轨设计）。
 *
 * - [CAREER] 职业模式：有目标、计时与 S/A/B/C/D 评级，是原本的默认玩法。
 * - [FREE] 自由模式：纯解压，不计时、不评级、污渍清完自动补充，随时可结束。
 */
enum class PlayMode(
    val id: String,
    val label: String,
    val description: String,
) {
    CAREER("career", "职业模式", "计时挑战，完成目标获得评级"),
    FREE("free", "自由模式", "无压力解压，污渍清完自动补充");

    companion object {
        fun fromId(id: String): PlayMode? = entries.find { it.id == id }
    }
}
