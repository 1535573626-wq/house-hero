package com.roomhero.app.manager

import androidx.compose.ui.geometry.Offset
import com.roomhero.app.ui.system.MapTarget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 小地图数据。
 *
 * @param outline 房间轮廓点（归一化到 [-1,1] 的局部坐标）
 * @param scanPoints 真实扫描得到的房间点云（归一化到 [-1,1]）
 * @param targets 目标点（污渍、待归位物品、家具等）
 * @param heading 当前朝向（度，0 为北/Y-）
 */
data class MiniMapData(
    val outline: List<Offset> = emptyList(),
    val scanPoints: List<Offset> = emptyList(),
    val targets: List<MapTarget> = emptyList(),
    val heading: Float = 0f,
)

/**
 * 右上角圆形小地图数据管理器。
 *
 * 供 Welcome Space 与游戏 HUD 共享同一份房间俯视图与目标标记。
 */
object MiniMapManager {
    private val _data = MutableStateFlow(MiniMapData())
    val data: StateFlow<MiniMapData> = _data

    fun setOutline(outline: List<Offset>) {
        _data.value = _data.value.copy(outline = outline)
    }

    /** 设置真实扫描得到的房间点云。 */
    fun setScanPoints(points: List<Offset>) {
        _data.value = _data.value.copy(scanPoints = points)
    }

    fun setTargets(targets: List<MapTarget>) {
        _data.value = _data.value.copy(targets = targets)
    }

    fun setHeading(degrees: Float) {
        _data.value = _data.value.copy(heading = degrees)
    }

    fun clear() {
        _data.value = MiniMapData()
    }

    /**
     * 将世界坐标 [positions] 投影为小地图目标点。
     *
     * [center] 为小地图原点对应的世界坐标，[scale] 控制缩放。
     */
    fun projectTargets(
        positions: List<Pair<androidx.compose.ui.graphics.Color, com.pico.spatial.core.math.Vector3>>,
        center: com.pico.spatial.core.math.Vector3,
        scale: Float = 2f,
    ): List<MapTarget> {
        return positions.map { (color, pos) ->
            MapTarget(
                x = (pos.x - center.x) * scale,
                y = (pos.z - center.z) * scale,
                color = color,
            )
        }
    }
}
