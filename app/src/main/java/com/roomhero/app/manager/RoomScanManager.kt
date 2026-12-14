package com.roomhero.app.manager

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.ui.geometry.Offset
import com.pico.spatial.core.math.Vector3
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray

private const val TAG = "RoomScan"

private const val PREFS_NAME = "house_hero_room_scan"
private const val KEY_HAS_SCAN = "has_scan"
private const val KEY_CENTER_X = "center_x"
private const val KEY_CENTER_Y = "center_y"
private const val KEY_CENTER_Z = "center_z"
private const val KEY_BOUNDS_WIDTH = "bounds_width"
private const val KEY_BOUNDS_DEPTH = "bounds_depth"
private const val KEY_FLOOR_Y = "floor_y"
private const val KEY_OUTLINE = "outline"
private const val KEY_SCAN_POINTS = "scan_points"
private const val KEY_PLANE_COUNT = "plane_count"
private const val KEY_MESH_COUNT = "mesh_count"
private const val KEY_IS_REAL = "is_real"

/** 扫描时长（毫秒），给用户环视房间的时间。 */
private const val SCAN_DURATION_MS = 9_000L

/** 小地图上保留的最大扫描点数。 */
private const val MAX_SCAN_POINTS = 180

/**
 * 房间扫描结果。
 *
 * @param floorY 地面高度
 * @param center 房间中心世界坐标
 * @param bounds 房间范围（x=宽，y=深，单位：米）
 * @param outline 真实扫描出的房间轮廓多边形（归一化到 [-1,1]）
 * @param scanPoints 真实扫描出的房间点云（归一化到 [-1,1]），用于绘制地图
 * @param planeCount 检测到的地面平面数量
 * @param meshCount 检测到的空间网格数量
 * @param isReal 是否来自真实扫描（false 表示使用了虚拟兜底房间）
 */
data class RoomScanResult(
    val floorY: Float,
    val center: Vector3,
    val bounds: androidx.compose.ui.geometry.Size,
    val outline: List<Offset> = emptyList(),
    val scanPoints: List<Offset> = emptyList(),
    val planeCount: Int = 0,
    val meshCount: Int = 0,
    val isReal: Boolean = false,
)

/**
 * 扫描过程的实时统计，用于 HUD 展示。
 */
data class RoomScanStats(
    val planeCount: Int = 0,
    val meshCount: Int = 0,
    val pointCount: Int = 0,
    val usingFallback: Boolean = false,
)

/**
 * 房间扫描管理器。
 *
 * 扫描流程：
 * 1. 启动平面 + 空间网格追踪，等待首个地面平面
 * 2. 持续收集一段时间的锚点数据（用户环视四周）
 * 3. 用真实的地面顶点与房间网格顶点生成房间轮廓与点云，作为小地图底图
 *
 * 只有在完全检测不到任何锚点时，才退回到虚拟兜底房间。
 */
object RoomScanManager {

    private var prefs: SharedPreferences? = null
    private var lastResult: RoomScanResult? = null

    private val _scanProgress = MutableStateFlow(0f)
    val scanProgress: StateFlow<Float> = _scanProgress

    private val _scanStats = MutableStateFlow(RoomScanStats())
    val scanStats: StateFlow<RoomScanStats> = _scanStats

    private val _isScanning = MutableStateFlow(false)

    /** 当前是否正在扫描（用于在角色选择等界面提示"正在自动扫描房间"）。 */
    val isScanning: StateFlow<Boolean> = _isScanning

