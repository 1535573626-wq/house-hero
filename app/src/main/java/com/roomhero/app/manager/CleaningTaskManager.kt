package com.roomhero.app.manager

import com.roomhero.app.model.CleaningConfig
import com.roomhero.app.model.CleaningTask
import com.roomhero.app.model.CleaningTool
import com.roomhero.app.model.CleaningZone
import com.roomhero.app.model.StainType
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

    private val _selectedZones = MutableStateFlow<Set<CleaningZone>>(emptySet())
    val selectedZones: StateFlow<Set<CleaningZone>> = _selectedZones

    private val _selectedStain = MutableStateFlow<StainType>(StainType.CONFETTI)
    val selectedStain: StateFlow<StainType> = _selectedStain

    private val _selectedTool = MutableStateFlow<CleaningTool>(CleaningTool.VACUUM)
    val selectedTool: StateFlow<CleaningTool> = _selectedTool

    /**
     * 切换区域选择。
     */
    fun toggleZone(zone: CleaningZone) {
        val current = _selectedZones.value
        _selectedZones.value = if (zone in current) {
            current - zone
        } else {
            current + zone
        }
        regenerateConfig()
    }

    /**
     * 设置污渍类型。
     */
    fun setStain(stain: StainType) {
        _selectedStain.value = stain
        // 如果当前工具不支持新污渍，自动切换
        if (stain.requiredTool != _selectedTool.value) {
            _selectedTool.value = stain.requiredTool
        }
        regenerateConfig()
    }

    /**
     * 设置清洁工具。
     */
    fun setTool(tool: CleaningTool) {
        _selectedTool.value = tool
    }

    /**
     * 根据当前选择生成任务配置。
     */
    private fun regenerateConfig() {
        val zones = _selectedZones.value
        val stain = _selectedStain.value
        val tasks = zones.map { zone ->
            CleaningTask(
                zone = zone,
                stainType = stain,
                targetCount = defaultTargetCount(zone),
            )
        }
        _config.value = CleaningConfig(
            tasks = tasks,
            selectedTool = _selectedTool.value,
        )
    }

    /**
     * 清空所有选择。
     */
    fun reset() {
        _selectedZones.value = emptySet()
        _selectedStain.value = StainType.CONFETTI
        _selectedTool.value = CleaningTool.VACUUM
        _config.value = CleaningConfig()
    }

    private fun defaultTargetCount(zone: CleaningZone): Int = when (zone) {
        CleaningZone.FLOOR -> 30
        CleaningZone.SOFA -> 8
        CleaningZone.TABLE -> 12
        CleaningZone.GLASS -> 6
        CleaningZone.WALL -> 10
    }
}
