package com.roomhero.app.network

import android.content.Context
import android.util.Log
import android.content.res.AssetManager
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.LoadType
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.resource.MeshModel
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.math.Vector3
import com.roomhero.app.model.TripoModelCategory
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Tripo 3D 模型生成客户端（v3 API）。
 *
 * - 无 token 或 token 为空时返回本地程序化五角星 MeshResource
 * - 有 token 时调用 Tripo v3 API 文本生成 3D 模型，下载 GLB 后加载为 MeshResource
 * - 结果按 prompt 内存缓存 + 本地文件缓存，避免重复请求
 *
 * 使用方法：
 * ```kotlin
 * TripoClient.init(context)
 * TripoClient.setToken("YOUR_TRIPO_API_KEY")
 * val mesh = TripoClient.generate("golden trophy", rank = TripoRank.GOLD)
 * ```
 */
object TripoClient {

    // Tripo v2 已于 2026-10-31 下线，默认使用 v3 中国端点（当前 key 为中国区）。
    // 可在 local.properties 里加 TRIPO_API_ENDPOINT 覆盖，例如 https://openapi.tripo3d.ai/v3
    private var baseUrl: String = "https://openapi.tripo3d.com/v3"
    private const val POLL_INTERVAL_MS = 3000L
    private const val MAX_POLL_SECONDS = 180L

    private var appContext: Context? = null
    private var apiToken: String? = null
    private val cache = mutableMapOf<String, MeshResource>()

    fun init(context: Context) {
        appContext = context.applicationContext
        // 优先级：用户在设置面板运行时填写的 token > 构建期注入的 BuildConfig token
        // 公开分发的构建不嵌入开发者密钥，改由使用者自行填写。
        val runtimeToken = com.roomhero.app.manager.SettingsManager.tripoApiToken()
        if (runtimeToken.isNotBlank()) {
            apiToken = runtimeToken
        } else if (apiToken.isNullOrBlank()) {
            apiToken = com.roomhero.app.BuildConfig.TRIPO_API_TOKEN
        }
        val endpoint = com.roomhero.app.BuildConfig.TRIPO_API_ENDPOINT
        if (endpoint.isNotBlank()) {
            baseUrl = endpoint
        }
    }

    fun setToken(token: String) {
        apiToken = token
    }

    /**
     * 根据 [prompt] 异步生成一个 3D 模型 MeshResource。
     *
     * 无 token 或网络失败时返回本地程序化五角星作为 fallback。
     */
    suspend fun generate(prompt: String, rank: TripoRank = TripoRank.BRONZE): MeshResource? {
        val enhancedPrompt = "${rank.promptPrefix}, low poly, game asset, solid color, centered"
        return generateInternal(enhancedPrompt)
    }

    /**
     * 根据固定分类异步加载/生成一个 3D 模型。
     *
     * 查找顺序：
     * 1. assets/tripo/{category.id}.glb（预置模型，比赛演示最稳定）
     * 2. 本地文件缓存（同一次安装周期内复用）
     * 3. Tripo API 实时生成
     * 4. 程序化 fallback
     */
    suspend fun generateCategory(category: TripoModelCategory): MeshResource? {
        return generateInternal(category.prompt, assetName = "${category.id}.glb", allowFallback = true)
    }

    /**
     * 尝试通过 Tripo API 实时生成模型；无 token、网络失败或生成失败时返回 null，不返回 fallback。
     */
    suspend fun tryGenerateCategory(category: TripoModelCategory): MeshResource? {
        return generateInternal(category.prompt, assetName = "${category.id}.glb", allowFallback = false)
    }

    private suspend fun generateInternal(
        prompt: String,
        assetName: String? = null,
        allowFallback: Boolean = true,
    ): MeshResource? {
        val cacheKey = prompt
        cache[cacheKey]?.let { return it }

        // 1. 尝试加载 assets 预置模型
        assetName?.let {
            loadAssetModel(it)?.also { mesh ->
                cache[cacheKey] = mesh
                return mesh
            }
        }

        // 2. 本地文件缓存
        getCachedFile(prompt)?.let { file ->
            MeshResource.load(file.absolutePath, LoadType.FROM_STORAGE)?.also { mesh ->
                cache[cacheKey] = mesh
                return mesh
            }
        }

        // 3. 调用 Tripo API
        val token = apiToken
        if (token.isNullOrBlank()) {
            return if (allowFallback) getOrCreateFallback() else null
        }

        return withContext(Dispatchers.IO) {
            try {
                // 先快速探测端点可达性，避免在不可达网络下长时间阻塞并占用资源
                if (!isTripoReachable()) {
                    return@withContext if (allowFallback) getOrCreateFallback() else null
                }
                val taskId = createTask(prompt, token)
                val modelUrl = pollTask(taskId, token)
                val glbFile = downloadModel(modelUrl, prompt)
                val mesh = MeshResource.load(glbFile.absolutePath, LoadType.FROM_STORAGE)
                    ?: throw IllegalStateException("MeshResource.load returned null")
                cache[cacheKey] = mesh
                mesh
            } catch (e: Exception) {
                e.printStackTrace()
                if (allowFallback) getOrCreateFallback() else null
            }
        }
    }

