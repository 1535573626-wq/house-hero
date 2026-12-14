# PICO 竞品与开源调研结论

> 调研时间：2026-12-14。来源为 PICO 官方应用商店页面与 Pico-Developer GitHub 公开仓库。
> 用途：为「真实房间 VR 清洁游戏」确定可复用模块、自研重点与优先级。

## 一、结论速览

- PICO 商店里**没有**「扫描自家房间 + 清洁」的完整成品，现有的清洁类应用都是**纯 VR 关卡制**（大力水冲、家务大冒险），不接房间网格。
- 因此「真实房间」本身不构成玩法，必须在其上叠加**目标 / 评级 / 清单 / 意外事件**等游戏化层。
- 官方开源示例中，`Sample-SpatialMesh` 是最接近本项目技术闭环的参考实现。
- 环境感知数据（空间网格、逐顶点语义、房间标定）由系统提供且**只读**，第三方应用只能读取与新增自己的空间锚点。

## 二、商城应用

| 应用 | 类型 | 核心功能 | 可借鉴之处 | 完善我们的模块 | 优先级 |
|---|---|---|---|---|---|
| **AirScan**（Laan Labs，PICO Space Pro，免费，早期测试） | 一体机端 3D 扫描工具 | 头显端拍照+深度+头部轨迹采集；墙面逐步长出彩色网格提示覆盖情况；设备端本地处理；产出带纹理房间模型/彩色点云/高斯泼溅/含门窗尺寸的平面图，可导出 GLB、OBJ、PLY、SVG、DXF、PDF | ①扫描进度可视化范式：把「覆盖率」做成实时网格反馈；②全本地处理、不依赖云，符合空间数据合规路径；③官方明示镜面/窗户/纯色过暗表面扫描差 —— 必须做失效兜底 | `RoomScanManager` 扫描进度与就绪门控；`RoomSurfaceManager` 的不可清洁面剔除 | **高** |
| **MR原点家装**（原点视界，免费） | Unity MR 家装工具 | 内置十余款家具模型，在真实环境里摆放、预览、调整 | ①「选中→预览→落地→调整」的真实空间摆放闭环，可同构用于把工具/脏污挂到真实表面；②固定模型库 + 摆放是小型团队主流路径，成本可控；③机型白名单与「房间移动」追踪模式声明是上架前必须写清的兼容性问题 | `FurnitureManager` 摆放交互；`SettingsManager` 机型兼容声明 | 中 |
| **大力水冲 / Pressure Washer**（Fountain Game Studio，Unity，3 喷嘴 / 15 关 / 职业模式 + 自由模式） | 纯 VR 清洁模拟 | 高压水枪冲掉污渍；职业模式用奖励升级工具，自由模式纯解压 | ①清洁爽感骨架：连续冲刷手感、喷嘴差异化、清洁度进度反馈、关卡目标 + 工具升级成长环；②完全不依赖真实环境，反证真实房间必须叠加游戏化层 | 清洁工具差异化（本项目 `toolPowerFor` / 工具匹配系数）；双模式（职业 / 自由） | **高** |
| **家务大冒险 / TaskTwist**（CNY 35.9） | 纯 VR 家务喜剧关卡 | 「家务待办清单」驱动：充电、浇花、打扫，房屋布满漏电与陷阱，需在不触电前提下完成清单 | ①清单式任务系统是低成本的琐事游戏化解法：To-Do 列表 + 单任务完成判定 + 全局结算；②把枯燥动作转为风险/惊喜，解决「清洁太简单就无聊」 | `CleaningTaskManager` 任务清单；难度与意外事件设计 | 中 |

## 三、官方开源示例仓库

