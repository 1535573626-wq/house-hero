package com.roomhero.app.manager

import androidx.compose.ui.geometry.Offset
import com.pico.spatial.core.math.Vector3
import kotlinx.coroutines.delay

/**
 * 房间扫描结果。
 *
 * @param floorY 地面高度
 * @param center 房间中心世界坐标
 * @param bounds 房间范围（x=宽，y=深，单位：米）
 */
data class RoomScanResult(
    val floorY: Float,
    val center: Vector3,
    val bounds: androidx.compose.ui.geometry.Size,
) {
    /**
     * 生成矩形房间轮廓（归一化到 [-1,1]）。
     */
    fun normalizedOutline(): List<Offset> {
        val halfW = bounds.width / 2f
        val halfD = bounds.height / 2f
        return listOf(
            Offset((center.x - halfW - center.x), (center.z - halfD - center.z)),
            Offset((center.x + halfW - center.x), (center.z - halfD - center.z)),
            Offset((center.x + halfW - center.x), (center.z + halfD - center.z)),
            Offset((center.x - halfW - center.x), (center.z + halfD - center.z)),
        )
    }
}

/**
 * 房间扫描管理器。
 *
 * 进入模式前引导用户扫描房间，生成小地图底图。
 * Emulator/无平面时自动生成 fallback 4x4 虚拟房间。
 */
object RoomScanManager {

    private var lastResult: RoomScanResult? = null

    fun hasScan(): Boolean = lastResult != null

    fun getResult(): RoomScanResult? = lastResult

    /**
     * 执行一次房间扫描。
     *
     * @param progress 扫描进度回调（0.0 ~ 1.0）
     * @return 扫描结果
     */
    suspend fun scan(progress: (Float) -> Unit = {}): RoomScanResult {
        progress(0.1f)
        RoomSurfaceManager.start()

        // 等待地面平面
        val floor = RoomSurfaceManager.awaitFloor(timeoutMillis = 5000L)
        progress(0.5f)

        // 给网格追踪一点时间
        delay(1000L)
        progress(0.8f)

        // 估算房间中心与范围
        val center = floor.position
        val bounds = androidx.compose.ui.geometry.Size(
            floor.bounds.x.coerceAtLeast(2f),
            floor.bounds.y.coerceAtLeast(2f),
        )

        val result = RoomScanResult(
            floorY = floor.floorY,
            center = center,
            bounds = bounds,
        )
        lastResult = result
        progress(1.0f)

        // 同步到小地图
        MiniMapManager.setOutline(result.normalizedOutline())

        return result
    }

    fun clear() {
        lastResult = null
        MiniMapManager.clear()
    }
}
