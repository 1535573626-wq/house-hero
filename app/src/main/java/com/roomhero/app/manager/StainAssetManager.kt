package com.roomhero.app.manager

import com.pico.spatial.core.ecs.resource.MeshResource
import com.roomhero.app.model.StainType
import com.roomhero.app.model.toTripoCategory
import com.roomhero.app.network.TripoClient
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeout

/**
 * 污渍 3D 模型预加载管理器。
 *
 * 在进入清洁模式前，根据用户选中的污渍类型并发调用 Tripo API 生成对应模型。
 * 生成成功的模型会按污渍类型复用，失败或无网络时返回 null，游戏侧使用程序化 fallback。
 */
object StainAssetManager {

    private val cache = mutableMapOf<StainType, MeshResource>()

    /**
     * 为 [types] 中的每种污渍类型预加载一个 Tripo 模型。
     *
     * @param types 需要去重的污渍类型集合
     * @param timeoutMs 单个模型最大等待时间，默认 20 秒
     * @return 生成成功的类型 -> 模型映射
     */
    suspend fun preload(
        types: Set<StainType>,
        timeoutMs: Long = 20_000L,
    ): Map<StainType, MeshResource> = coroutineScope {
        val results = mutableMapOf<StainType, MeshResource>()

        types
            .filter { it !in cache }
            .map { type ->
                async {
                    try {
                        val category = type.toTripoCategory()
                        withTimeout(timeoutMs) {
                            TripoClient.tryGenerateCategory(category)
                        }?.let { mesh ->
                            synchronized(cache) { cache[type] = mesh }
                            synchronized(results) { results[type] = mesh }
                        }
                    } catch (_: CancellationException) {
                        // 用户取消或超时，静默使用 fallback
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }
            .awaitAll()

        // 把缓存中已有的也合并进结果
        synchronized(cache) {
            types.forEach { type ->
                cache[type]?.let { results[type] = it }
            }
        }
        results
    }

    fun get(type: StainType): MeshResource? = synchronized(cache) { cache[type] }

    fun clear() = synchronized(cache) { cache.clear() }
}
