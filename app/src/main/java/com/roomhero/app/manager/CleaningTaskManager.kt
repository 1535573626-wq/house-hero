package com.roomhero.app.manager

import com.roomhero.app.model.CleaningConfig
import com.roomhero.app.model.CleaningTask
import com.roomhero.app.model.CleaningTool
import com.roomhero.app.model.CleaningZone
import com.roomhero.app.model.StainType
import com.roomhero.app.model.PlayMode
import com.roomhero.app.model.defaultStain
import com.roomhero.app.model.defaultTool
import com.roomhero.app.model.nominalTargetCount
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 清洁任务配置管理器。
 *
 * 用户在 Welcome Space 或 HUD 中选择清洁区域、污渍类型和工具后，
 * 生成本次清洁模式的 [CleaningConfig]。
 */
object CleaningTaskManager {

    private val _config = MutableStateFlow(CleaningConfig())
    val config: StateFlow<CleaningConfig> = _config

    /** 玩法模式：职业（计时评级）/自由（无压力解压），默认职业。 */
    private val _playMode = MutableStateFlow(PlayMode.CAREER)
    val playMode: StateFlow<PlayMode> = _playMode

    fun setPlayMode(mode: PlayMode) {
        _playMode.value = mode
    }

    private val _selectedZones = MutableStateFlow<Set<CleaningZone>>(emptySet())
    val selectedZones: StateFlow<Set<CleaningZone>> = _selectedZones

    /** 用户可给每个区域单独设置污渍类型；未设置时使用区域默认值。 */
    private val _zoneStains = MutableStateFlow<Map<CleaningZone, StainType>>(emptyMap())

    /**
     * 切换区域选择。选中后自动按区域分配默认污渍和工具（地面/沙发用吸尘器/洗地机，桌面/玻璃/墙面用抹布）。
     */
    fun toggleZone(zone: CleaningZone) {
        val current = _selectedZones.value
        val newZones = if (zone in current) {
            current - zone
        } else {
            current + zone
        }
        _selectedZones.value = newZones

        // 给新区域分配默认污渍，保留已自定义的污渍
        val currentStains = _zoneStains.value.toMutableMap()
        newZones.forEach { z ->
            if (z !in currentStains) {
                currentStains[z] = z.defaultStain()
            }
        }
        // 移除未选区域的污渍设置
        currentStains.keys.retainAll(newZones)
        _zoneStains.value = currentStains

        regenerateConfig()
    }

    /**
     * 设置指定区域的污渍类型。
     */
    fun setZoneStain(zone: CleaningZone, stain: StainType) {
        if (zone !in _selectedZones.value) return
        val current = _zoneStains.value.toMutableMap()
        current[zone] = stain
        _zoneStains.value = current
        regenerateConfig()
    }

    /**
     * 获取指定区域的当前污渍类型。
     */
    fun stainForZone(zone: CleaningZone): StainType =
        _zoneStains.value[zone] ?: zone.defaultStain()

    /**
     * 根据当前选择生成任务配置。
     */
    private fun regenerateConfig() {
        val zones = _selectedZones.value
        val tasks = zones.map { zone ->
            val stain = _zoneStains.value[zone] ?: zone.defaultStain()
            CleaningTask(
                zone = zone,
                stainType = stain,
                tool = stain.requiredTool,
                targetCount = defaultTargetCount(zone),
            )
        }
        _config.value = CleaningConfig(tasks = tasks)
    }

    /**
     * 清空所有选择。
     */
    fun reset() {
        _selectedZones.value = emptySet()
        _zoneStains.value = emptyMap()
        _config.value = CleaningConfig()
        _playMode.value = PlayMode.CAREER
    }

    private fun defaultTargetCount(zone: CleaningZone): Int = zone.nominalTargetCount()
}
