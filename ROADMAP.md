# House Hero — 项目全景与进度

> 交互备忘：切换对话后快速恢复上下文用。目标、已做、未做、下一步都在这里。  
> 更新时间：2026-12-06（修复奖励生成材质关闭崩溃 + Emulator Demo Mode + 窗口关闭优化）

## 1. 一句话创意

**House Hero** = 把真实家务变成 MR 游戏的 PICO Spatial 应用。戴上头显后，自家地面变成满屏派对彩带，桌面变成待整理物品，真实家具变成可拖动试摆的 3D 占位模型；打扫/整理/规划的过程被计时、计分、给成就、算卡路里，结束还能生成 3D 奖杯。

## 2. 我们要把 PICO 性能/能力用到什么程度

赛道：**Spatial 空间应用创作 — Android Kotlin Compose**。  
官方给的 SDK 能力几乎都要覆盖：

| SDK 能力 | 计划用法 | 状态 |
|---|---|---|
| **Spatial Mesh / Plane Tracking** | 扫描真实地面、桌面，锚定彩带/物品/家具 | ✅ 已用 |
| **HMD Tracking** | 头部前方固定光标（吸尘器/抓取点） | ✅ 已用 |
| **Hand Tracking / Gesture** | 捏合右手确认：Ready 开始游戏 / Furniture 抓起时放下 / Finished 重置 | ✅ 已用（Emulator 上报缺权限，功能代码已接入） |
| **Spatial UI (WindowContainer / PicoTheme)** | 悬浮 HUD、模式选择、计时、分数、结束按钮；**多窗口：主 HUD + 成就 + 帮助 + 设置 + 健身档案 + 家具库 + 每日挑战** | ✅ 已用 |
| **Spatial Audio** | 清洁成功、放置成功、游戏结束 3D 音效 | ✅ 已用 |
| **Physics (RigidBody/Collision)** | 早期 Furniture 模式：抓起、释放、重力碰撞 | ✅ 已用；当前自由整理改为 Kinematic 无重力，更贴合“试摆”场景 |
| **Spatial ML / Sense Mesh** | 整理模式：用 MeshTrackingManager 语义 TABLE 对齐真实桌面；家具模式：**加载真实家具 mesh 生成线框占位模型**；整洁基线扫描与乱放检测 | ✅ 已用 |
| **Tripo 3D 生成** | 游戏结束后按分数生成 3D 奖杯/奖励模型；整理模式目标收纳容器；家具模式预置模型库 | 🟡 v3 接口已接 + HEAD 可达性探测 + 本地缓存；当前环境无法直连 `.ai`，程序化五角星兜底保证 Emulator 不崩溃 |
| **Spatial Anchor / Persistence** | 保存房间布局、家具位置、整洁基线，下次进应用恢复 | ✅ 已用 |
| **Spatial Video / Passthrough VFX** | 三种模式教程视频、帮助面板通用教程、彩带雨粒子 | ✅ 已用 |
| **Animation** | 奖励奖杯旋转浮动、成功反馈缩放动画、UI 过渡 | ✅ 已用 |

## 3. 比赛加分项与我们对齐情况

根据 PICO Space Program 评分维度（创新性、技术深度、完成度、体验、商业价值）：

| 加分项 | 当前对齐 | 备注 |
|---|---|---|
| 创新性：把无聊家务游戏化 + 健身环式卡路里 | ✅ | 清洁+整理+摆家具三合一 + 健身档案 |
| 深度使用 Spatial SDK | ✅ | Mesh语义+Anchor+粒子+Physics+SpatialUI+SpatialVideo 已整合 |
| 手势追踪交互 | 🟡 | 捏合确认代码已覆盖 Ready/Playing(Furniture)/Finished；Emulator 缺权限未实际验证 |
| 真实空间理解（mesh/平面/语义） | ✅ | 地面/桌面检测 + 真实家具 mesh 占位 + 整洁基线 |
| 物理模拟与真实环境结合 | ✅ | 家具模式保留物理碰撞警告；自由整理用 Kinematic 试摆 |
| AI/ML 能力（SpatialML + Tripo） | 🟡 | Sense Mesh 语义已用；Tripo token 已配，待真实调用 |
| 完整 UX 流程（开始→视频→游戏→结算→奖励） | ✅ | 流程通，模式教程视频已加 |
| 性能优化 / 压榨硬件 | 🟡 | FPS/实体计数 HUD、彩带数量上限已做；真机 LOD 待测 |
| 可扩展性 / 商业潜力 | 🟡 | 思路有，需包装 |