    private fun isTripoReachable(): Boolean {
        return try {
            val url = URL("$baseUrl/health")
            val connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                connectTimeout = 3000
                readTimeout = 3000
                setRequestProperty("Accept", "*/*")
            }
            val code = connection.responseCode
            connection.disconnect()
            code in 200..399 || code == 404
        } catch (e: Exception) {
            false
        }
    }

    /**
     * 加载 assets/tripo/[assetName] 中的预置 GLB 模型。
     */
    fun loadAssetModel(assetName: String): MeshResource? {
        val context = appContext ?: return null
        return try {
            context.assets.open("tripo/$assetName").use { input ->
                val bytes = input.readBytes()
                val tempFile = File(context.cacheDir, "tripo_assets/$assetName").apply {
                    parentFile?.mkdirs()
                    writeBytes(bytes)
                }
                val direct: MeshResource? = try {
                    MeshResource.load(tempFile.absolutePath, LoadType.FROM_STORAGE)
                } catch (e: Exception) {
                    Log.d("TripoAsset", "MeshResource.load failed for $assetName: ${e.message}, trying Entity.load")
                    null
                }
                if (direct != null) {
                    // 同样转成全局资源：网格会被多个污渍实体共享，
                    // 不能随任何单个实体的销毁而失效。
                    direct.toGlobal()
                    synchronized(globalMeshes) { globalMeshes += direct }
                    direct
                } else {
                    loadMeshViaEntity(tempFile)
                }
            }
        } catch (e: Exception) {
            Log.w("TripoAsset", "load $assetName failed: ${e.message}", e)
            null
        }
    }

    /**
     * 通过 [Entity.load] 加载 GLB 并取出其中的网格。
     *
     * 注意：`Entity.load` 返回的实体持有网格资源的所有权，一旦该实体被 GC 回收，
     * 网格也会随之失效（后续创建 ModelComponent 会抛 "closed MeshResource"）。
     * 因此这里必须持有实体的强引用，并把它转换为全局资源，让网格的生命周期
     * 与实体解绑、只在显式 close 时释放。
     */
    private fun loadMeshViaEntity(file: File): MeshResource? {
        val entity = Entity.load(file)
        synchronized(loadedAssetEntities) { loadedAssetEntities += entity }
        val mesh = entity.components[ModelComponent::class.java]?.mesh ?: return null
        // 转为全局资源：不再随实体生命周期释放，由 StainAssetManager 在缓存清理时释放
        mesh.toGlobal()
        synchronized(globalMeshes) { globalMeshes += mesh }
        return mesh
    }

    /** 通过 [Entity.load] 加载出来的实体（必须持有，否则网格会被 GC 释放）。 */
    private val loadedAssetEntities = mutableListOf<Entity>()

    /** 已转为全局资源的网格，需要显式释放。 */
    private val globalMeshes = mutableListOf<MeshResource>()

    /**
     * 释放由 [loadMeshViaEntity] 持有的全局网格。
     *
     * 这些网格在整个进程生命周期内共享复用，因此只在应用真正退出时释放。
     */
    fun releaseAssetMeshes() {
        synchronized(globalMeshes) {
            globalMeshes.forEach { runCatching { it.close() } }
            globalMeshes.clear()
        }
        synchronized(loadedAssetEntities) { loadedAssetEntities.clear() }
    }

    private fun createTask(prompt: String, token: String): String {
        val url = URL("$baseUrl/generation/text-to-model")
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Content-Type", "application/json")
            doOutput = true
            connectTimeout = 15000
            readTimeout = 15000
        }

        val body = JSONObject().apply {
            put("prompt", prompt)
            put("model", "v3.1-20260211")
            put("texture", true)
            put("pbr", true)
            put("face_limit", 30000)
            put("auto_size", true)
            put("geometry_quality", "standard")
        }.toString()

        connection.outputStream.use { it.write(body.toByteArray()) }

        val responseCode = connection.responseCode
        val response = if (responseCode in 200..299) {
            connection.inputStream.bufferedReader().use { it.readText() }
        } else {
            connection.errorStream?.bufferedReader()?.use { it.readText() } ?: "HTTP $responseCode"
        }
        val json = JSONObject(response)
        val data = json.optJSONObject("data")
            ?: throw IllegalStateException("Tripo create task failed ($responseCode): $response")
        return data.getString("task_id")
    }

    private suspend fun pollTask(taskId: String, token: String): String {
        val deadline = System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(MAX_POLL_SECONDS)

        while (System.currentTimeMillis() < deadline) {
            delay(POLL_INTERVAL_MS)

            val url = URL("$baseUrl/tasks/$taskId")
            val connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Authorization", "Bearer $token")
                connectTimeout = 15000
                readTimeout = 15000
            }

            val responseCode = connection.responseCode
            val response = if (responseCode in 200..299) {
                connection.inputStream.bufferedReader().use { it.readText() }
            } else {
                connection.errorStream?.bufferedReader()?.use { it.readText() } ?: "HTTP $responseCode"
            }
            val json = JSONObject(response)
            val data = json.optJSONObject("data")
                ?: throw IllegalStateException("Tripo poll task failed ($responseCode): $response")

            val status = data.optString("status", "").lowercase()
            when (status) {
                "success", "completed" -> {
                    val output = data.optJSONObject("output")
                        ?: throw IllegalStateException("Tripo task has no output: $response")
                    return output.getString("model_url")
                }
                "failed", "error", "cancelled" -> throw IllegalStateException("Tripo task failed: $response")
                else -> continue
            }
        }

        throw IllegalStateException("Tripo task polling timeout")
    }

    private fun downloadModel(urlString: String, prompt: String): File {
        val context = appContext ?: throw IllegalStateException("TripoClient not initialized")
        val cacheDir = File(context.cacheDir, "tripo_models").apply { mkdirs() }
        val promptHash = prompt.hashCode().toUInt().toString(16)
        val outputFile = File(cacheDir, "reward_${promptHash}.glb")

        val url = URL(urlString)
        val connection = url.openConnection() as HttpURLConnection
        connection.inputStream.use { input ->
            outputFile.outputStream().use { output ->
                input.copyTo(output)
            }
        }

        return outputFile
    }

    private fun getCachedFile(prompt: String): File? {
        val context = appContext ?: return null
        val cacheDir = File(context.cacheDir, "tripo_models").apply { mkdirs() }
        val promptHash = prompt.hashCode().toUInt().toString(16)
        val file = File(cacheDir, "reward_${promptHash}.glb")
        return if (file.exists() && file.length() > 0) file else null
    }

    private fun getOrCreateFallback(): MeshResource {
        return fallbackStar ?: createStarMesh().also { fallbackStar = it }
    }

    private var fallbackStar: MeshResource? = null

    private fun createStarMesh(): MeshResource {
        val radiusOuter = 0.15f
        val radiusInner = 0.06f
        val height = 0.04f
        val vertices = mutableListOf<Vector3>()
        val indices = mutableListOf<Int>()

        val topCenter = vertices.size
        vertices.add(Vector3(0f, height / 2f, 0f))
        val bottomCenter = vertices.size
        vertices.add(Vector3(0f, -height / 2f, 0f))

        val topStart = vertices.size
        for (i in 0 until 10) {
            val angle = Math.PI * 2 * i / 10 - Math.PI / 2
            val r = if (i % 2 == 0) radiusOuter else radiusInner
            vertices.add(
                Vector3(
                    (r * kotlin.math.cos(angle)).toFloat(),
                    height / 2f,
                    (r * kotlin.math.sin(angle)).toFloat(),
                ),
            )
        }

        val bottomStart = vertices.size
        for (i in 0 until 10) {
            val angle = Math.PI * 2 * i / 10 - Math.PI / 2
            val r = if (i % 2 == 0) radiusOuter else radiusInner
            vertices.add(
                Vector3(
                    (r * kotlin.math.cos(angle)).toFloat(),
                    -height / 2f,
                    (r * kotlin.math.sin(angle)).toFloat(),
                ),
            )
        }

        for (i in 0 until 10) {
            val next = (i + 1) % 10
            indices.add(topCenter)
            indices.add(topStart + next)
            indices.add(topStart + i)
        }

        for (i in 0 until 10) {
            val next = (i + 1) % 10
            indices.add(bottomCenter)
            indices.add(bottomStart + i)
            indices.add(bottomStart + next)
        }

        for (i in 0 until 10) {
            val next = (i + 1) % 10
            val t0 = topStart + i
            val t1 = topStart + next
            val b0 = bottomStart + i
            val b1 = bottomStart + next
            indices.add(t0)
            indices.add(b0)
            indices.add(t1)
            indices.add(t1)
            indices.add(b0)
            indices.add(b1)
        }

        val model = MeshModel(
            positions = vertices,
            triangleIndices = indices,
        )
        return MeshResource.createWithMeshModel(model, name = "fallback_star")
    }
}

enum class TripoRank(val starCount: Int, val promptPrefix: String) {
    GOLD(3, "shiny golden trophy"),
    SILVER(2, "silver medal trophy"),
    BRONZE(1, "bronze trophy"),
}
