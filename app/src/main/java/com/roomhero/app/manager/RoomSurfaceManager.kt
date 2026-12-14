package com.roomhero.app.manager

import android.util.Log
import com.pico.spatial.core.lifecycle.Cancellable
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector2
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.sense.base.AnchorUpdate
import com.pico.spatial.sense.base.SemanticLabelType
import com.pico.spatial.sense.mesh.MeshAnchor
import com.pico.spatial.sense.mesh.MeshTrackingManager
import com.pico.spatial.sense.plane.PlaneAnchor
import com.pico.spatial.sense.plane.PlaneOrientation
import com.pico.spatial.sense.plane.PlaneTrackingManager
import java.util.UUID
import kotlin.math.atan2
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "RoomSurface"

/**
 * 描述检测到的地面表面。
 *
 * @param anchorUUID 真实平面锚点的 UUID；若是 fallback 则为 null
 * @param position 表面的世界位置
 * @param rotation 表面的世界旋转（四元数）
 * @param bounds 平面 bounding box 尺寸（x=宽，y=深，单位：米）
 * @param isFallback 是否为 Emulator/未检测到平面时的虚拟地面
 */
data class FloorSurface(
    val anchorUUID: UUID?,
    val position: Vector3,
    val rotation: Quat,
    val bounds: Vector2,
    val isFallback: Boolean = false,
) {
    /** 地面的世界 Y 高度。 */
    val floorY: Float get() = position.y
}

/**
 * 房间表面管理器。
 *
 * 负责启动 [PlaneTrackingManager] / [MeshTrackingManager] 并收集：
 * - 地面（FLOOR）/桌面（TABLE）平面
 * - 真实家具/物体的空间网格（SOFA、CHAIR、CABINET、BED 等语义）
 *
 * 提供 [awaitFloor] / [awaitTable] 在超时后返回 fallback 表面，保证无真机/Emulator 也能跑。
 */
object RoomSurfaceManager {

    private val floorAnchors = mutableMapOf<UUID, PlaneAnchor>()
    private val tableAnchors = mutableMapOf<UUID, PlaneAnchor>()
    private val furnitureMeshes = mutableMapOf<UUID, MeshAnchor>()
    private var planeSubscription: Cancellable? = null
    private var meshSubscription: Cancellable? = null

    /**
     * 锚点失效回调（REMOVED 或明显位移）。
     *
     * 借鉴官方 Sample-SpatialMesh 的 UUID 三态思路，做最简版：
     * 只通知下游"这个 UUID 不能用了"，由下游销毁对应污渍，不重建、不加载网格。
     */
    var onAnchorInvalidated: ((UUID) -> Unit)? = null

    private fun movedEnough(a: Vector3, b: Vector3, eps: Float = 0.05f): Boolean =
        kotlin.math.abs(a.x - b.x) > eps ||
            kotlin.math.abs(a.y - b.y) > eps ||
            kotlin.math.abs(a.z - b.z) > eps

    /**
     * 启动平面追踪与空间网格追踪，并订阅锚点更新。
     */
    fun start() {
        startPlaneTracking()
        startMeshTracking()
    }

