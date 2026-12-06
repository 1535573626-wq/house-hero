# House Hero — PICO Spatial 家务游戏化 MR 应用

> 赛道：**Spatial 空间应用创作 — Android Kotlin Compose**  
> 仓库：https://github.com/1535573626-wq/house-hero

## 一句话介绍

**House Hero** 把无聊的真实家务变成 MR 游戏：戴上 PICO 头显，自家地面变成满地派对彩带，桌面上的真实物品变成待整理目标，摆家具可以先在 MR 里试摆。打扫/整理/规划的过程被计时、计分、给成就、算卡路里，结束还有 3D 奖励从天而降。

## 核心玩法

| 模式 | 玩法 | 真实空间交互 |
|---|---|---|
| **清洁模式** | 多选区域（地面/沙发/桌面/玻璃/墙面），每个区域可独立设置污渍类型（灰尘/落叶/泥巴/水渍/岩浆/彩带），系统按区域自动匹配吸尘器/洗地机/抹布，光标移动时自动切换工具，留下彩色清洁光轨；2 秒内连续清洁触发连击加分 | 真实地面/沙发/桌面/玻璃/墙面平面；不同污渍使用不同 mesh/颜色；LOD；空间音效；成功粒子；工具轨迹；连击系统 |
| **整理模式** | 先扫描“整洁基线”，之后自动识别乱放物品并拖回原位；2.5 秒内连续放置触发连击加成；衣服类物品生成衣柜光柱与动态导航线 | 真实桌面 mesh / 真实物体 mesh 识别 / 智能分类标签 / 目标虚线框 / 连击系统 / 导航指引线 / 衣柜信标 |
| **摆家具** | 抓起家具占位模型试摆新布局 | 真实家具 mesh / 线框 ghost / 碰撞警告 / 布局持久化 |

## 已集成的 PICO Spatial SDK 能力

> 对应官网 PICO Spatial SDK Samples 的 9 个方向，力求把 SDK 提供的核心能力都用到作品中。

| 能力方向 | 当前用法 | 状态 |
|---|---|---|
| **Spatial Mesh** | 扫描真实地面、桌面、家具 mesh；清洁/整理/摆家具均依赖空间网格 | ✅ 已用 |
| **Plane Tracking** | 检测 FLOOR / TABLE 平面，作为游戏表面 | ✅ 已用 |
| **Spatial ML / Sense Mesh** | 真实家具语义识别（TABLE/CABINET/SOFA/BED/CHAIR 等）+ 桌面真实物体识别 | ✅ 已用 |
| **Spatial UI** | 8 个独立 `WindowContainer`：HUD / 成就 / 帮助 / 设置 / 健身档案 / 家具库 / 每日挑战 / Welcome Space | ✅ 已用 |
| **Welcome Space** | 应用启动大厅，选择清洁/整理/摆家具模式 | ✅ 已用 |
| **Spatial Video** | 三种模式教程视频 + 帮助面板通用教程视频（`res/raw/`） | ✅ 已用 |
| **HMD Tracking** | 头部前方吸尘器/抓取光标 | ✅ 已用 |
| **Hand Tracking / Gesture** | 捏合右手确认开始/放下家具/重置（代码已接入，Emulator 缺权限，需真机验证） | 🟡 已接待验证 |
| **Spatial Audio** | 清洁/整理/游戏结束 3D 音效 | ✅ 已用 |
| **Physics** | 家具物理碰撞检测与警告 | ✅ 已用 |
| **Animation** | 奖励旋转浮动、成功缩放脉冲、UI 过渡动画 | ✅ 已用 |
| **Particle Component** | 游戏结束彩带雨、成功闪光点 | ✅ 已用 |
| **Spatial Anchor** | 家具布局持久化 | ✅ 已用 |
| **Tripo 3D 生成** | 游戏结束后 AI 生成 3D 奖励模型；污渍/工具/收纳容器分类目录与 assets 预置管道已就绪（v3 API，HEAD 可达性探测，本地缓存，并发加载）；当前环境无法直连 Tripo 时自动降级为程序化五角星奖杯 | ✅ 已接入，待真机/联网验证 |
| **多窗口（Multi-Window）** | Welcome Space + 主 HUD + 6 个辅助窗口（成就/帮助/设置/档案/家具库/挑战），满足评分硬性要求；HUD 内可随时切换清洁/整理/摆家具模式 | ✅ 已用 |

