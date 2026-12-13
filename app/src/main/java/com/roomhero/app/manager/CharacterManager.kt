package com.roomhero.app.manager

import android.content.Context
import android.content.SharedPreferences
import com.roomhero.app.viewmodel.AppMode
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

private const val PREFS_NAME = "house_hero_characters"
private const val KEY_CHARACTERS = "characters"
private const val KEY_ACTIVE_CHARACTER = "active_character_id"

/**
 * 玩家角色。
 *
 * 借鉴任天堂健身环：进入应用先选角色，每个角色有自己的等级、经验、累计锻炼数据。
 * 同时记录年龄、性别与体重，用于热量估算与健身档案展示。
 */
data class GameCharacter(
    val id: String,
    val name: String,
    val avatarIndex: Int,
    val createdAt: Long,
    val age: Int = 25,
    val gender: String = GENDER_UNSPECIFIED,
    val weightKg: Float = DEFAULT_WEIGHT_KG,
    val level: Int = 1,
    val totalXp: Int = 0,
    val totalCalories: Float = 0f,
    val totalSeconds: Int = 0,
)

/** 未指定的性别。 */
const val GENDER_UNSPECIFIED = "未设置"

/** 默认体重（千克）。 */
const val DEFAULT_WEIGHT_KG = 60f

/**
 * 角色管理器。
 *
 * - 持久化多个角色
 * - 记录当前激活角色
 * - 汇总该角色的累计数据（用于大厅头像旁显示）
 */
object CharacterManager {

    private var prefs: SharedPreferences? = null

    private val _characters = MutableStateFlow<List<GameCharacter>>(emptyList())
    val characters: StateFlow<List<GameCharacter>> = _characters

    private val _activeCharacter = MutableStateFlow<GameCharacter?>(null)
    val activeCharacter: StateFlow<GameCharacter?> = _activeCharacter

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        refresh()
    }

    fun hasCharacters(): Boolean = _characters.value.isNotEmpty()

    /**
     * 创建新角色并设为当前角色。
     */
    fun createCharacter(
        name: String,
        avatarIndex: Int,
        age: Int = 25,
        gender: String = GENDER_UNSPECIFIED,
        weightKg: Float = DEFAULT_WEIGHT_KG,
    ): GameCharacter {
        val character = GameCharacter(
            id = UUID.randomUUID().toString(),
            name = name,
            avatarIndex = avatarIndex,
            createdAt = System.currentTimeMillis(),
            age = age.coerceIn(5, 120),
            gender = gender,
            weightKg = weightKg.coerceIn(20f, 250f),
        )
        val current = _characters.value.toMutableList()
        current.add(character)
        saveCharacters(current)
        setActiveCharacter(character.id)
        // 体重同步到健身档案，用于热量估算
        ProfileManager.setBodyWeightKg(character.weightKg)
        return character
    }

    /**
     * 切换当前角色。
     */
    fun setActiveCharacter(id: String) {
        prefs?.edit()?.putString(KEY_ACTIVE_CHARACTER, id)?.apply()
        refresh()
    }

    /**
     * 删除角色。
     */
    fun deleteCharacter(id: String) {
        val current = _characters.value.filter { it.id != id }
        saveCharacters(current)
        if (_activeCharacter.value?.id == id) {
            prefs?.edit()?.remove(KEY_ACTIVE_CHARACTER)?.apply()
        }
        refresh()
    }

    /**
     * 根据一次游戏结果更新角色累计数据。
     */
    fun addSessionResult(
        mode: AppMode,
        xp: Int,
        calories: Float,
        seconds: Int,
    ) {
        val active = _activeCharacter.value ?: return
        val leveled = active.copy(
            totalXp = active.totalXp + xp,
            totalCalories = active.totalCalories + calories,
            totalSeconds = active.totalSeconds + seconds,
            level = levelForXp(active.totalXp + xp),
        )
        updateCharacter(leveled)
    }

    fun levelForXp(xp: Int): Int {
        // 每 1000 XP 升一级，简单线性
        return 1 + xp / 1000
    }

    private fun updateCharacter(character: GameCharacter) {
        val current = _characters.value.map { if (it.id == character.id) character else it }
        saveCharacters(current)
        refresh()
    }

    private fun saveCharacters(list: List<GameCharacter>) {
        val array = JSONArray()
        list.forEach { array.put(it.toJson()) }
        prefs?.edit()?.putString(KEY_CHARACTERS, array.toString())?.apply()
    }

    private fun refresh() {
        val pref = prefs ?: return
        val json = pref.getString(KEY_CHARACTERS, null)
        val list = if (json != null) {
            val array = JSONArray(json)
            (0 until array.length()).map { parseCharacter(array.getJSONObject(it)) }
        } else {
            emptyList()
        }
        _characters.value = list
        val activeId = pref.getString(KEY_ACTIVE_CHARACTER, null)
        _activeCharacter.value = list.find { it.id == activeId }
    }

    private fun parseCharacter(obj: JSONObject): GameCharacter = GameCharacter(
        id = obj.getString("id"),
        name = obj.getString("name"),
        avatarIndex = obj.getInt("avatarIndex"),
        createdAt = obj.getLong("createdAt"),
        age = obj.optInt("age", 25),
        gender = obj.optString("gender", GENDER_UNSPECIFIED),
        weightKg = obj.optDouble("weightKg", DEFAULT_WEIGHT_KG.toDouble()).toFloat(),
        level = obj.optInt("level", 1),
        totalXp = obj.optInt("totalXp", 0),
        totalCalories = obj.optDouble("totalCalories", 0.0).toFloat(),
        totalSeconds = obj.optInt("totalSeconds", 0),
    )

    private fun GameCharacter.toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("avatarIndex", avatarIndex)
        put("createdAt", createdAt)
        put("age", age)
        put("gender", gender)
        put("weightKg", weightKg.toDouble())
        put("level", level)
        put("totalXp", totalXp)
        put("totalCalories", totalCalories.toDouble())
        put("totalSeconds", totalSeconds)
    }
}
