# Tripo Token 使用计划

> 当前余额：约 5000 积分，预计可生成 ~200 个 3D 模型。  
> 目标：让 House Hero 的奖励/污渍/工具/容器系统既能展示真实 AI 生成能力，又不浪费积分。  
> 状态：`TripoClient` v3 接口、本地缓存、并发加载、生成中 loading 占位、assets 预置加载管道、`TripoModelCatalog` 分类清单已全部实现；**真实 API 调用需在真机或可直连 `openapi.tripo3d.ai` 的网络下验证**。Release APK 与 Emulator 演示视频已就绪。

## 1. 原计划：奖励模型

**最初计划：游戏结束后点击「生成 3D 奖励」时，按分数生成奖杯/奖牌/皇冠等奖励模型。**

这是最直接、最安全的用法：
- 触发频率低（只有游戏结束才生成）
- 与比赛评分维度「AI/ML 能力」强相关
- 失败可 fallback 五角星，不影响核心玩法

## 2. 扩展用法分析（可以，但要控制）

既然你想「不止奖杯」，以下是可行的扩展方向，按推荐程度排序：

### 2.1 整理模式：目标收纳容器 3D 模型（强烈推荐）
整理模式的真实桌面上已经有真实物品，不应该再叠加一个虚拟书/杯子（会穿模）。

Tripo 在这里的合理用法是生成**目标收纳容器**：
- 当 SpatialML 识别出桌上有书 → 生成一个**书架**虚线模型，提示用户把书放回去
- 识别出杯子 → 生成一个**杯架/托盘**虚线模型
- 识别出充电器 → 生成一个**收纳盒**虚线模型
- 识别出玩具 → 生成一个**玩具箱**虚线模型

**优点**：既展示 AI 3D 生成，又不和真实物品冲突；收纳建议更直观。  
**积分消耗**：4 类容器 × 1 个模型 = 4 个（~100 积分），缓存复用。

### 2.2 家具模式：预置家具模型库（推荐）
把 Furniture 模式的可拖动方块替换成常见家具模型：
- `small sofa`, `wooden cabinet`, `bedside table`, `bookshelf`

**为什么不建议用 Tripo 生成「用户自己的家具」？**
- Tripo 主能力是 text-to-3D，image-to-3D 成本高、耗时长
- 每个用户家里家具不同，逐个拍照生成会消耗大量积分且体验断续
- 更实际的做法：预置常见家具库 + 用 MeshTrackingManager 识别真实家具轮廓作为碰撞/空间参考

**优点**：与「真实房间布局规划」主题契合，可控、可复用。  
**积分消耗**：4-6 个模型（~100-150 积分），放入 assets 缓存。

### 2.3 成就徽章/头像（中等推荐）
根据玩家历史数据生成小徽章：
- `speedrun crown`, `perfect cleaner medal`, `organizer badge`

**优点**：增加收藏感和复玩动力。  
**积分消耗**：5-10 个模型，仅在成就解锁时生成。

### 2.4 场景主题装饰（谨慎）
为房间添加主题装饰：
- 节日主题：圣诞树、灯笼
- 游戏主题：宝箱、魔法阵

**风险**：容易变成一次性炫技，消耗积分快。  
**建议**：只预生成 2-3 个放入 assets，不走实时 API。

### 2.5 不推荐用法
- **每次游戏随机生成新模型**：积分消耗不可控
- **根据用户语音/文字实时生成**：延迟高、失败率高
- **替代所有本地程序化模型**：没必要，方块/彩带本地效果已足够

## 3. Token 使用原则

无论扩展到哪里，都遵守：
1. **分类固定**：每类只生成 1 个代表模型
2. **三级缓存**：内存 + 本地文件 + assets 预置
3. **失败降级**：任何 API 失败都不影响游戏继续
4. **触发可控**：只在特定游戏事件触发，不自动预加载

## 4. 积分消耗模型估算

| 行为 | 单次消耗 | 备注 |
|---|---|---|
| 文本生成 3D 模型（text_to_model） | ~25 积分 | Tripo v2 标准档位 |
| 失败重试 | 不扣费 | 仅成功出模型扣费 |

按 25 积分/个计算：
- 5000 积分 ≈ **200 个模型**

## 5. assets 预置模型管道

为比赛演示稳定性，新增 `assets/tripo/` 目录与 `TripoModelCatalog`：

- 所有模型按 `TripoModelCategory` 固定分类与 prompt
- 运行时优先查找 `assets/tripo/{category.id}.glb`
- 未找到则走本地文件缓存 → Tripo API → 程序化 fallback
- `assets/tripo/tripo_manifest.json` 列出全部 20 个计划模型

这样可以在其他机器/网络环境下先用少量积分生成 GLB，放入 assets 后直接打包，现场不依赖实时 API。

## 6. 避免重复消耗：三级缓存策略

### 5.1 内存缓存（同一次 App 生命周期）
`TripoClient` 已用 `Map<String, MeshResource>` 缓存，相同 prompt 只请求一次。