## 新功能亮点（2.0）

- **清洁配置面板 2.0**：每个清洁区域可独立选择污渍类型；系统根据区域+污渍自动分配工具（地面/沙发→吸尘器/洗地机，桌面/玻璃/墙面→抹布）；游戏中光标移动到不同区域会自动切换工具。
- **多表面污渍生成**：根据所选区域在真实地面/桌面/沙发/玻璃/墙面上生成对应污渍，每种污渍拥有独立 mesh 与颜色；彩带为默认派对主题。
- **程序化奖励兜底**：当 Tripo API 不可用时，自动生成程序化五角星奖杯，确保结算阶段始终有奖励从天而降；已修复旧材质被 SDK 关闭后 `setBaseColor` 导致的崩溃。
- **Emulator Demo Mode**：设置面板可开启，降低污渍上限并跳过 Tripo 网络请求，让 Emulator 演示更稳定。
- **Tripo assets 管道**：`TripoModelCatalog` 统一管理团队可生成的 20 类模型；运行时优先加载 `assets/tripo/` 预置 GLB，未找到再走 API。附批量生成脚本 `scripts/generate_tripo_assets.py`，支持 `--dry-run` 预览；需在能访问 `openapi.tripo3d.ai` 的网络下运行。
- **整理基线系统**：首次整理时扫描房间“整洁状态”作为基线；后续自动对比当前 mesh，识别乱放物品并显示应放回的虚线框。
- **健身环式档案**：根据模式、工具、污渍、时长估算卡路里；实时显示激活的肌肉群（手臂/肩膀/背部/核心/腿部），并用 Canvas 绘制人体轮廓发光图；累计经验值、历史记录、体重设置。
- **模式教程视频**：选择模式后先播放专属教程视频（清洁/整理/摆家具），8 秒后可手动跳过或自动进入游戏，降低学习成本。
- **模式切换过渡画面**：切换清洁/整理/摆家具时显示 600ms 缩放淡入淡出的过渡卡片，展示模式名称与主题色，减少场景跳跃感。
- **成就解锁动画**：解锁新成就时 HUD 顶部弹出缩放进入的提示横幅，5 秒后自动淡出，不再仅限结束阶段显示。
- **健身环式结算页**：三模式结束后统一展示 `WorkoutSummaryCard`，包含得分、完成率、卡路里、耗时、XP、激活肌肉群。
- **整理模式衣柜导航**：衣服类物品被拿起时，实时生成一条指向衣柜的动态导航线，并在衣柜位置显示垂直光柱信标。
- **大厅健身速览**：Welcome Space 直接展示累计卡路里/经验/时长/锻炼次数，像健身环一样激励用户。
- **随时切换模式**：主 HUD 在配置/扫描/就绪/结束阶段均显示模式选择器，无需重启应用即可在清洁、整理、摆家具之间切换。
- **清洁光轨效果**：吸尘器/洗地机/抹布在真实空间中移动时留下 30 个半透明发光轨迹点，随时间淡出缩小，增强 MR 清洁的空间存在感与爽快感；使用对象池复用 Entity，不增加额外 DrawCall。

## 性能优化亮点

- **材质共享**：DirtManager 按颜色缓存 `PhysicallyBasedMaterial`，200 片彩带仅 8 个材质实例
- **空间分区**：彩带清洁检测使用二维网格，从 O(n) 降到接近 O(1)
- **距离 LOD**：近距离彩带用 plane mesh（2 tri），远距离用 box mesh（12 tri）
- **分帧生成**：彩带每 20 片 `yield()` 一帧，避免启动跳帧
- **对象池**：RewardManager 复用奖励 Entity；每次生成新建 Material，避免 SDK 关闭旧材质导致崩溃
- **并发加载**：多个 Tripo 奖杯 `async` 并行生成，生成中显示 loading 占位；不可达时快速回退程序化五角星
- **性能 HUD**：实时显示 FPS / 帧时间 / 实体数 / 估算 DrawCall / 估算三角面
- **Emulator 演示优化**：降低 PerformanceManager 刷新频率、默认关闭性能 HUD、减少同时打开的窗口数、限制污渍/粒子数量；新增 **Emulator Demo Mode**（设置面板开启）进一步降低负载，显著降低 Emulator 卡顿与崩溃

