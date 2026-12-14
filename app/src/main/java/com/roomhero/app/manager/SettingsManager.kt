package com.roomhero.app.manager

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private const val PREFS_NAME = "house_hero_settings"
private const val KEY_SOUND_ENABLED = "sound_enabled"
private const val KEY_PARTICLE_DENSITY = "particle_density"
private const val KEY_SHOW_PERF_HUD = "show_perf_hud"
private const val KEY_EMULATOR_DEMO_MODE = "emulator_demo_mode"
private const val KEY_GAZE_FOLLOW_PANELS = "gaze_follow_panels"
private const val KEY_TRIPO_API_TOKEN = "tripo_api_token"

/**
 * 应用设置管理器。
 *
 * - 音效开关
 * - 粒子密度（低/中/高）
 * - 性能 HUD 显示
 */
object SettingsManager {

    private var prefs: SharedPreferences? = null

    private val _settings = MutableStateFlow(Settings())
    val settings: StateFlow<Settings> = _settings

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _settings.value = load()
    }

    fun setSoundEnabled(enabled: Boolean) {
        prefs?.edit()?.putBoolean(KEY_SOUND_ENABLED, enabled)?.apply()
        _settings.value = _settings.value.copy(soundEnabled = enabled)
    }

    fun setParticleDensity(density: ParticleDensity) {
        prefs?.edit()?.putString(KEY_PARTICLE_DENSITY, density.name)?.apply()
        _settings.value = _settings.value.copy(particleDensity = density)
    }

    fun setShowPerfHud(show: Boolean) {
        prefs?.edit()?.putBoolean(KEY_SHOW_PERF_HUD, show)?.apply()
        _settings.value = _settings.value.copy(showPerfHud = show)
    }

    fun setEmulatorDemoMode(enabled: Boolean) {
        prefs?.edit()?.putBoolean(KEY_EMULATOR_DEMO_MODE, enabled)?.apply()
        _settings.value = _settings.value.copy(emulatorDemoMode = enabled)
    }

    /**
     * 面板是否跟随视线摆放（转头时面板自动回到正前方）。
     */
    fun setGazeFollowPanels(enabled: Boolean) {
        prefs?.edit()?.putBoolean(KEY_GAZE_FOLLOW_PANELS, enabled)?.apply()
        _settings.value = _settings.value.copy(gazeFollowPanels = enabled)
    }

    /**
     * 保存用户在设备上手动填写的 Tripo API token。
     *
     * 存于应用私有 SharedPreferences（不外传、不入库），用于在公开分发的构建里
     * 由使用者自行提供密钥，避免把开发者密钥编译进 APK。
     */
    fun setTripoApiToken(token: String) {
        val trimmed = token.trim()
        prefs?.edit()?.putString(KEY_TRIPO_API_TOKEN, trimmed)?.apply()
        _settings.value = _settings.value.copy(tripoApiToken = trimmed)
        com.roomhero.app.network.TripoClient.setToken(trimmed)
    }

    /** 读取用户保存的 Tripo token；未设置时返回空串。 */
    fun tripoApiToken(): String = _settings.value.tripoApiToken

    fun resetAll() {
        prefs?.edit()?.clear()?.apply()
        FurnitureAnchorManager.clearLayouts()
        _settings.value = Settings()
        // 同步清空运行时 token，避免重置后仍用旧密钥发请求
        com.roomhero.app.network.TripoClient.setToken("")
    }

    private fun load(): Settings {
        val pref = prefs ?: return Settings()
        return Settings(
            soundEnabled = pref.getBoolean(KEY_SOUND_ENABLED, true),
            particleDensity = ParticleDensity.valueOf(
                pref.getString(KEY_PARTICLE_DENSITY, ParticleDensity.MEDIUM.name)
                    ?: ParticleDensity.MEDIUM.name,
            ),
            showPerfHud = pref.getBoolean(KEY_SHOW_PERF_HUD, false),
            emulatorDemoMode = pref.getBoolean(KEY_EMULATOR_DEMO_MODE, false),
            gazeFollowPanels = pref.getBoolean(KEY_GAZE_FOLLOW_PANELS, true),
            tripoApiToken = pref.getString(KEY_TRIPO_API_TOKEN, "").orEmpty(),
        )
    }
}

enum class ParticleDensity(val multiplier: Float, val label: String) {
    LOW(0.5f, "低"),
    MEDIUM(1.0f, "中"),
    HIGH(1.5f, "高"),
}

data class Settings(
    val soundEnabled: Boolean = true,
    val particleDensity: ParticleDensity = ParticleDensity.MEDIUM,
    val showPerfHud: Boolean = true,
    /** Emulator 演示模式：降低污渍数量、跳过 Tripo API、使用程序化奖励，避免模拟器低内存被杀。 */
    val emulatorDemoMode: Boolean = false,
    /** 面板跟随视线：转头时 UI 面板自动回到正前方，而不是固定在原地。 */
    val gazeFollowPanels: Boolean = true,
    /** 用户在设置面板中填写的 Tripo API token（仅存于本机应用私有存储）。 */
    val tripoApiToken: String = "",
)