## 4. 当前已完成的模块

- [x] 项目骨架：Kotlin + Compose + Spatial SDK 6.2.8
- [x] 三种模式切换：清洁 / 整理 / 自由整理（摆家具）
- [x] **清洁模式 2.0**：多区域多选（地面/沙发/桌面/玻璃/墙面），每个区域可独立设置污渍类型，按区域自动匹配清洁工具，游戏中光标跨区时自动切换工具
- [x] **多表面污渍生成**：DirtManager 根据区域在真实地面/桌面/沙发/玻璃/墙面上生成对应污渍，每种污渍独立 mesh/颜色/LOD；2 秒内连续清洁触发连击加分，HUD 显示 `🔥 连击 xN`
- [x] **Tripo assets 管道**：`TripoModelCatalog` 分类目录 + `assets/tripo/` 预置加载 + `TripoClient.generateCategory()`
- [x] **整理模式 2.0**：`RoomBaselineManager` 扫描整洁基线；后续自动检测乱放物品并生成目标虚线框；支持真实桌面物体 mesh；2.5 秒内连续放置触发连击加成；衣服类物品生成导航指引线至衣柜
- [x] RoomSurfaceManager：启动 PlaneTracking + MeshTracking，等待地面/桌面/真实家具 mesh，fallback 虚拟表面
- [x] DirtManager：在地面上生成彩色派对彩带，HMD 光标靠近清除；支持按污渍类型切换颜色
- [x] OrganizeManager：优先扫描真实桌面上小物体 mesh，加载真实 mesh 作为待整理物品；未扫描到时回退预设方块；按物体尺寸智能推断收纳类别
- [x] **FurnitureManager 升级**：从 `RoomSurfaceManager` 读取真实家具 mesh，按语义生成彩色线框占位模型；可拖动试摆新布局；放下后保持位置不坠落
- [x] FurnitureAnchorManager：SharedPreferences + WorldTrackingManager 空间锚点保存/恢复家具布局
- [x] VacuumManager：HMD 前方光标，跟随头部移动；按工具类型切换光标模型/颜色
- [x] FeedbackManager：空间音效 + 缩放消失动画 + 游戏结束彩带雨粒子
- [x] PerformanceManager：FPS / 帧时间 / 活跃实体数 / 估算 DrawCall / 估算三角面，HUD 实时显示
- [x] GameStateManager：阶段机（Config / Scanning / Ready / Playing / Finished）+ 计分/倒计时/XP
- [x] CleaningTaskManager：清洁模式区域/污渍/工具配置管理
- [x] GameHUDWindow：SpatialUI 悬浮面板，显示模式选择、清洁配置、整理配置、计时、分数、进度；配置/结束阶段也可切换模式
- [x] RewardManager：对象池复用奖励 Entity；Tripo 奖杯并发生成；生成中显示旋转 loading 占位；API 不可用时回退程序化五角星；**已修复材质被 SDK 关闭后 setBaseColor 崩溃**
- [x] ProceduralRewards：保留复合 3D 奖杯/奖牌生成工具，当前 RewardManager 使用更稳定的五角星兜底
- [x] TripoClient 占位：无 token 时返回程序化五角星 mesh；token 已注入 `BuildConfig`
- [x] AchievementManager：本地成就与统计系统，11 个成就，SharedPreferences 持久化
- [x] **ProfileManager 健身档案**：卡路里估算、肌肉群激活、经验值、历史记录、体重设置
- [x] **ProfileWindow**：健身环风格档案窗口，显示累计/本次/历史/肌肉；新增 Canvas 人体肌肉发光图，激活肌肉随时间脉冲发光
- [x] **成就解锁动画提示**：`GameHUDWindow` 监听 `AchievementManager.newUnlocks`，新成就以缩放动画弹出，5 秒后自动消失，任意阶段可见
- [x] GameHUDWindow 成就解锁提示：游戏结束阶段显示新解锁成就列表，5 秒后自动消失
- [x] **清洁光轨效果**：`VacuumTrailManager` 维护 30 个轨迹点，按吸尘器/洗地机/抹布工具类型着色，对象池复用 Entity，每帧更新 scale/opacity
- [x] **成就解锁动画提示**：`GameHUDWindow` 监听 `AchievementManager.newUnlocks`，新成就以缩放动画弹出，5 秒后自动消失，任意阶段可见
- [x] **多窗口 SpatialUI 2.0**：`Main.kt` 注册 HUD / Achievements / Help / Settings / Profile / FurnitureLibrary / DailyChallenges 七个辅助 `WindowContainer`；`GameStage` 启动时全部打开；HUD 内提供对应按钮重新打开窗口
- [x] **SettingsManager**：音效开关、粒子密度、游戏时长、性能 HUD 显示、**Emulator Demo Mode**，SharedPreferences 持久化
- [x] **Furniture Library**：家具库窗口 + `FurnitureManager.spawnProceduralFurniture()`，可选择 9 种程序化家具生成到光标前方
- [x] **Daily Challenges**：每日 5 个挑战目标（清洁/整理/活跃/空间规划/布局保存），跨天自动刷新，游戏事件自动累计
- [x] **UI 视觉统一**：三模式主题色（清洁=暖橙、整理=青蓝、家具=自然绿）、阶段标题、模式按钮高亮
- [x] **模式切换过渡画面**：`TransitionWindow` 在切换模式时显示 600ms 缩放/淡入淡出卡片，由 `GameStage` 在 `sessionId` 变化时触发
- [x] **Welcome Space**：`WelcomeWindow` + `WelcomeController`，应用启动时先显示大厅；大厅展示健身档案速览（卡路里/经验/时长/次数）
- [x] **Spatial Video 2.0**：三种模式教程视频（`tutorial_clean.mp4` / `tutorial_organize.mp4` / `tutorial_furniture.mp4`）+ 帮助面板通用教程视频
- [x] **ARCHITECTURE.md**：架构说明、模块职责、数据流、二次开发指南