    private fun startPlaneTracking() {
        if (planeSubscription != null) return

        planeSubscription = PlaneTrackingManager.subscribeAnchorUpdate { event ->
            val anchor = event.anchor
            when (event.event) {
                AnchorUpdate.Event.ADDED,
                AnchorUpdate.Event.UPDATED,
                // SDK 的 LOADED 事件用于补齐已存在的锚点快照，同样需要缓存
                AnchorUpdate.Event.LOADED -> {
                    when (anchor.semantics) {
                        SemanticLabelType.FLOOR -> floorAnchors[anchor.anchorUUID] = anchor
                        SemanticLabelType.TABLE -> tableAnchors[anchor.anchorUUID] = anchor
                        else -> {
                            // 语义未识别（FLOOR 之外的 UNKNOWN）时，用平面朝向兜底判定地面：
                            // 真机上语义识别经常返回 UNKNOWN，若只认 FLOOR 会导致完全扫不到地面。
                            if (anchor.planeOrientation == PlaneOrientation.HORIZONTAL_UPWARD) {
                                floorAnchors[anchor.anchorUUID] = anchor
                            }
                        }
                    }
                }
                AnchorUpdate.Event.REMOVED -> {
                    floorAnchors.remove(anchor.anchorUUID)
                    tableAnchors.remove(anchor.anchorUUID)
                }
                else -> {}
            }
        }
        PlaneTrackingManager.start()

        // 主动拉取一次快照，避免订阅前已存在的锚点被遗漏
        CoroutineScope(Dispatchers.Default).launch {
            delay(500L)
            val anchors = withTimeoutOrNull(3000L) { PlaneTrackingManager.loadAllAnchors() }
            anchors?.forEach { anchor ->
                when (anchor.semantics) {
                    SemanticLabelType.FLOOR -> floorAnchors[anchor.anchorUUID] = anchor
                    SemanticLabelType.TABLE -> tableAnchors[anchor.anchorUUID] = anchor
                    else -> if (anchor.planeOrientation == PlaneOrientation.HORIZONTAL_UPWARD) {
                        floorAnchors[anchor.anchorUUID] = anchor
                    }
                }
            }
            Log.i(TAG, "plane snapshot: ${anchors?.size ?: 0} anchors, floor=${floorAnchors.size}")
        }
    }

    private fun startMeshTracking() {
        if (meshSubscription != null) return

        meshSubscription = MeshTrackingManager.subscribeAnchorUpdate { event ->
            val anchor = event.anchor
            when (event.event) {
                AnchorUpdate.Event.ADDED,
                AnchorUpdate.Event.LOADED -> {
                    furnitureMeshes[anchor.anchorUUID] = anchor
                }
                AnchorUpdate.Event.UPDATED -> {
                    val old = furnitureMeshes.put(anchor.anchorUUID, anchor)
                    // 家具被挪动（位移超过阈值）时，旧位置的污渍会悬空，通知下游销毁
                    if (old != null && movedEnough(old.transform.position, anchor.transform.position)) {
                        Log.i(TAG, "mesh anchor moved: ${anchor.anchorUUID}")
                        onAnchorInvalidated?.invoke(anchor.anchorUUID)
                    }
                }
                AnchorUpdate.Event.REMOVED -> {
                    furnitureMeshes.remove(anchor.anchorUUID)
                    Log.i(TAG, "mesh anchor removed: ${anchor.anchorUUID}")
                    onAnchorInvalidated?.invoke(anchor.anchorUUID)
                }
                else -> {}
            }
        }
        MeshTrackingManager.start()

        // 主动拉取一次快照，避免订阅前已存在的网格被遗漏
        CoroutineScope(Dispatchers.Default).launch {
            delay(500L)
            val anchors = withTimeoutOrNull(3000L) { MeshTrackingManager.loadAllAnchors() }
            anchors?.forEach { furnitureMeshes[it.anchorUUID] = it }
            Log.i(TAG, "mesh snapshot: ${anchors?.size ?: 0} anchors")
        }
    }

    /**
     * 停止追踪并清空缓存。
     */
    fun stop() {
        planeSubscription?.cancel()
        planeSubscription = null
        meshSubscription?.cancel()
        meshSubscription = null
        floorAnchors.clear()
        tableAnchors.clear()
        furnitureMeshes.clear()
        PlaneTrackingManager.stop()
        MeshTrackingManager.stop()
    }

    /**
     * 当前已缓存的真实家具网格数量（按语义过滤）。
     */
    fun furnitureMeshCount(type: SemanticLabelType): Int =
        furnitureMeshes.values.count { type in it.semantics }

