package com.roomhero.app.manager

import android.content.Context
import android.content.SharedPreferences
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.sense.base.SemanticLabelType
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

private const val PREFS_NAME = "house_hero_baseline"
private const val KEY_BASELINE = "room_baseline"
private const val KEY_HAS_BASELINE = "has_baseline"

/**
 * 整洁房间基线中的单个物品记录。
 */
data class BaselineItem(
    val anchorUUID: UUID,
    val label: String,
    val position: Vector3,
    val rotation: Quat,
    val size: Vector3,
    val containerUUID: UUID? = null, // 所属容器/家具，如衣柜
    val containerLabel: String? = null,
)

/**
 * 整洁房间基线。
 */
data class RoomBaseline(
    val scannedAt: Long,
    val items: List<BaselineItem>,
)

/**
 * 整洁房间基线管理器。
 *
 * - 第一次使用整理模式时扫描并保存「整齐状态」
 * - 后续使用时加载基线，对比当前物品位置找出乱放物品
 * - 为每个乱放物品提供「正确位置」目标
 */
object RoomBaselineManager {

    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    /**
     * 是否已保存过整洁基线。
     */
    fun hasBaseline(): Boolean {
        return prefs?.getBoolean(KEY_HAS_BASELINE, false) ?: false
    }

    /**
     * 扫描当前所有真实小物体 mesh 并保存为整洁基线。
     */
    fun scanAndSaveBaseline() {
        val pref = prefs ?: return
        val meshes = RoomSurfaceManager.getAllFurnitureMeshes()
            .filter { mesh ->
                // 排除地面、墙面、大件家具，保留桌面上的小物体
                val volume = mesh.boundingBoxSize.x * mesh.boundingBoxSize.y * mesh.boundingBoxSize.z
                SemanticLabelType.TABLE !in mesh.semantics &&
                    SemanticLabelType.FLOOR !in mesh.semantics &&
                    volume in 0.0005f..0.08f &&
                    mesh.boundingBoxSize.y <= 0.40f
            }

        val items = meshes.map { mesh ->
            BaselineItem(
                anchorUUID = mesh.anchorUUID,
                label = OrganizeManager.inferLabel(mesh.boundingBoxSize),
                position = mesh.transform.position,
                rotation = mesh.transform.rotation.toQuat(),
                size = mesh.boundingBoxSize,
                containerUUID = findNearestContainer(mesh.transform.position, meshes),
                containerLabel = findNearestContainerLabel(mesh.transform.position, meshes),
            )
        }

        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("anchorUUID", item.anchorUUID.toString())
                    put("label", item.label)
                    put("x", item.position.x)
                    put("y", item.position.y)
                    put("z", item.position.z)
                    put("qx", item.rotation.x)
                    put("qy", item.rotation.y)
                    put("qz", item.rotation.z)
                    put("qw", item.rotation.w)
                    put("sx", item.size.x)
                    put("sy", item.size.y)
                    put("sz", item.size.z)
                    put("containerUUID", item.containerUUID?.toString() ?: "")
                    put("containerLabel", item.containerLabel ?: "")
                },
            )
        }

        pref.edit()
            .putString(KEY_BASELINE, array.toString())
            .putBoolean(KEY_HAS_BASELINE, true)
            .putLong("baseline_scanned_at", System.currentTimeMillis())
            .apply()
    }

    /**
     * 加载保存的整洁基线。
     */
    fun loadBaseline(): RoomBaseline? {
        val pref = prefs ?: return null
        if (!pref.getBoolean(KEY_HAS_BASELINE, false)) return null
        val json = pref.getString(KEY_BASELINE, null) ?: return null

        val items = mutableListOf<BaselineItem>()
        val array = JSONArray(json)
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            items.add(
                BaselineItem(
                    anchorUUID = UUID.fromString(obj.getString("anchorUUID")),
                    label = obj.optString("label", "Item"),
                    position = Vector3(
                        obj.getDouble("x").toFloat(),
                        obj.getDouble("y").toFloat(),
                        obj.getDouble("z").toFloat(),
                    ),
                    rotation = Quat(
                        obj.getDouble("qx").toFloat(),
                        obj.getDouble("qy").toFloat(),
                        obj.getDouble("qz").toFloat(),
                        obj.getDouble("qw").toFloat(),
                    ),
                    size = Vector3(
                        obj.getDouble("sx").toFloat(),
                        obj.getDouble("sy").toFloat(),
                        obj.getDouble("sz").toFloat(),
                    ),
                    containerUUID = obj.optString("containerUUID", "").takeIf { it.isNotBlank() }
                        ?.let { UUID.fromString(it) },
                    containerLabel = obj.optString("containerLabel", "").takeIf { it.isNotBlank() },
                ),
            )
        }
        return RoomBaseline(
            scannedAt = pref.getLong("baseline_scanned_at", 0L),
            items = items,
        )
    }

    /**
     * 对比当前扫描 mesh 与基线，返回乱放的物品列表（当前位置 + 目标基线位置）。
     */
    fun detectMisplacedItems(): List<MisplacedItem> {
        val baseline = loadBaseline() ?: return emptyList()
        val currentMeshes = RoomSurfaceManager.getAllFurnitureMeshes()
            .filter { mesh ->
                val volume = mesh.boundingBoxSize.x * mesh.boundingBoxSize.y * mesh.boundingBoxSize.z
                SemanticLabelType.TABLE !in mesh.semantics &&
                    SemanticLabelType.FLOOR !in mesh.semantics &&
                    volume in 0.0005f..0.08f &&
                    mesh.boundingBoxSize.y <= 0.40f
            }

        val misplaced = mutableListOf<MisplacedItem>()

        // 1. 检查基线中的物品是否还在正确位置
        baseline.items.forEach { baselineItem ->
            val current = currentMeshes.find { it.anchorUUID == baselineItem.anchorUUID }
            if (current != null) {
                val dist = distance(current.transform.position, baselineItem.position)
                if (dist > 0.15f) {
                    misplaced.add(
                        MisplacedItem(
                            anchorUUID = baselineItem.anchorUUID,
                            label = baselineItem.label,
                            currentPosition = current.transform.position,
                            targetPosition = baselineItem.position,
                            size = current.boundingBoxSize,
                            containerLabel = baselineItem.containerLabel,
                        ),
                    )
                }
            }
        }

        // 2. 检查是否有基线外的新物品（未在基线中记录）
        currentMeshes.forEach { mesh ->
            val known = baseline.items.any { it.anchorUUID == mesh.anchorUUID }
            if (!known) {
                misplaced.add(
                    MisplacedItem(
                        anchorUUID = mesh.anchorUUID,
                        label = OrganizeManager.inferLabel(mesh.boundingBoxSize),
                        currentPosition = mesh.transform.position,
                        targetPosition = null, // 新物品，需要用户指定或放入默认容器
                        size = mesh.boundingBoxSize,
                        containerLabel = guessDefaultContainer(OrganizeManager.inferLabel(mesh.boundingBoxSize)),
                    ),
                )
            }
        }

        return misplaced.take(8)
    }

    /**
     * 清除基线。
     */
    fun clear() {
        prefs?.edit()?.clear()?.apply()
    }

    private fun findNearestContainer(position: Vector3, meshes: List<com.pico.spatial.sense.mesh.MeshAnchor>): UUID? {
        val containerTypes = listOf(
            SemanticLabelType.CABINET,
            SemanticLabelType.TABLE,
        )
        return meshes
            .filter { mesh -> containerTypes.any { it in mesh.semantics } }
            .minByOrNull { distance(it.transform.position, position) }
            ?.anchorUUID
    }

    private fun findNearestContainerLabel(position: Vector3, meshes: List<com.pico.spatial.sense.mesh.MeshAnchor>): String? {
        val containerTypes = listOf(
            SemanticLabelType.CABINET,
            SemanticLabelType.TABLE,
        )
        val nearest = meshes
            .filter { mesh -> containerTypes.any { it in mesh.semantics } }
            .minByOrNull { distance(it.transform.position, position) }
        return nearest?.semantics?.firstOrNull { it in containerTypes }?.name
    }

    private fun guessDefaultContainer(label: String): String? = when (label) {
        "Book" -> "书架"
        "Cup" -> "杯托"
        "Charger" -> "收纳盒"
        "Clothes" -> "衣柜"
        "Toy" -> "玩具箱"
        else -> "桌面"
    }

    private fun distance(a: Vector3, b: Vector3): Float {
        val dx = a.x - b.x
        val dy = a.y - b.y
        val dz = a.z - b.z
        return kotlin.math.sqrt(dx * dx + dy * dy + dz * dz)
    }
}

/**
 * 检测到的乱放物品。
 */
data class MisplacedItem(
    val anchorUUID: UUID,
    val label: String,
    val currentPosition: Vector3,
    val targetPosition: Vector3?,
    val size: Vector3,
    val containerLabel: String?,
)