    /** 正在进行的扫描任务，用于让重复触发共享同一次扫描结果。 */
    private var activeScan: Deferred<RoomScanResult>? = null

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        lastResult = loadSavedResult()
        // 只有真实扫描结果才用于小地图；旧版本保存的虚拟矩形需要重新扫描
        lastResult?.takeIf { it.isReal }?.let { applyToMiniMap(it) }
    }

    /**
     * 是否已经完成过一次真实房间扫描。
     *
     * 旧版本保存的是虚拟兜底矩形，这里会判定为未扫描，从而触发重新扫描。
     */
    fun hasScan(): Boolean {
        val result = lastResult ?: return false
        return result.isReal && result.outline.isNotEmpty()
    }

    fun getResult(): RoomScanResult? = lastResult

    /**
     * 执行一次真实房间扫描。
     *
     * 如果已经有扫描在进行，会直接复用该次扫描的结果，不会重复扫描。
     *
     * @param progress 扫描进度回调（0.0 ~ 1.0）
     * @return 扫描结果
     */
    suspend fun scan(progress: (Float) -> Unit = {}): RoomScanResult {
        val existing = activeScan
        if (existing != null) {
            // 已有扫描在跑：等待它完成并复用结果
            progress(0f)
            return existing.await()
        }

        val deferred = CoroutineScope(Dispatchers.Main).async(start = CoroutineStart.LAZY) {
            runScan(progress)
        }
        activeScan = deferred
        deferred.start()
        try {
            return deferred.await()
        } finally {
            if (activeScan === deferred) activeScan = null
        }
    }

    private suspend fun runScan(progress: (Float) -> Unit): RoomScanResult {
        _scanProgress.value = 0f
        _scanStats.value = RoomScanStats()
        _isScanning.value = true

        try {
            RoomSurfaceManager.start()
            progress(0.05f)
            _scanProgress.value = 0.05f

            // 1. 等待首个地面平面
            val floor = RoomSurfaceManager.awaitFloor(timeoutMillis = 6_000L)
            progress(0.3f)
            _scanProgress.value = 0.3f

            // 2. 持续收集锚点数据，让用户环视四周
            var elapsed = 0L
            while (elapsed < SCAN_DURATION_MS) {
                delay(250L)
                elapsed += 250L
                val ratio = (elapsed.toFloat() / SCAN_DURATION_MS).coerceIn(0f, 1f)
                val current = 0.3f + 0.65f * ratio
                progress(current)
                _scanProgress.value = current
                _scanStats.value = RoomScanStats(
                    planeCount = RoomSurfaceManager.floorPlaneCount(),
                    meshCount = RoomSurfaceManager.meshAnchorCount(),
                    pointCount = RoomSurfaceManager.roomMeshPoints(MAX_SCAN_POINTS).size,
                    usingFallback = floor.isFallback,
                )
            }

            // 3. 用真实扫描数据构建房间轮廓
            val result = buildResult(floor)
            lastResult = result
            saveResult(result)
            progress(1f)
            _scanProgress.value = 1f
            _scanStats.value = RoomScanStats(
                planeCount = result.planeCount,
                meshCount = result.meshCount,
                pointCount = result.scanPoints.size,
                usingFallback = !result.isReal,
            )

            applyToMiniMap(result)
            return result
        } finally {
            _isScanning.value = false
        }
    }

    /**
     * 清除扫描结果，下次进入模式会重新扫描。
     */
    fun clear() {
        lastResult = null
        prefs?.edit()?.clear()?.apply()
        _scanProgress.value = 0f
        _scanStats.value = RoomScanStats()
        MiniMapManager.clear()
    }

    private fun applyToMiniMap(result: RoomScanResult) {
        MiniMapManager.setOutline(result.outline)
        MiniMapManager.setScanPoints(result.scanPoints)
    }

    /**
     * 根据真实锚点数据构建扫描结果。
     */
    private fun buildResult(floor: FloorSurface): RoomScanResult {
        val meshPoints = RoomSurfaceManager.roomMeshPoints(MAX_SCAN_POINTS * 3)
        val floorPoints = RoomSurfaceManager.floorPolygonPoints()
        val allPoints = (meshPoints + floorPoints).distinctBy {
            (it.x * 100).toInt() to (it.z * 100).toInt()
        }

        if (allPoints.isEmpty()) {
            // 完全没有真实数据：退回到虚拟兜底房间
            val fallback = RoomScanResult(
                floorY = floor.floorY,
                center = floor.position,
                bounds = androidx.compose.ui.geometry.Size(
                    floor.bounds.x.coerceAtLeast(2f),
                    floor.bounds.y.coerceAtLeast(2f),
                ),
                outline = fallbackOutline(floor),
                scanPoints = emptyList(),
                planeCount = 0,
                meshCount = 0,
                isReal = false,
            )
            return fallback
        }

        // 房间轮廓只由"地面平面"的多边形决定：墙面与家具网格只是家具，
        // 混进来会把轮廓撑大，导致小地图与实际房间不符。
        // 没有地面多边形时（例如只扫到空间网格），退化为网格点云的凸包。
        val outlineSource = floorPoints.ifEmpty { meshPoints }
        val projected = outlineSource.map { Offset(it.x, it.z) }
        val hull = convexHull(projected)
        val usableHull = if (hull.size >= 3) hull else boundingRect(projected)

        // 以凸包中心为原点，最大跨度归一化到 1
        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var minZ = Float.MAX_VALUE
        var maxZ = -Float.MAX_VALUE
        usableHull.forEach {
            if (it.x < minX) minX = it.x
            if (it.x > maxX) maxX = it.x
            if (it.y < minZ) minZ = it.y
            if (it.y > maxZ) maxZ = it.y
        }
        val centerX = (minX + maxX) / 2f
        val centerZ = (minZ + maxZ) / 2f
        val extent = maxOf(maxX - minX, maxZ - minZ).coerceAtLeast(0.5f)

        fun normalize(offset: Offset) = Offset(
            (offset.x - centerX) / extent,
            (offset.y - centerZ) / extent,
        )

        val outline = usableHull.map { normalize(it) }
        // 点云保留全部扫描结果（含家具），让小地图能显示房间内的实际物体
        val scanPoints = sample(
            allPoints.map { normalize(Offset(it.x, it.z)) },
            MAX_SCAN_POINTS,
        )

        val result = RoomScanResult(
            floorY = floor.floorY,
            center = Vector3(centerX, floor.floorY, centerZ),
            bounds = androidx.compose.ui.geometry.Size(maxX - minX, maxZ - minZ),
            outline = outline,
            scanPoints = scanPoints,
            planeCount = RoomSurfaceManager.floorPlaneCount(),
            meshCount = RoomSurfaceManager.meshAnchorCount(),
            isReal = true,
        )
        Log.i(
            TAG,
            "scan result: real=${result.isReal} planes=${result.planeCount} meshes=${result.meshCount} " +
                "outline=${result.outline.size} points=${result.scanPoints.size} " +
                "size=${"%.1f".format(result.bounds.width)}x${"%.1f".format(result.bounds.height)}m",
        )
        return result
    }

    /** 虚拟兜底房间的矩形轮廓（归一化）。 */
    private fun fallbackOutline(floor: FloorSurface): List<Offset> {
        val halfW = floor.bounds.x.coerceAtLeast(2f) / 2f
        val halfD = floor.bounds.y.coerceAtLeast(2f) / 2f
        val extent = maxOf(halfW, halfD).coerceAtLeast(0.5f)
        return listOf(
            Offset(-halfW / extent, -halfD / extent),
            Offset(halfW / extent, -halfD / extent),
            Offset(halfW / extent, halfD / extent),
            Offset(-halfW / extent, halfD / extent),
        )
    }

    private fun sample(points: List<Offset>, maxCount: Int): List<Offset> {
        if (points.size <= maxCount) return points
        val step = points.size / maxCount
        return points.filterIndexed { index, _ -> index % step == 0 }.take(maxCount)
    }

    /**
     * 计算点集的凸包（Andrew monotone chain），返回逆时针多边形。
     */
    private fun convexHull(points: List<Offset>): List<Offset> {
        if (points.size < 3) return points
        val sorted = points.sortedWith(compareBy({ it.x }, { it.y }))
        if (sorted.size < 3) return sorted

        fun cross(o: Offset, a: Offset, b: Offset): Float =
            (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)

        val lower = mutableListOf<Offset>()
        for (p in sorted) {
            while (lower.size >= 2 && cross(lower[lower.size - 2], lower[lower.size - 1], p) <= 0f) {
                lower.removeAt(lower.size - 1)
            }
            lower.add(p)
        }
        val upper = mutableListOf<Offset>()
        for (p in sorted.reversed()) {
            while (upper.size >= 2 && cross(upper[upper.size - 2], upper[upper.size - 1], p) <= 0f) {
                upper.removeAt(upper.size - 1)
            }
            upper.add(p)
        }
        lower.removeAt(lower.size - 1)
        upper.removeAt(upper.size - 1)
        return lower + upper
    }

    /**
     * 点集的轴对齐外接矩形（凸包退化时使用）。
     */
    private fun boundingRect(points: List<Offset>): List<Offset> {
        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        points.forEach {
            if (it.x < minX) minX = it.x
            if (it.x > maxX) maxX = it.x
            if (it.y < minY) minY = it.y
            if (it.y > maxY) maxY = it.y
        }
        return listOf(
            Offset(minX, minY),
            Offset(maxX, minY),
            Offset(maxX, maxY),
            Offset(minX, maxY),
        )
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
            ?.putBoolean(KEY_IS_REAL, result.isReal)
            ?.putInt(KEY_PLANE_COUNT, result.planeCount)
            ?.putInt(KEY_MESH_COUNT, result.meshCount)
            ?.putString(KEY_OUTLINE, encodeOffsets(result.outline))
            ?.putString(KEY_SCAN_POINTS, encodeOffsets(result.scanPoints))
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
            outline = decodeOffsets(pref.getString(KEY_OUTLINE, null)),
            scanPoints = decodeOffsets(pref.getString(KEY_SCAN_POINTS, null)),
            planeCount = pref.getInt(KEY_PLANE_COUNT, 0),
            meshCount = pref.getInt(KEY_MESH_COUNT, 0),
            isReal = pref.getBoolean(KEY_IS_REAL, false),
        )
    }

    private fun encodeOffsets(list: List<Offset>): String {
        val array = JSONArray()
        list.forEach {
            array.put(JSONArray().put(it.x.toDouble()).put(it.y.toDouble()))
        }
        return array.toString()
    }

    private fun decodeOffsets(raw: String?): List<Offset> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).map {
                val pair = array.getJSONArray(it)
                Offset(pair.getDouble(0).toFloat(), pair.getDouble(1).toFloat())
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
