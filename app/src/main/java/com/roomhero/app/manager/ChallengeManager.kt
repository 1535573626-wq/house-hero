package com.roomhero.app.manager

import android.content.Context
import android.content.SharedPreferences
import com.roomhero.app.viewmodel.AppMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private const val PREFS_NAME = "house_hero_challenges"
private const val KEY_DATE = "challenge_date"
private const val KEY_PROGRESS_PREFIX = "challenge_progress_"

/**
 * 每日挑战类型。
 *
 * @param id 唯一标识
 * @param title 展示名称
 * @param description 任务描述
 * @param target 完成目标数量
 * @param metric 任务统计维度
 */
enum class ChallengeType(
    val id: String,
    val title: String,
    val description: String,
    val target: Int,
    val metric: ChallengeMetric,
) {
    CLEAN_20(
        "clean_20",
        "今日清洁",
        "清洁模式下累计清理 20 片彩带",
        20,
        ChallengeMetric.DirtCleaned,
    ),
    ORGANIZE_5(
        "organize_5",
        "今日整理",
        "整理模式下累计归位 5 件物品",
        5,
        ChallengeMetric.ItemsOrganized,
    ),
    PLAY_3_GAMES(
        "play_3",
        "今日活跃",
        "完成 3 局任意模式游戏",
        3,
        ChallengeMetric.GamesFinished,
    ),
    SPAWN_3_FURNITURE(
        "spawn_3_furniture",
        "空间规划",
        "在家具库生成 3 个模型",
        3,
        ChallengeMetric.FurnitureSpawned,
    ),
    SAVE_LAYOUT(
        "save_layout",
        "布局保存",
        "保存 1 次家具布局",
        1,
        ChallengeMetric.LayoutSaved,
    ),
}

enum class ChallengeMetric {
    DirtCleaned,
    ItemsOrganized,
    GamesFinished,
    FurnitureSpawned,
    LayoutSaved,
}

/**
 * 单个挑战的当前进度。
 */
data class ChallengeProgress(
    val type: ChallengeType,
    val current: Int,
    val isCompleted: Boolean,
)

/**
 * 每日挑战管理器。
 *
 * - 每天 0 点自动刷新进度
 * - 根据游戏事件累计进度
 * - 通过 [progress] Flow 供 UI 显示
 */
object ChallengeManager {

    private var prefs: SharedPreferences? = null

    private val _progress = MutableStateFlow<List<ChallengeProgress>>(emptyList())
    val progress: StateFlow<List<ChallengeProgress>> = _progress

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        refreshIfNewDay()
        _progress.value = loadProgress()
    }

    /**
     * 清洁模式下累计清理 [count] 片彩带时调用。
     */
    fun onDirtCleaned(count: Int) {
        addProgress(ChallengeMetric.DirtCleaned, count)
    }

    /**
     * 整理模式下累计归位 [count] 件物品时调用。
     */
    fun onItemsOrganized(count: Int) {
        addProgress(ChallengeMetric.ItemsOrganized, count)
    }

    /**
     * 任意模式游戏结束时调用。
     */
    fun onGameFinished(mode: AppMode) {
        addProgress(ChallengeMetric.GamesFinished, 1)
        if (mode == AppMode.Clean) {
            // 结算时已经把本局彩带数算进 Achievement，这里再补一次确保挑战能拿到实时数据
        }
    }

    /**
     * 从家具库生成模型时调用。
     */
    fun onFurnitureSpawned(count: Int = 1) {
        addProgress(ChallengeMetric.FurnitureSpawned, count)
    }

    /**
     * 保存家具布局时调用。
     */
    fun onLayoutSaved() {
        addProgress(ChallengeMetric.LayoutSaved, 1)
    }

    private fun addProgress(metric: ChallengeMetric, amount: Int) {
        refreshIfNewDay()
        val pref = prefs ?: return
        ChallengeType.entries
            .filter { it.metric == metric }
            .forEach { challenge ->
                val key = KEY_PROGRESS_PREFIX + challenge.id
                val current = pref.getInt(key, 0) + amount
                pref.edit().putInt(key, current).apply()
            }
        _progress.value = loadProgress()
    }

    private fun refreshIfNewDay() {
        val pref = prefs ?: return
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val savedDate = pref.getString(KEY_DATE, null)
        if (savedDate != today) {
            pref.edit().clear().putString(KEY_DATE, today).apply()
        }
    }

    private fun loadProgress(): List<ChallengeProgress> {
        val pref = prefs ?: return emptyList()
        return ChallengeType.entries.map { challenge ->
            val current = pref.getInt(KEY_PROGRESS_PREFIX + challenge.id, 0)
            ChallengeProgress(
                type = challenge,
                current = current.coerceAtMost(challenge.target),
                isCompleted = current >= challenge.target,
            )
        }
    }
}