| 仓库 / 子示例 | 核心功能 | 值得抄的工程做法 | 完善我们的模块 | 优先级 |
|---|---|---|---|---|
| **PICO-Spatial-SDK-Samples**（PICO OS 6，Kotlin，Apache 2.0） | 各子示例是完整可运行的 Android/Kotlin 工程，一个示例只聚焦一项能力 | 官方明确：除 Spatial Mesh 与 Spatial ML 必须真机外，其余可在模拟器与真机运行 | 整体架构参考 | — |
| └ **Sample-SpatialUI** | Compose 声明式空间 UI：子窗口、工具栏、弹窗、**视点跟随 TabBar**、Vibrant 玻璃材质 | ①三层 Maven 结构（`spatial-ui-foundation` DSL/容器/手势、`spatial-ui-design` 主题与组件、`spatial-ui-platform` 导航），按层裁剪依赖可减包体；②`vibrantEffect` 可继承，退出玻璃态需显式 `Modifier.vibrantEffect(Vibrant.None)`；③非默认容器必须在 `mainApp` DSL 声明后显式 `openWindowContainer()` | `GazePanel` 视线跟随面板；`GameHUDWindow` 布局；依赖裁剪 | 中（本项目已用 Augment + `GazeFollowingPanel`） |
| └ **Sample-SpatialMesh** | 实时扫描真实表面网格，**半透明线框渲染**，用 HMD 姿态瞄准发射物理弹丸，命中碰撞驱动得分与空间音效 | ★最接近本项目的完整闭环：`subscribeAnchorUpdate` 处理 **ADDED/UPDATED/REMOVED** 三态，按 UUID 在 Map 里创建/更新/销毁实体；`MeshResource.loadFromMeshAnchor(uuid)` 拉网格；坐标必须经 `SpatialView` 根实体做 `convertPositionFrom / convertRotationFrom`；`UnlitMaterial` + `PolygonFillMode.LINE` 画线框 | `RoomSurfaceManager` 锚点三态管理；`DirtManager` 污渍随家具移动的失效策略；小地图底图 | **高** |
| └ **Sample-WelcomeSpace** | 在交互式 3D 空间中浏览、检视、布置家具；串起 WindowContainer、Stage、ECS、Spatial Editor | 一站式综合模板：空间容器 → ECS → 编辑器资产全链路 | 新项目骨架参考 | 低（本项目已成型） |
| └ **Sample-SpatialML**（独立仓库） | 9 个端侧推理示例：超分辨率、风格迁移、人脸关键点、姿态追踪、数字识别，配合 SecureMR 隐私沙箱 | ①相机帧不进应用进程，只在 SecureMR 受保护运行时内流转；②回读是显式动作，应慎用；③官方推荐从 Hugging Face Pipeline Zoo 起步；④必须真机 | 「识别真实脏污」的可行性验证；隐私合规路径 | 低（现实做法是检测表面类型叠加虚拟脏污） |
| └ **Physics / Animation / Spatial Audio / Spatial Video** | 刚体 + 碰撞检测 + 碰撞回调换材质；骨骼与补间动画；ECS 驱动移动声源与环境声场；SBS 立体视频 | 碰撞事件回调驱动材质/音效变化，是「擦到哪、哪块脏污掉」的现成挂钩点 | `FeedbackManager` 擦除音效与粒子反馈 | 中 |
| **MRSample-Unity**（Unity 侧，MIT） | 场景覆盖 Seethrough / Spatial Anchor / Shared Spatial Anchor / Spatial Mesh，含房间装饰 + 射击小游戏综合场景 | 若走 Unity + PICO Unity Integration SDK 路线，这是唯一官方完整 MR 参考工程，且 Editor 内可用模拟数据调 MR 功能 | 备选技术路线（非本项目当前路线） | 低 |
| **InteractionSample-Unity** / **BasicSample-Unity** / **PICOARFoundationSamples-Unity** | 手柄/手势/触觉/移动；AR 基础能力；AR Foundation 集成 | 手部交互与触觉反馈的实现范式 | `HandTrackingManager` 捏合交互与触觉反馈 | 中 |

### 选型差异

- **Kotlin Spatial SDK（OS 6）**：新形态空间应用，多窗口 + ECS 原生，适合工具型、空间 UI 重的产品；Spatial Mesh 与 Spatial ML 必须新真机。**本项目走的这条。**
- **Unity Integration SDK**：生态成熟、物理与美术管线齐全；但空间网格/场景标定在 SDK 3.x 明确要求 PICO 4 Ultra 系列 + 系统 5.11/5.12+。

## 四、平台侧环境感知能力（数据基础）

- **空间网格 Spatial Mesh**：三角网格在用户看过的地方**逐步生成**，数据含包围盒与**逐顶点语义** —— 一个 anchor 可能同时是墙+地+门。语义共 26 种，与清洁相关的有 `FLOOR / CEILING / WALL / DOOR / WINDOW / OPENING / TABLE / SOFA / CHAIR / CABINET / BED / PLANT / SCREEN / REFRIGERATOR / WASHING_MACHINE / AIR_CONDITIONER / LAMP / WALL_ART / STAIRWAY`。LOD：High ≈ 250 三角/㎡、Medium ≈ 125、Low ≈ 80。
- **平面检测 Plane Detection**（Unity SDK 3.4.0 新增）：识别并追踪水平/垂直/倾斜面，语义更细，适合做「只在地面/桌面生脏污」的约束。
- **房间标定 Room Capture**：系统级、**只读**，仅「房间标定」应用可修改；三方应用只能在已创建空间内新增自己的空间锚点、读取场景锚点（`Location` / `Semantic` 组件）。PICO 4 Ultra 起升级为全自动标定，自动检出墙/门/窗/开口/沙发/椅子/桌子并创建封闭空间。
- **权限与前置**：应用须处于 **Full Space**；须运行时申请 `com.picovr.permission.SPATIAL_DATA`；64 位应用。
- **官方优化建议（直接适用）**：需要完整网格时，先引导用户看遍空间、扫完再开始玩法；若网格建好后无需实时更新，**存储当前网格并关闭 Spatial Mesh Provider** 以省资源；或降 LOD。
- **MR 安全防护**：依赖空间网格，必须开启。清洁游戏要大幅挥臂，这项必开。

## 五、模块补齐清单

### A. 可直接复用/改造

