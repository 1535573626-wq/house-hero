package com.roomhero.app.manager

import android.content.Context
import android.content.SharedPreferences
import com.roomhero.app.model.CleaningTool
import com.roomhero.app.model.StainType
import com.roomhero.app.viewmodel.AppMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private const val PREFS_NAME = "house_hero_profile"
private const val KEY_TOTAL_CALORIES = "total_calories"
private const val KEY_TOTAL_CLEAN_TIME = "total_clean_time_seconds"
private const val KEY_TOTAL_ORGANIZE_TIME = "total_organize_time_seconds"
private const val KEY_TOTAL_FURNITURE_TIME = "total_furniture_time_seconds"
private const val KEY_SESSION_HISTORY = "session_history"
private const val KEY_BODY_WEIGHT_KG = "body_weight_kg"
private const val KEY_TOTAL_XP = "total_xp"

const val DEFAULT_BODY_WEIGHT_KG = 65f
private const val MET_CLEAN_VACUUM = 3.5f
private const val MET_CLEAN_MOP = 4.0f
private const val MET_CLEAN_CLOTH = 2.5f
private const val MET_ORGANIZE = 3.0f
private const val MET_FURNITURE = 3.5f

/**
 * 锻炼到的肌肉群。
 */
enum class MuscleGroup(val displayName: String, val emoji: String) {
    ARMS("手臂", "💪"),
    SHOULDERS("肩膀", "🙆"),
    BACK("背部", "🦍"),
    CORE("核心", "🧘"),
    LEGS("腿部", "🦵"),
}

/**
 * 单条锻炼记录。
 */
data class WorkoutSession(
    val id: String,
    val mode: AppMode,
    val startedAt: Long,
    val durationSeconds: Int,
    val calories: Float,
    val score: Int,
    val progressPercent: Int,
    val muscleGroups: Set<MuscleGroup>,
    val xpGained: Int,
)

/**
 * 用户健身档案。
 *
 * 借鉴健身环思路：把每次清洁/整理/搬家具变成一次锻炼记录，
 * 累计卡路里、锻炼时长、使用到的肌肉群，并保留历史。
 */
object ProfileManager {

    private var prefs: SharedPreferences? = null

    private val _profile = MutableStateFlow(ProfileSnapshot())
    val profile: StateFlow<ProfileSnapshot> = _profile

    private val _currentSessionCalories = MutableStateFlow(0f)
    val currentSessionCalories: StateFlow<Float> = _currentSessionCalories

    private val _currentSessionMuscles = MutableStateFlow<Set<MuscleGroup>>(emptySet())
    val currentSessionMuscles: StateFlow<Set<MuscleGroup>> = _currentSessionMuscles