## 5. 还没做但计划做（优先级排序）

### 5.1 当前这一轮要做的

1. **占位模型视觉升级** ✅
   - 线框 + 半透明填充 ghost 同时显示
   - 每个占位模型顶部加语义颜色标记小球
   - 拖动时放大+高亮，放下后恢复

2. **整理模式目标收纳容器** ✅
   - 每个物品对应一个目标收纳容器虚线框
   - 已支持真实扫描物体作为待整理物品，按包围盒尺寸自动推断类别
   - 整洁基线系统已上线，可记住“整齐状态”并检测乱放
   - 衣服类物品增加衣柜光柱信标与动态导航线

3. **健身环式个人档案** ✅
   - 实时卡路里估算、肌肉群显示、经验值、历史记录
   - ProfileWindow 已注册并在 HUD 提供入口
   - 三模式结束统一展示 `WorkoutSummaryCard`

4. **模式教程视频** ✅
   - 选择清洁/整理/摆家具后先播放对应教程视频

5. **程序化奖励兜底** ✅
   - 当 Tripo API 无法连接时，自动生成复合奖杯/奖牌/彩带堆
   - 与 `RewardManager` 集成，结算阶段无感降级

6. **手势交互真正可用**
   - 修复 Emulator 上 `HAND_TRACKING` 权限问题
   - 让 HUD 按钮支持手部 hover + 捏合点击
   - 清洁/整理模式下也能用手势“抓取/确认”

### 5.2 下一阶段要做的

7. **Tripo 真实 3D 模型落地** 🟡 代码已升级到 v3
   - ✅ 客户端从 Tripo v2 迁移到 v3
   - ✅ 本地文件缓存：相同 prompt 只生成一次
   - ✅ 端点可在 `local.properties` 用 `TRIPO_API_ENDPOINT` 覆盖
   - ✅ 批量生成脚本 `scripts/generate_tripo_assets.py`：支持 20 类模型、短超时重试、`--dry-run` 预览
   - ⏳ Phase 1：在能访问 `openapi.tripo3d.ai` 的网络下运行脚本生成 1 个奖杯模型验证（~25 积分）
   - Phase 2：整理容器 + 家具预置模型（8-12 个模型，~200-300 积分）
   - 详细预算见 `TRIPO_TOKEN_PLAN.md`

