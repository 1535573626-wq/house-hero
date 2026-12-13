package com.roomhero.app.manager

import android.util.Log
import com.pico.spatial.core.ecs.resource.MeshResource
import com.roomhero.app.model.StainType
import com.roomhero.app.model.toTripoCategory
import com.roomhero.app.model.variantAssetNames
import com.roomhero.app.network.TripoClient
import kotlin.coroutines.cancellation.CancellationException
import kotlin.random.Random
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeout

/**
 * 污渍 3D 模型预加载管理器。
 *
 * 策略：
 * 1. 优先加载 assets/tripo/ 中预置的 4 个形态变体 GLB
 * 2. 如果本地没有预置资源，则尝试用 Tripo API 实时生成 1 个 fallback 模型
 * 3. 如果 API 也失败，返回空列表，游戏侧使用程序化 fallback
 *
 * 加载完成后，DirtManager 会在每个污渍位置随机挑选一个形态。
 */
object StainAssetManager {

    private val cache = mutableMapOf<StainType, List<MeshResource>>()

    /**
     * 预加载 [types] 中每种污渍的可用模型列表。
     *
     * @param types 需要去重的污渍类型集合
     * @param timeoutMs 单个 Tripo fallback 最大等待时间，默认 20 秒
     * @return 每种污渍 -> 可用模型列表（可能为空）
     */
    suspend fun preload(
        types: Set<StainType>,
        timeoutMs: Long = 20_000L,
    ): Map<StainType, List<MeshResource>> = coroutineScope {
        val results = mutableMapOf<StainType, List<MeshResource>>()

        types
            .filter { it !in cache }
            .map { type ->
                async {
                    val meshes = loadVariantsFromAssets(type)
                    Log.i("StainAssets", "preload ${type.name}: ${meshes.size}/${type.variantAssetNames().size} variants loaded")
                    if (meshes.isNotEmpty()) {
                        synchronized(cache) { cache[type] = meshes }
                        synchronized(results) { results[type] = meshes }
                    } else {
                        // 没有预置资源时，尝试实时生成一个 fallback
                        try {
                            val category = type.toTripoCategory()
                            withTimeout(timeoutMs) {
                                TripoClient.tryGenerateCategory(category)
                            }?.let { mesh ->
                                synchronized(cache) { cache[type] = listOf(mesh) }
                                synchronized(results) { results[type] = listOf(mesh) }
                            }
                        } catch (_: CancellationException) {
                            // 超时或被取消，静默 fallback
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }
                }
            }
            .awaitAll()

        // 合并缓存中已有的
        synchronized(cache) {
            types.forEach { type ->
                cache[type]?.let { results[type] = it }
            }
        }
        results
    }

    /**
     * 随机挑选一个该污渍类型的模型；没有则返回 null。
     */
    fun randomMesh(type: StainType, random: Random = Random.Default): MeshResource? {
        val list = synchronized(cache) { cache[type] } ?: return null
        return if (list.isNotEmpty()) list.random(random) else null
    }

    private fun loadVariantsFromAssets(type: StainType): List<MeshResource> {
        return type.variantAssetNames().mapNotNull { assetName ->
            TripoClient.loadAssetModel(assetName)
        }
    }

    fun clear() = synchronized(cache) { cache.clear() }
}