    /**
     * 获取指定语义类型的所有家具网格。
     *
     * 会剔除明确不可清洁的表面（窗/门/屏幕/帘/天花板等），
     * 避免在这些现实中不处理、扫描又不稳的地方生成虚拟污渍。
     */
    fun getFurnitureMeshes(type: SemanticLabelType): List<MeshAnchor> =
        furnitureMeshes.values.filter { anchor ->
            type in anchor.semantics &&
                com.roomhero.app.model.SurfaceCleanability.isCleanable(anchor.semantics)
        }

    /**
     * 获取当前已缓存的所有空间网格（含家具、物体、未知语义等）。
     */
    fun getAllFurnitureMeshes(): List<MeshAnchor> = furnitureMeshes.values.toList()

    /**
     * 识别出的"桌类"家具（桌子 / 椅子）。
     *
     * 桌下是开放空间，用户弯腰时应该能看到并清洁地面污渍；
     * 沙发、床、柜子这类"实心到地面"的家具则没有桌下空间。
     *
     * 语义识别在真机上经常缺失（返回 UNKNOWN），因此除了 TABLE/CHAIR 语义，
     * 还会用"桌面高度 + 底部悬空 + 尺寸足够大"的几何特征兜底判断。
     */
    fun tableLikeMeshes(): List<MeshAnchor> = furnitureMeshes.values.filter { anchor ->
        // 先剔除窗/门/屏幕等不可清洁面，避免把电视柜当成桌下空间
        if (!com.roomhero.app.model.SurfaceCleanability.isCleanable(anchor.semantics)) {
            return@filter false
        }
        if (anchor.semantics.any {
                it == SemanticLabelType.TABLE || it == SemanticLabelType.CHAIR
            }
        ) {
            return@filter true
        }
        val size = anchor.boundingBoxSize
        if (size.x < 0.35f || size.z < 0.35f) return@filter false
        val center = anchor.transform.position
        val bottom = center.y - size.y / 2f
        val top = center.y + size.y / 2f
        top in 0.5f..1.3f && bottom > 0.25f
    }.also { hits ->
        Log.i(
            TAG,
            "tableLikeMeshes: ${hits.size} of ${furnitureMeshes.size} mesh(es)",
        )
    }

    /**
     * 所有地面平面的世界坐标顶点（真实扫描得到的地面轮廓点）。
     *
     * 平面锚点的 [PlaneAnchor.vertices] 是锚点局部坐标，需要用锚点自身的旋转与位置变换到世界坐标。
     * 这里直接使用 [com.pico.spatial.core.math.Transform.quaternion]，避免 quaternion → Euler →
     * quaternion 的往返转换带来的精度损失与万向节问题。
     */
    fun floorPolygonPoints(): List<Vector3> {
        val points = mutableListOf<Vector3>()
        floorAnchors.values.forEach { anchor ->
            points.addAll(floorFrameOf(anchor).points)
        }
        return points
    }

    /**
     * 所有空间网格（房间结构、家具、杂物）的世界坐标顶点，用于生成真实房间地图。
     *
     * @param maxPoints 最多返回的点数，超出时按均匀间隔抽样，避免小地图与存档过大。
     */
    fun roomMeshPoints(maxPoints: Int = 600): List<Vector3> {
        val all = mutableListOf<Vector3>()
        furnitureMeshes.values.forEach { anchor ->
            val rotation = anchor.transform.quaternion
            val origin = anchor.transform.position
            anchor.vertices.forEach { local ->
                all.add(origin + rotation.rotateVector(local))
            }
        }
        if (all.size <= maxPoints) return all
        val step = all.size / maxPoints
        return all.filterIndexed { index, _ -> index % step == 0 }.take(maxPoints)
    }

    /**
     * 地面平面的世界坐标系描述。
     *
     * @param points 地面顶点的世界坐标
     * @param yaw 地面坐标系绕 Y 轴的偏航角（弧度）
     * @param width 沿地面局部 X 轴的宽度（米）
     * @param depth 沿地面局部 Z 轴的深度（米）
     */
    private data class FloorFrame(
        val points: List<Vector3>,
        val yaw: Float,
        val width: Float,
        val depth: Float,
    )

