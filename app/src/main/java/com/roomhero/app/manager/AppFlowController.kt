package com.roomhero.app.manager

import com.roomhero.app.viewmodel.AppMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 全局应用流程控制器。
 *
 * 借鉴任天堂游戏：
 * 1. CharacterSelect — 选角色 / 新建角色
 * 2. RoomScan — 首次创建角色后强制扫描房间
 * 3. Lobby — 大厅选模式
 * 4. ModeConfig — 选择具体区域/污渍/基线
 * 5. Game — 进入具体模式
 *
 * 每一级返回都会弹确认窗。
 */
object AppFlowController {

    enum class Stage {
        CharacterSelect,
        RoomScan,
        Lobby,
        ModeConfig,
        Game,
    }

    private val _stage = MutableStateFlow(Stage.CharacterSelect)
    val stage: StateFlow<Stage> = _stage

    private val _selectedMode = MutableStateFlow<AppMode?>(null)
    val selectedMode: StateFlow<AppMode?> = _selectedMode

    private val _pendingRoomScan = MutableStateFlow(false)
    val pendingRoomScan: StateFlow<Boolean> = _pendingRoomScan

    /**
     * 应用冷启动时调用：判断是否需要进入角色选择。
     */
    fun onAppStart() {
        _stage.value = if (CharacterManager.hasCharacters()) {
            Stage.CharacterSelect
        } else {
            Stage.CharacterSelect
        }
        _selectedMode.value = null
        _pendingRoomScan.value = false
    }

    /**
     * 选择已有角色或新建角色后，进入下一步。
     * 如果是该角色第一次登录（角色创建时），先扫描房间。
     */
    fun onCharacterSelected(requireRoomScan: Boolean) {
        _pendingRoomScan.value = requireRoomScan
        _stage.value = if (requireRoomScan) Stage.RoomScan else Stage.Lobby
    }

    /**
     * 房间扫描完成，进入大厅。
     */
    fun onRoomScanFinished() {
        _pendingRoomScan.value = false
        _stage.value = Stage.Lobby
    }

    /**
     * 从大厅选择一个模式，进入模式配置。
     */
    fun selectMode(mode: AppMode) {
        _selectedMode.value = mode
        _stage.value = Stage.ModeConfig
    }

    /**
     * 模式配置完成，进入游戏。
     */
    fun startGame() {
        _stage.value = Stage.Game
    }

    /**
     * 从模式配置返回大厅。
     */
    fun backToLobby() {
        _selectedMode.value = null
        _stage.value = Stage.Lobby
    }

    /**
     * 从大厅返回角色选择。
     */
    fun backToCharacterSelect() {
        _selectedMode.value = null
        _stage.value = Stage.CharacterSelect
    }

    /**
     * 从游戏返回大厅。
     */
    fun returnToLobbyFromGame() {
        _selectedMode.value = null
        _stage.value = Stage.Lobby
    }

    /**
     * 重置到角色选择（例如清空数据后）。
     */
    fun reset() {
        _stage.value = Stage.CharacterSelect
        _selectedMode.value = null
        _pendingRoomScan.value = false
    }
}