    private var currentSessionStartAt: Long = 0L
    private var currentSessionMode: AppMode? = null

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        refresh()
    }

    /**
     * 开始一次锻炼记录。
     */
    fun startSession(mode: AppMode, tool: CleaningTool? = null, stain: StainType? = null) {
        currentSessionStartAt = System.currentTimeMillis()
        currentSessionMode = mode
        _currentSessionCalories.value = 0f
        _currentSessionMuscles.value = muscleGroupsFor(mode, tool, stain)
    }

    /**
     * 清洁过程中切换工具时更新当前会话的肌肉群与 MET 参考。
     */
    fun updateCurrentTool(tool: CleaningTool, stain: StainType? = null) {
        _currentSessionMuscles.value = muscleGroupsFor(AppMode.Clean, tool, stain)
    }

    /**
     * 实时更新当前会话卡路里（每秒调用一次）。
     */
    fun tickCalories(mode: AppMode, tool: CleaningTool? = null, stain: StainType? = null) {
        val met = metFor(mode, tool, stain)
        val weightKg = prefs?.getFloat(KEY_BODY_WEIGHT_KG, DEFAULT_BODY_WEIGHT_KG) ?: DEFAULT_BODY_WEIGHT_KG
        // 卡路里 = MET * 体重(kg) * 时间(h)
        val caloriesPerSecond = met * weightKg / 3600f
        _currentSessionCalories.value += caloriesPerSecond
        if (_currentSessionMuscles.value.isEmpty()) {
            _currentSessionMuscles.value = muscleGroupsFor(mode, tool, stain)
        }
    }

    /**
     * 额外根据清洁/整理数量追加卡路里奖励（例如每清理一处污渍 +0.5kcal）。
     */
    fun addActivityCalories(count: Int, mode: AppMode) {
        val perUnit = when (mode) {
            AppMode.Clean -> 0.4f
            AppMode.Organize -> 0.6f
            AppMode.Furniture -> 0.5f
        }
        _currentSessionCalories.value += count * perUnit
    }

    /**
     * 结束当前会话并持久化。
     */
    fun finishSession(
        mode: AppMode,
        score: Int,
        progressPercent: Int,
        elapsedSeconds: Int,
        xpGained: Int,
    ) {
        val pref = prefs ?: return
        val calories = _currentSessionCalories.value.coerceAtLeast(0f)
        val muscles = _currentSessionMuscles.value

        val session = WorkoutSession(
            id = UUID.randomUUID().toString(),
            mode = mode,
            startedAt = currentSessionStartAt,
            durationSeconds = elapsedSeconds,
            calories = calories,
            score = score,
            progressPercent = progressPercent,
            muscleGroups = muscles,
            xpGained = xpGained,
        )

        pref.edit()
            .putFloat(KEY_TOTAL_CALORIES, pref.getFloat(KEY_TOTAL_CALORIES, 0f) + calories)
            .putInt(KEY_TOTAL_XP, pref.getInt(KEY_TOTAL_XP, 0) + xpGained)
            .apply()

        when (mode) {
            AppMode.Clean -> pref.edit()
                .putInt(KEY_TOTAL_CLEAN_TIME, pref.getInt(KEY_TOTAL_CLEAN_TIME, 0) + elapsedSeconds)
                .apply()
            AppMode.Organize -> pref.edit()
                .putInt(KEY_TOTAL_ORGANIZE_TIME, pref.getInt(KEY_TOTAL_ORGANIZE_TIME, 0) + elapsedSeconds)
                .apply()
            AppMode.Furniture -> pref.edit()
                .putInt(KEY_TOTAL_FURNITURE_TIME, pref.getInt(KEY_TOTAL_FURNITURE_TIME, 0) + elapsedSeconds)
                .apply()
        }

        saveSession(session)
        refresh()

        _currentSessionCalories.value = 0f
        _currentSessionMuscles.value = emptySet()
        currentSessionMode = null
    }

    /**
     * 设置用户体重，用于更准确的卡路里估算。
     */
    fun setBodyWeightKg(weight: Float) {
        prefs?.edit()?.putFloat(KEY_BODY_WEIGHT_KG, weight)?.apply()
        refresh()
    }

    /**
     * 返回历史记录，最近 30 条。
     */
    fun loadHistory(): List<WorkoutSession> {
        val pref = prefs ?: return emptyList()
        val json = pref.getString(KEY_SESSION_HISTORY, null) ?: return emptyList()
        val list = mutableListOf<WorkoutSession>()
        val array = JSONArray(json)
        for (i in 0 until array.length()) {
            list.add(parseSession(array.getJSONObject(i)))
        }
        return list.reversed().take(30)
    }

    private fun saveSession(session: WorkoutSession) {
        val pref = prefs ?: return
        val current = loadHistory().toMutableList()
        current.add(0, session)
        val array = JSONArray()
        current.take(50).reversed().forEach { array.put(it.toJson()) }
        pref.edit().putString(KEY_SESSION_HISTORY, array.toString()).apply()
    }

    private fun refresh() {
        val pref = prefs ?: return
        val totalClean = pref.getInt(KEY_TOTAL_CLEAN_TIME, 0)
        val totalOrganize = pref.getInt(KEY_TOTAL_ORGANIZE_TIME, 0)
        val totalFurniture = pref.getInt(KEY_TOTAL_FURNITURE_TIME, 0)
        _profile.value = ProfileSnapshot(
            totalCalories = pref.getFloat(KEY_TOTAL_CALORIES, 0f),
            totalXp = pref.getInt(KEY_TOTAL_XP, 0),
            totalCleanSeconds = totalClean,
            totalOrganizeSeconds = totalOrganize,
            totalFurnitureSeconds = totalFurniture,
            totalSessions = loadHistory().size,
            bodyWeightKg = pref.getFloat(KEY_BODY_WEIGHT_KG, DEFAULT_BODY_WEIGHT_KG),
            history = loadHistory(),
        )
    }

    private fun metFor(mode: AppMode, tool: CleaningTool?, stain: StainType?): Float = when (mode) {
        AppMode.Clean -> when (tool) {
            CleaningTool.MOP -> MET_CLEAN_MOP * (stain?.calorieMultiplier ?: 1f)
            CleaningTool.CLOTH -> MET_CLEAN_CLOTH
            else -> MET_CLEAN_VACUUM
        }
        AppMode.Organize -> MET_ORGANIZE
        AppMode.Furniture -> MET_FURNITURE
    }

    private fun muscleGroupsFor(mode: AppMode, tool: CleaningTool?, stain: StainType?): Set<MuscleGroup> {
        val base = when (mode) {
            AppMode.Clean -> when (tool) {
                CleaningTool.VACUUM -> setOf(MuscleGroup.ARMS, MuscleGroup.SHOULDERS, MuscleGroup.BACK, MuscleGroup.LEGS)
                CleaningTool.MOP -> setOf(MuscleGroup.ARMS, MuscleGroup.CORE, MuscleGroup.LEGS, MuscleGroup.BACK)
                CleaningTool.CLOTH -> setOf(MuscleGroup.ARMS, MuscleGroup.SHOULDERS)
                else -> setOf(MuscleGroup.ARMS)
            }
            AppMode.Organize -> setOf(MuscleGroup.ARMS, MuscleGroup.SHOULDERS, MuscleGroup.BACK, MuscleGroup.LEGS)
            AppMode.Furniture -> setOf(MuscleGroup.ARMS, MuscleGroup.BACK, MuscleGroup.LEGS, MuscleGroup.CORE)
        }
        return if (stain == StainType.MAGMA) {
            base + MuscleGroup.CORE
        } else {
            base
        }
    }

    private fun parseSession(obj: JSONObject): WorkoutSession = WorkoutSession(
        id = obj.getString("id"),
        mode = AppMode.valueOf(obj.getString("mode")),
        startedAt = obj.getLong("startedAt"),
        durationSeconds = obj.getInt("durationSeconds"),
        calories = obj.getDouble("calories").toFloat(),
        score = obj.getInt("score"),
        progressPercent = obj.getInt("progressPercent"),
        muscleGroups = obj.getJSONArray("muscleGroups").let { array ->
            (0 until array.length()).map { MuscleGroup.valueOf(array.getString(it)) }.toSet()
        },
        xpGained = obj.getInt("xpGained"),
    )

    private fun WorkoutSession.toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("mode", mode.name)
        put("startedAt", startedAt)
        put("durationSeconds", durationSeconds)
        put("calories", calories.toDouble())
        put("score", score)
        put("progressPercent", progressPercent)
        put("muscleGroups", JSONArray(muscleGroups.map { it.name }))
        put("xpGained", xpGained)
    }
}

/**
 * 用户档案 UI 用快照。
 */
data class ProfileSnapshot(
    val totalCalories: Float = 0f,
    val totalXp: Int = 0,
    val totalCleanSeconds: Int = 0,
    val totalOrganizeSeconds: Int = 0,
    val totalFurnitureSeconds: Int = 0,
    val totalSessions: Int = 0,
    val bodyWeightKg: Float = DEFAULT_BODY_WEIGHT_KG,
    val history: List<WorkoutSession> = emptyList(),
) {
    val totalActiveSeconds: Int
        get() = totalCleanSeconds + totalOrganizeSeconds + totalFurnitureSeconds
}