    /**
     * 计算地面平面的世界坐标与朝向。
     *
     * 平面锚点的局部顶点轴向约定在不同设备/版本上可能是"平面位于局部 XZ 平面"，
     * 也可能是"平面位于局部 XY 平面"。这里把两种映射都算一遍，
     * 取在 XZ 投影下面积更大的那一种（真实地面是一个有面积的区域，
     * 错误的映射会退化成一条线），并据此反推出地面的偏航角与尺寸，
     * 这样污渍摆放的朝向与真实地面保持一致，而不依赖对 SDK 内部约定的猜测。
     */
    private fun floorFrameOf(anchor: PlaneAnchor): FloorFrame {
        val rotation = anchor.transform.quaternion
        val origin = anchor.transform.position
        val local = anchor.vertices
        if (local.isEmpty()) {
            return FloorFrame(emptyList(), 0f, 0f, 0f)
        }

        fun map(vertices: List<Vector3>): List<Vector3> =
            vertices.map { origin + rotation.rotateVector(it) }

        // 直接映射：局部 (x, y, z) 原样旋转
        val direct = map(local)
        // 交换映射：把局部 Y/Z 互换，适配"平面位于局部 XY 平面"的约定
        val swapped = map(local.map { Vector3(it.x, it.z, it.y) })

        fun xzArea(points: List<Vector3>): Float {
            if (points.size < 3) return 0f
            var minX = Float.MAX_VALUE
            var maxX = -Float.MAX_VALUE
            var minZ = Float.MAX_VALUE
            var maxZ = -Float.MAX_VALUE
            points.forEach {
                if (it.x < minX) minX = it.x
                if (it.x > maxX) maxX = it.x
                if (it.z < minZ) minZ = it.z
                if (it.z > maxZ) maxZ = it.z
            }
            return (maxX - minX) * (maxZ - minZ)
        }

        val useSwapped = xzArea(swapped) > xzArea(direct)
        val points = if (useSwapped) swapped else direct

        // 地面局部 +Z 轴在世界中的方向，用于反推偏航角
        val localForward = if (useSwapped) Vector3(0f, 1f, 0f) else Vector3(0f, 0f, 1f)
        val forward = rotation.rotateVector(localForward)
        val yaw = Math.toDegrees(atan2(forward.x.toDouble(), forward.z.toDouble())).toFloat()

        // 地面局部 +X 轴在世界中的方向
        val right = rotation.rotateVector(Vector3(1f, 0f, 0f))
        var width = 0f
        var depth = 0f
        if (points.isNotEmpty()) {
            var minRight = Float.MAX_VALUE
            var maxRight = -Float.MAX_VALUE
            var minForward = Float.MAX_VALUE
            var maxForward = -Float.MAX_VALUE
            points.forEach {
                val rel = it - origin
                val r = rel.x * right.x + rel.z * right.z
                val f = rel.x * forward.x + rel.z * forward.z
                if (r < minRight) minRight = r
                if (r > maxRight) maxRight = r
                if (f < minForward) minForward = f
                if (f > maxForward) maxForward = f
            }
            width = maxRight - minRight
            depth = maxForward - minForward
        }

        return FloorFrame(points, yaw, width, depth)
    }

    /** 已检测到的地面平面数量。 */
    fun floorPlaneCount(): Int = floorAnchors.size

    /** 已检测到的空间网格数量（房间结构与家具）。 */
    fun meshAnchorCount(): Int = furnitureMeshes.size

    /**
     * 当前地面高度（世界 Y）。
     *
     * 未检测到真实地面时返回 0，保证光标始终落在某个水平面上。
     */
    fun currentFloorY(): Float {
        val anchor = floorAnchors.values.maxByOrNull {
            it.boundingBoxSize.x * it.boundingBoxSize.y
        } ?: return 0f
        return anchor.transform.position.y
    }

