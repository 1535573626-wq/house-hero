package com.roomhero.app.manager

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private const val PREFS_NAME = "house_hero_settings"
private const val KEY_SOUND_ENABLED = "sound_enabled"
private const val KEY_PARTICLE_DENSITY = "particle_density"
private const val KEY_GAME_DURATION = "game_duration_seconds"
private const val KEY_SHOW_PERF_HUD = "show_perf_hud"
private const val KEY_EMULATOR_DEMO_MODE = "emulator_demo_mode"

/**
 * 应用设置管理器。
 *
 * - 音效开关
 * - 粒子密度（低/中/高）
 * - 游戏时长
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

    fun setGameDuration(seconds: Int) {
        prefs?.edit()?.putInt(KEY_GAME_DURATION, seconds)?.apply()
        _settings.value = _settings.value.copy(gameDurationSeconds = seconds)
    }

    fun setShowPerfHud(show: Boolean) {
        prefs?.edit()?.putBoolean(KEY_SHOW_PERF_HUD, show)?.apply()
        _settings.value = _settings.value.copy(showPerfHud = show)
    }

    fun setEmulatorDemoMode(enabled: Boolean) {
        prefs?.edit()?.putBoolean(KEY_EMULATOR_DEMO_MODE, enabled)?.apply()
        _settings.value = _settings.value.copy(emulatorDemoMode = enabled)
    }

    fun resetAll() {
        prefs?.edit()?.clear()?.apply()
        FurnitureAnchorManager.clearLayouts()
        _settings.value = Settings()
    }

    private fun load(): Settings {
        val pref = prefs ?: return Settings()
        return Settings(
            soundEnabled = pref.getBoolean(KEY_SOUND_ENABLED, true),
            particleDensity = ParticleDensity.valueOf(
                pref.getString(KEY_PARTICLE_DENSITY, ParticleDensity.MEDIUM.name)
                    ?: ParticleDensity.MEDIUM.name,
            ),
            gameDurationSeconds = pref.getInt(KEY_GAME_DURATION, 60),
            showPerfHud = pref.getBoolean(KEY_SHOW_PERF_HUD, false),
            emulatorDemoMode = pref.getBoolean(KEY_EMULATOR_DEMO_MODE, false),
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
    val gameDurationSeconds: Int = 60,
    val showPerfHud: Boolean = true,
    /** Emulator 演示模式：降低污渍数量、跳过 Tripo API、使用程序化奖励，避免模拟器低内存被杀。 */
    val emulatorDemoMode: Boolean = false,
)