## 运行方式

```bash
# 1. 编译 debug
./gradlew :app:assembleDebug

# 2. 启动 PICO Emulator（如未启动）
pico-cli emulator start

# 3. 安装并运行
pico-cli app install app/build/outputs/apk/debug/app-debug.apk
pico-cli app launch com.roomhero.app
```

Release APK（已验证可构建，11MB）：
```bash
./gradlew :app:assembleRelease
# 输出：app/build/outputs/apk/release/app-release.apk
# 当前使用 debug keystore 签名，可正常安装到 PICO Emulator；正式提交前替换为正式签名
```

## 项目结构

```
app/src/main/java/com/roomhero/app/
├── content/           # GameStage（Welcome Space + 三种模式舞台）
├── manager/           # DirtManager / OrganizeManager / FurnitureManager /
│                      #  HandTrackingManager / RoomSurfaceManager /
│                      #  FurnitureAnchorManager / FeedbackManager /
│                      #  RewardManager / PerformanceManager / AchievementManager /
│                      #  SettingsManager / ChallengeManager / WelcomeController /
│                      #  RoomBaselineManager / CleaningTaskManager / ProfileManager /
│                      #  VacuumTrailManager / ProceduralRewards
├── ui/                # GameHUDWindow / WelcomeWindow / AchievementWindow /
│                      #  DailyChallengesWindow / FurnitureLibraryWindow /
│                      #  SettingsWindow / HelpWindow / SpatialVideoWindow /
│                      #  ProfileWindow / AppTheme
├── viewmodel/         # GameStateManager
├── network/           # TripoClient（v3 API，本地缓存）
└── platform/          # SpatialApplication / LaunchActivity
```

## 待完成 / 阻塞项

- [ ] **真机验证** — 当前只有 PICO Emulator，手部追踪权限、SpatialML 真实物体识别、Tripo 真实 API 调用需在真机上确认。比赛入围后可申请北京/上海/广州字节工区线下真机调试。
- [x] **Release 签名 APK** — `assembleRelease` 已通过 debug keystore 成功构建，输出 `app/build/outputs/apk/release/app-release.apk`
- [x] **演示视频录制** — 已在 PICO Emulator 录制 20 秒演示视频 `/Users/ec/Desktop/飞书/house-hero-demo-final.mp4`（8.3MB），覆盖 Welcome Space 大厅与三模式主菜单；性能优化后录制
- [x] **奖励生成不崩溃** — 已修复 `PhysicallyBasedMaterial` 被 SDK 关闭后 `setBaseColor` 崩溃；Emulator 可完整跑完清洁→结束→生成 3D 奖励→再玩一次流程
- [ ] **性能最终调优** — 已做第一轮/第二轮性能压榨，真机后再根据 FPS/帧时间进一步压 LOD/DrawCall
- [ ] **SpatialPack metadata 警告** — 启动日志报 `cannot set both pico.spatial.windowcontainer.id and pico.spatial.stage.id`，来自 SDK manifest 合并，不影响运行，可在真机确认

## 开发环境

- Android Studio（最新稳定版）
- Android SDK Platform 37
- PICO Spatial SDK 6.2.8
- PICO Emulator 6.2
- Gradle 8.13
- Kotlin 2.1.20

## 相关文档

- [ROADMAP.md](ROADMAP.md) — 项目全景与进度
- [ARCHITECTURE.md](ARCHITECTURE.md) — 架构说明与二次开发指南
- [TRIPO_TOKEN_PLAN.md](TRIPO_TOKEN_PLAN.md) — Tripo token 使用计划
- [PROJECT_HANDOFF.md](PROJECT_HANDOFF.md) — 交接/恢复上下文速查