8. **视觉与反馈升级** 🟡 部分完成
   - ✅ 清洁成功时在被吸走的彩带位置生成彩色闪光点
   - ✅ 整理成功时目标框/物品先放大脉冲再消失
   - ✅ **清洁光轨**：吸尘器/洗地机/抹布移动时留下 30 个半透明发光轨迹点，随时间淡出缩小；对象池复用 Entity
   - ✅ 家具模式：放置碰撞时除了变红，再加空间警告音效

9. **成就与进度系统** ✅
   - 连续打开天数、最快完成时间、最高分数、累计清洁/整理数量、家具布局保存
   - 11 个本地成就徽章，游戏结束阶段自动检测并弹窗展示

10. **性能压榨** 🟡 部分完成
   - ✅ 帧率/帧时间/DrawCall/三角面实时监控
   - ✅ DirtManager 材质共享 + 空间分区
   - ✅ DirtManager 距离 LOD
   - ✅ DirtManager 分帧生成彩带
   - ✅ RewardManager 对象池复用 Entity；每次生成新建 Material，避免 SDK 关闭旧材质导致崩溃
   - ✅ Tripo 模型并发生成 + 生成中旋转 loading 占位
   - ✅ Emulator 演示优化：PerformanceManager 250ms 刷新、默认关闭 perf HUD、按需打开辅助窗口、污渍上限 120、结束粒子 400
   - ✅ **Emulator Demo Mode**：设置面板开启后污渍上限降至 30、跳过 Tripo 网络请求、使用程序化奖励，显著降低模拟器负载与崩溃概率
   - 🟡 大房间下的 mesh LOD / 平面管理待补

11. **把官网 Samples 中尚未用到的能力补全**
    - ✅ **多窗口（Multi-Window）**：8 个独立 `WindowContainer`
    - ✅ **Welcome Space**：应用启动大厅
    - ✅ **Spatial Video**：三种模式教程视频
    - **Sample Pages** 综合展示：已大部分覆盖，可进一步包装
    - **Animation** 高级用法：可补充模式切换过渡、成就解锁动画序列
    - **Physics** 高级用法：清洁模式可给彩带加轻微物理摆动

12. **打包与提交**
    - [x] 生成 release APK：`./gradlew :app:assembleRelease` 成功，输出 `app-release.apk`（约 11MB），使用 debug keystore 签名
    - [x] 录制演示视频/截图：Emulator 录屏 20 秒，路径 `/Users/ec/Desktop/飞书/house-hero-demo.mp4`
    - [x] 补齐 README 与提交材料：README / ROADMAP / PROJECT_HANDOFF / TRIPO_TOKEN_PLAN 已更新
    - [ ] 替换正式签名（提交前）

## 6. 当前阻塞项

- [ ] **无真机** → 当前全部验证在 PICO Emulator 完成；手部追踪、SpatialML 真实物体识别、Tripo 真实 API 调用、真机性能数据都需在真机上确认
- [x] **Hand Tracking 权限在 Emulator 未生效** → 已确认是 Emulator 系统限制，真机 manifest 权限已声明，需真机验证
- [x] **Android SDK Platform 37 警告** → 已通过 `android.suppressUnsupportedCompileSdk=37.0` 绕过，不影响运行
- [x] **Tripo API 尚未真实调用** → v3 接口已接 + HEAD 可达性探测；当前环境无法直连 `openapi.tripo3d.ai`，已用程序化五角星兜底，不阻塞 Emulator 演示
- [x] **Release APK 构建** → 已通过 debug keystore 成功构建 release APK
- [ ] **SpatialPack metadata 警告** → 启动日志报 `cannot set both pico.spatial.windowcontainer.id and pico.spatial.stage.id`，来自 SDK manifest 合并，不影响运行，可在真机确认

## 7. 下一步（基于比赛评分标准与官方资源）

> 比赛评分六大维度：创新 25、功能设计 25、界面视觉 15、交互体验 15、完成度 10、路演表现 10。  
> 当前无真机，优先做 **Emulator 可验证且能直接加分** 的事。

### 第一优先级：把「交互体验」15 分的硬性要求补齐