1. **房间扫描与就绪门控**（AirScan + Sample-SpatialMesh）
   - 扫描进度可视化：彩色网格逐步铺墙，或线框实体 + 累计覆盖面积百分比。
   - 就绪判定：官方建议先扫满再进玩法。设门槛（覆盖率 ≥ X% 或网格三角数达阈值）再解锁「开始清洁」。
   - 三态实体管理：ADDED/UPDATED/REMOVED + UUID Map 模式；**REMOVED 必须销毁对应脏污，否则玩家挪家具后脏污会悬空**。
   - 坐标系：所有锚点坐标必须经 SpatialView 根实体换算。
2. **表面分类与脏污分配**（逐顶点语义）
   - 油污→`WALL`，水垢→`WASHING_MACHINE`/`SCREEN`，灰尘→`FLOOR`/`CABINET`，毛发→`SOFA`/`BED`。
   - 语义是**逐顶点**的，一个 mesh anchor 会跨类，需按顶点分组再算面积权重，不能整块 anchor 打一个标签。
3. **清洁交互与脏污渲染**（大力水冲玩法 + 行业通用做法）
   - 射线/球体命中表面 → 取 UV → 在**遮罩纹理**上涂白，Shader 按遮罩混合脏/净两张贴图。
   - 业界共识：**每物体一张低分辨率 mask（128×128 足够算百分比）**，只定时读取降采样副本统计进度；**不要每帧回读全分辨率 mask**（GPU→CPU 同步拷贝会卡顿）。
   - 物体少且形变小用顶点着色；大平面、需要细腻边缘用 RenderTexture。
4. **物理与碰撞反馈**：碰撞回调动态换材质 + 触发空间音效，是最廉价的「擦到即反馈」。
5. **UI/空间界面**：清洁清单、脏污进度、工具切换用 Vibrant 玻璃浮层；TabBar 做视点跟随。
6. **清单/关卡/成长系统**：大力水冲的职业 + 自由双轨；家务大冒险的清单驱动 + 意外事件。

### B. 需要自研或重点验证

7. **脏污生成器**：按语义面 + 面积 + 材质随机生成污渍图案、厚度、粘附度；要处理房间几何变化（用户搬椅子）后脏污的迁移/失效策略。**没有官方示例，是本项目最大的自研点。**
8. **可清洗性判定**：区分「可清洁/不可清洁」表面（玻璃、镜面、深色面语义常为 `UNKNOWN`），给玩家明确提示，避免「怎么擦都不掉」的挫败。
9. **网格不完整时的降级**：真实房间总有扫不到的角落。设计层面就要允许「脱靶区域不生成任务」，而不是强行在残缺网格上撒脏污。
10. **性能预算**：同时活跃的脏污遮罩数量、mask 分辨率、回读频率、空间网格 LOD（High ≈ 250 三角/㎡ 在 20㎡ 房间就是 5000 三角的墙面）。**必须真机压测，模拟器下不能下结论。**
11. **隐私与合规**：空间数据受《空间数据隐私声明》约束；网格、标定、云锚点数据的采集、存储、上传要按该声明处理。
12. **安全**：清洁要挥臂、下蹲、伸手，MR 安全防护必须开启并调好安全半径；房间标定需创建封闭空间。
13. **「识别真实脏污」的可行性**：可用 SpatialML + SecureMR 做端侧推理，但**物理世界的真实脏污几乎无法稳定检测**。现实做法是「检测表面类型 + 叠加虚拟脏污」。

## 六、与本项目现状的对应

| 本项目模块 | 调研结论对应 | 状态 |
|---|---|---|
| `RoomScanManager` | AirScan 扫描进度可视化 + Sample-SpatialMesh 三态管理 | 已实现自动扫描与进度条；**三态锚点增删未实现**（家具移动后脏污可能悬空） |
| `RoomSurfaceManager` | 逐顶点语义分类（26 类） | 已用 `SemanticLabelType` 做桌类检测 + 几何兜底；**逐顶点分组未实现** |
| `DirtManager` | 脏污生成器 + 遮罩系统 | 已实现按面积密度换算数量 + 渐进进度判定；**UV 遮罩未实现**（当前为独立实体污渍） |
| `FeedbackManager` | 碰撞/擦除回调换材质与音效 | 已有消失动画与粒子；**音效资源加载失败（wav 不被 SDK 加载器识别）尚未修复** |
| `GameHUDWindow` / `GazePanel` | Sample-SpatialUI Vibrant 玻璃 + 视点跟随 | 已实现视线跟随面板；Vibrant 材质未使用 |
| `GameStateManager` | 大力水冲双模式 + 家务大冒险清单 | 已有配置清单与 S/A/B/C/D 评级；**职业/自由双轨与意外事件未实现** |

## 七、资料缺口

- 《MR原点家装》仅有商店页信息，无开发者技术说明，其内部是否使用空间网格/平面检测无法确认。
- AirScan 的高斯泼溅训练时长、单房间耗时等官方只给「几分钟/更长」，未公开量化指标。
- 《大力水冲》《家务大冒险》均为非 MR 应用，不能作为真实空间交互的参考实现。
- Steam 同类清洁游戏（PowerWash Simulator 等）官方未公开污渍密度、判定参数与评级阈值，本项目的数值为按节奏自行标定。