### 5.2 本地文件缓存（跨 App 生命周期）
下载的 GLB 文件保存到 `context.cacheDir/tripo_models/`。  
如果本地已有该 prompt 对应的 GLB，直接从存储加载，**不再调用 API**。

### 5.3 预置模型兜底（assets）
为避免演示时网络抖动或积分耗尽，可预先用少量积分生成典型 GLB，放入 `app/src/main/assets/tripo/`。  
运行时优先检查 assets，没有再走 API。

## 6. Prompt 策略：少而精

不根据具体场景动态生成 prompt，只按**固定类别**生成：

| 类别 | 用途 | Prompt 示例 |
|---|---|---|
| 金牌奖杯 | 奖励金牌 | `shiny golden trophy, low poly, game asset` |
| 银牌奖杯 | 奖励银牌 | `silver medal trophy, low poly, game asset` |
| 铜牌奖杯 | 奖励铜牌 | `bronze trophy, low poly, game asset` |
| 书架 | 整理模式容器 | `small bookshelf, low poly, game asset` |
| 杯架/托盘 | 整理模式容器 | `cup tray, low poly, game asset` |
| 收纳盒 | 整理模式容器 | `storage box, low poly, game asset` |
| 玩具箱 | 整理模式容器 | `toy box, low poly, game asset` |
| 小沙发 | 家具模式 | `small sofa, low poly, game asset` |
| 木柜 | 家具模式 | `wooden cabinet, low poly, game asset` |
| 落叶堆 | 清洁模式污渍 | `pile of autumn leaves, low poly, game asset` |
| 泥巴块 | 清洁模式污渍 | `mud blob, low poly, game asset` |
| 水渍 | 清洁模式污渍 | `water puddle, low poly, transparent, game asset` |
| 岩浆斑块 | 清洁模式污渍 | `magma patch, low poly, glowing, game asset` |
| 灰尘团 | 清洁模式污渍 | `dust cloud, low poly, game asset` |
| 吸尘器 | 清洁工具光标 | `vacuum cleaner, low poly, game asset` |
| 洗地机 | 清洁工具光标 | `mop bucket, low poly, game asset` |
| 抹布 | 清洁工具光标 | `cleaning cloth, low poly, game asset` |

同一类别多次使用时复用缓存，**不重复扣费**。

## 7. 推荐执行步骤（分阶段花积分）

### Phase 1：接口联调（1-2 个模型 ≈ 25-50 积分）
- 在 `local.properties` 填入 token（当前已填）
- 在真机或可访问 `openapi.tripo3d.ai` 的网络下运行
- 运行任意模式到结束，点击「生成 3D 奖励」
- 确认：任务创建 → 轮询 → 下载 GLB → `MeshResource.load` 成功显示
- 如果当前环境无法联网，可先用其他机器生成 1-2 个 GLB，放入 `app/src/main/assets/tripo/` 作为预置模型验证加载链路

### Phase 2：扩展物品/家具模型（8-12 个模型 ≈ 200-300 积分）
- 生成整理模式 4 类物品
- 生成家具模式 4-6 类家具
- 挑选效果好的放入 `assets/tripo/`
- 修改代码优先加载 assets，没有再走 API

### Phase 3：真机演示与比赛（按需）
- 比赛/演示前确保 assets 已打包
- 真机上展示真实 AI 生成流程 1-2 次（消耗 25-50 积分）
- 其余情况用本地 assets，不消耗积分

## 8. 降级策略

任何情况下，Tripo API 失败或 token 为空都自动 fallback 到**程序化五角星或本地方块**。  
用户不会看到崩溃或空白。

## 9. 预算分配建议

| 阶段 | 预计消耗 | 累计 |
|---|---|---|
| 接口联调 | 25-50 | 25-50 |
| 扩展物品/家具模型（8-12 个） | 200-300 | 225-350 |
| 真机测试/演示 | 25-75 | 250-425 |
| 比赛现场演示预留 | 50-100 | 300-525 |
| **安全余量** | - | 4475+ |

结论：**即使扩展物品和家具，5000 积分仍然非常充裕**。

## 10. 风险与应对

| 风险 | 应对 |
|---|---|
| Tripo API 字段与代码不匹配 | Phase 1 只花 1 个模型验证，确认响应结构 |
| GLB 文件 PICO 加载失败 | fallback 五角星 + 预置 assets |
| 积分误耗 | 三级缓存 + assets 优先 + 限制 prompt 种类 |
| 真机无网络 | assets 兜底，不依赖实时 API |

## 11. 下一步需要你确认

1. **是否扩展整理模式的 4 类物品模型？**（强烈推荐，约 100 积分）
2. **是否扩展家具模式的 4-6 类家具模型？**（推荐，约 100-150 积分）
3. **是否先只跑 Phase 1 联调**（1 个奖杯 ≈ 25 积分）验证接口可用？