✅ **多窗口已实现**。当前有八个独立 `WindowContainer`：
1. **主 HUD 窗口**：模式选择、配置面板、计时、分数、性能指标。
2. **成就面板窗口**：显示所有成就及解锁状态。
3. **帮助窗口**：三种模式玩法说明、手势交互提示。
4. **设置窗口**：音效、粒子密度、游戏时长、性能 HUD 开关、重置数据。
5. **健身档案窗口**：累计卡路里/经验/时长、本次锻炼、肌肉群、历史记录。
6. **家具库窗口**：选择程序化家具模型生成到场景中。
7. **每日挑战窗口**：显示今日 5 个挑战目标及进度。
8. **Welcome Space**：应用启动大厅。

### 第二优先级：补全官网 Samples 中没用到的能力

对应官网 9 个 Samples 方向：
- ✅ **Welcome Space**：应用启动大厅已实现
- ✅ **Spatial Video**：三种模式教程视频已实现
- **Sample Pages** 综合展示：把多窗口、动画、物理、粒子、音频整合成一个完整体验（已大部分覆盖）。
- **Animation** 高级用法：可补充模式切换过渡、成就解锁动画序列。
- **Physics** 高级用法：清洁模式可给彩带加轻微物理摆动。

参考官方资源：
- [PICO Spatial SDK Samples](https://github.com/Pico-Developer/PICO-Spatial-SDK-Samples)
- [Create and package scenes using PICO Spatial Editor](https://developer.picoxr.com/document/spatial-editor/create-package-scenes/)

### 第三优先级：提升「界面视觉」15 分

- 统一 HUD 视觉风格：颜色主题、圆角、字体层级、动效。
- 三种模式用不同主题色区分（清洁=暖色、整理=冷色、家具=自然色）。
- 增加过渡动画：模式切换、游戏开始/结束、成就弹出。

### 第四优先级：提升「完成度」10 分（开源友好）

- 完善 README 架构说明，让其他开发者能二次开发。
- 加 `CONTRIBUTING.md` 或 `ARCHITECTURE.md`。
- 确保代码模块化、命名清晰。

### 第五优先级：Tripo 真实模型落地（功能设计/创新加分）

- 如果有真机或能联网：Phase 1 联调 Tripo 奖杯生成（~25 积分）。
- 如果无真机：预置程序化模型或先用少量积分在其他机器生成 GLB，放入 `assets/tripo/`。

参考官方资源：
- [Tripo 中文文档](https://developers.tripo3d.ai/zh)
- `TRIPO_TOKEN_PLAN.md`

### 第六优先级：演示视频与提交材料（路演表现 10 分）

- [x] 使用 `adb shell screenrecord` 在 PICO Emulator 录制 20 秒演示视频 `/Users/ec/Desktop/飞书/house-hero-demo-final.mp4`（8.3MB），性能优化后重新录制。
- [x] 截取 Welcome Space 大厅关键截图 `/Users/ec/Desktop/飞书/house-hero-screenshot-2.png`。
- [x] 生成 release APK：`app/build/outputs/apk/release/app-release.apk`。
- [ ] 如比赛要求 1 分钟完整流程视频，可继续录制清洁/整理/摆家具实际操作片段。
- [ ] 补全 README / ROADMAP / PROJECT_HANDOFF 文档，确保提交材料与代码状态一致。

---

### 如果拿到真机（额外）
1. 真机运行三模式基础流程，确认无崩溃。
2. 验证 Hand Tracking 权限自动授予，HUD 捏合点击可用。
3. Phase 1 联调 Tripo 真实奖杯生成（~25 积分）。
4. 验证整理模式真实物体 mesh 识别与整洁基线效果。
5. 使用 PICO Spatial Profiler 做真机性能测试。

## 8. 仓库与运行命令

```bash
# 编译
cd "/Users/ec/Desktop/飞书/house hero/house-hero"
./gradlew :app:assembleDebug

# 安装并启动（PICO Emulator 需先启动）
pico-cli app install "/Users/ec/Desktop/飞书/house hero/house-hero/app/build/outputs/apk/debug/app-debug.apk"
pico-cli app launch com.roomhero.app
```

GitHub: https://github.com/1535573626-wq/house-hero.git