    /**
     * 等待检测到指定语义的真实家具网格，[timeoutMillis] 内未检测到则返回 null。
     */
    suspend fun awaitFurnitureMesh(
        type: SemanticLabelType,
        timeoutMillis: Long = 5000L,
    ): MeshAnchor? {
        start()

        return withTimeoutOrNull(timeoutMillis) {
            var mesh: MeshAnchor? = null
            while (mesh == null) {
                mesh = getFurnitureMeshes(type).maxByOrNull {
                    it.boundingBoxSize.x * it.boundingBoxSize.y * it.boundingBoxSize.z
                }
                if (mesh == null) delay(200L)
            }
            mesh
        }
    }

    /**
     * 等待检测到地面平面，[timeoutMillis] 内未检测到则返回 fallback 虚拟地面。
     */
    suspend fun awaitFloor(timeoutMillis: Long = 5000L): FloorSurface {
        start()

        val detected: FloorSurface? = withTimeoutOrNull(timeoutMillis) {
            var floor: FloorSurface? = null
            while (floor == null) {
                floor = pickBestFloor()
                if (floor == null) delay(200L)
            }
            floor
        }

        return detected ?: createFallbackFloor()
    }

    /**
     * 等待检测到桌面平面，[timeoutMillis] 内未检测到则返回 fallback 虚拟桌面。
     */
    suspend fun awaitTable(timeoutMillis: Long = 5000L): FloorSurface {
        start()

        val detected: FloorSurface? = withTimeoutOrNull(timeoutMillis) {
            var table: FloorSurface? = null
            while (table == null) {
                table = pickBestTable()
                if (table == null) delay(200L)
            }
            table
        }

        return detected ?: createFallbackTable()
    }

    /**
     * 当前已缓存的真实地面数量。
     */
    fun floorCount(): Int = floorAnchors.size

    private fun pickBestTable(): FloorSurface? = pickBestSurface(tableAnchors)

    private fun pickBestSurface(anchors: Map<UUID, PlaneAnchor>): FloorSurface? {
        val anchor = anchors.values.maxByOrNull {
            it.boundingBoxSize.x * it.boundingBoxSize.y
        } ?: return null
        return FloorSurface(
            anchorUUID = anchor.anchorUUID,
            position = anchor.transform.position,
            rotation = anchor.transform.rotation.toQuat(),
            bounds = anchor.boundingBoxSize,
            isFallback = false,
        )
    }

    /**
     * 选择最适合作为地面的平面，并给出与该地面朝向一致的坐标系。
     *
     * 地面朝向由真实顶点反推（见 [floorFrameOf]），避免依赖 SDK 内部的局部轴向约定。
     */
    private fun pickBestFloor(): FloorSurface? {
        val anchor = floorAnchors.values.maxByOrNull {
            it.boundingBoxSize.x * it.boundingBoxSize.y
        } ?: return null
        val frame = floorFrameOf(anchor)
        val bounds = anchor.boundingBoxSize
        // 反推出的尺寸更贴近真实地面；顶点缺失时退回 SDK 提供的包围盒
        val width = if (frame.width > 0.05f) frame.width else bounds.x
        val depth = if (frame.depth > 0.05f) frame.depth else bounds.y
        return FloorSurface(
            anchorUUID = anchor.anchorUUID,
            position = anchor.transform.position,
            rotation = EulerAngles(0f, frame.yaw, 0f).toQuat(),
            bounds = Vector2(width, depth),
            isFallback = false,
        )
    }

    private fun createFallbackFloor(): FloorSurface {
        return FloorSurface(
            anchorUUID = null,
            position = Vector3(0f, 0f, 0f),
            rotation = Quat.identity(),
            bounds = Vector2(4f, 4f),
            isFallback = true,
        )
    }

    private fun createFallbackTable(): FloorSurface {
        return FloorSurface(
            anchorUUID = null,
            position = Vector3(0f, 0.8f, 0f),
            rotation = Quat.identity(),
            bounds = Vector2(1.5f, 1f),
            isFallback = true,
        )
    }
}
