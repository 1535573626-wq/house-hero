package com.roomhero.app.manager

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.ui.geometry.Offset
import com.pico.spatial.core.math.Vector3
import kotlinx.coroutines.delay

private const val PREFS_NAME = "house_hero_room_scan"
private const val KEY_HAS_SCAN = "has_scan"
private const val KEY_CENTER_X = "center_x"
private const val KEY_CENTER_Y = "center_y"
private const val KEY_CENTER_Z = "center_z"
private const val KEY_BOUNDS_WIDTH = "bounds_width"
private const val KEY_BOUNDS_DEPTH = "bounds_depth"
private const val KEY_FLOOR_Y = "floor_y"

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

    private var prefs: SharedPreferences? = null
    private var lastResult: RoomScanResult? = null

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        lastResult = loadSavedResult()
        lastResult?.let { MiniMapManager.setOutline(it.normalizedOutline()) }
    }

    fun hasScan(): Boolean = lastResult != null || prefs?.getBoolean(KEY_HAS_SCAN, false) == true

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
        saveResult(result)
        progress(1.0f)

        // 同步到小地图
        MiniMapManager.setOutline(result.normalizedOutline())

        return result
    }

    /**
     * 清除扫描结果，下次进入模式会重新扫描。
     */
    fun clear() {
        lastResult = null
        prefs?.edit()?.clear()?.apply()
        MiniMapManager.clear()
    }

    private fun saveResult(result: RoomScanResult) {
        prefs?.edit()
            ?.putBoolean(KEY_HAS_SCAN, true)
            ?.putFloat(KEY_CENTER_X, result.center.x)
            ?.putFloat(KEY_CENTER_Y, result.center.y)
            ?.putFloat(KEY_CENTER_Z, result.center.z)
            ?.putFloat(KEY_BOUNDS_WIDTH, result.bounds.width)
            ?.putFloat(KEY_BOUNDS_DEPTH, result.bounds.height)
            ?.putFloat(KEY_FLOOR_Y, result.floorY)
            ?.apply()
    }

    private fun loadSavedResult(): RoomScanResult? {
        val pref = prefs ?: return null
        if (!pref.getBoolean(KEY_HAS_SCAN, false)) return null
        return RoomScanResult(
            floorY = pref.getFloat(KEY_FLOOR_Y, 0f),
            center = Vector3(
                pref.getFloat(KEY_CENTER_X, 0f),
                pref.getFloat(KEY_CENTER_Y, 0f),
                pref.getFloat(KEY_CENTER_Z, 0f),
            ),
            bounds = androidx.compose.ui.geometry.Size(
                pref.getFloat(KEY_BOUNDS_WIDTH, 4f),
                pref.getFloat(KEY_BOUNDS_DEPTH, 4f),
            ),
        )
    }
}
