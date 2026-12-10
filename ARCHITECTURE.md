# House Hero — 架构说明

> 面向希望二次开发或评审的开发者。说明项目模块、数据流、关键类职责。

## 1. 整体架构

```
┌─────────────────────────────────────────────────────────────┐
│                     Spatial Application                      │
│  ┌─────────────┐  ┌─────────────┐  ┌─────────────────────┐ │
│  │ SpatialUI   │  │  GameStage  │  │  Managers / Services │ │
│  │  Windows    │  │  (MR Stage) │  │                     │ │
│  └──────┬──────┘  └──────┬──────┘  └──────────┬──────────┘ │
│         │                │                    │            │
│         └────────────────┴────────────────────┘            │
│                          │                                  │
│                   GameStateManager                         │
│                   WelcomeController                        │
└─────────────────────────────────────────────────────────────┘
```

- **SpatialUI Windows**：基于 PICO Spatial SDK 的 `WindowContainer`，所有 2D 面板都在这里
- **GameStage**：基于 PICO Spatial SDK 的 `Stage` + `SpatialView`，所有 3D/MR 内容都在这里
- **Managers**：管理具体游戏逻辑、资源、持久化、性能
- **ViewModels**：跨窗口/舞台的共享状态（`GameStateManager`、`WelcomeController`）

## 2. 模块职责

### 2.1 UI 层 (`app/src/main/java/com/roomhero/app/ui/`)

| 文件 | 职责 |
|---|---|
| `GameHUDWindow.kt` | 游戏 HUD：状态栏、中央百分比/进度条、连击徽章、小地图/计时器/得分/工具卡、结算面板 |
| `WelcomeWindow.kt` | Welcome Space：状态栏、今日目标环、三张大模式卡、右侧房间小地图 |
| `AchievementWindow.kt` | 成就面板：列出已解锁成就 |
| `DailyChallengesWindow.kt` | 每日挑战：5 个今日任务及进度 |
| `FurnitureLibraryWindow.kt` | 家具库：选择程序化家具模型生成到场景中 |
| `SettingsWindow.kt` | 设置面板：音效、粒子密度、性能 HUD、重置数据、Emulator Demo Mode |
| `HelpWindow.kt` | 帮助面板：玩法说明 |
| `ProfileWindow.kt` | 健身档案窗口：卡路里/肌肉/经验/历史记录 |
| `AppTheme.kt` | 应用级颜色 token |
| `system/GlassPanel.kt` | 统一毛玻璃面板 |
| `system/StatusBar.kt` | 统一顶部状态栏：PICO MR 标题 + 电量 + 时间 |
| `system/MiniMap.kt` | 圆形房间小地图 |
| `system/ModeCard.kt` | 大厅大模式卡片 |
| `system/GlowButton.kt` | 发光描边按钮 |

### 2.2 舞台层 (`app/src/main/java/com/roomhero/app/content/`)

| 文件 | 职责 |
|---|---|
| `GameStage.kt` | 应用入口舞台：控制 Welcome Space、房间扫描、三种游戏模式的生命周期，管理 Profile 会话记录 |
| `HomeStage.kt` | 早期备用舞台（当前未使用） |

`GameStage` 的核心逻辑：
1. 启动时打开 `Welcome` 窗口
2. 用户选择模式后 `WelcomeController.dismissed = true`
3. 若未扫描过房间，进入 `Scanning` 阶段并调用 `RoomScanManager.scan()`
4. 扫描完成后打开 HUD，并进入 `MainStageContent`
5. `MainStageContent` 根据 `GameStateManager.gameState.mode` 渲染 Clean / Organize / Furniture 三种 `SpatialView`
6. 各模式在 Playing 阶段调用 `ProfileManager` 实时记录卡路里与肌肉群

### 2.3 管理层 (`app/src/main/java/com/roomhero/app/manager/`)

| 文件 | 职责 |
|---|---|
| `RoomSurfaceManager.kt` | 启动 PlaneTracking / MeshTracking，提供地面/桌面/家具 mesh |
| `RoomScanManager.kt` | 进入模式前扫描房间，生成房间轮廓供小地图使用 |
| `MiniMapManager.kt` | 保存房间轮廓、目标点、当前朝向，供 Welcome / HUD 共享 |
| `DirtManager.kt` | 清洁模式：在地面/桌面/沙发/玻璃/墙面生成多种污渍，检测光标附近清洁 |
| `OrganizeManager.kt` | 整理模式：在桌面上生成待整理物品与目标收纳框 |
| `FurnitureManager.kt` | 摆家具模式：扫描真实家具生成线框占位模型；家具库程序化模型生成 |
| `FurnitureAnchorManager.kt` | 家具布局持久化：SharedPreferences + WorldAnchor |
| `VacuumManager.kt` | 工具光标：优先手部追踪 → 右手柄 → HMD；同步 HMD 朝向到小地图 |
| `HandTrackingManager.kt` | 手部追踪状态与捏合事件 |
| `FeedbackManager.kt` | 空间音效、缩放消失动画、彩带雨粒子、闪光点 |
| `RewardManager.kt` | 游戏结束后生成 3D 奖励模型，对象池复用 |
| `PerformanceManager.kt` | FPS / 帧时间 / 实体数 / 估算 DrawCall / 三角面 |
| `AchievementManager.kt` | 11 个本地成就，SharedPreferences 持久化 |
| `ChallengeManager.kt` | 每日 5 个挑战，自动跨天刷新 |
| `SettingsManager.kt` | 应用设置持久化 |
| `WelcomeController.kt` | Welcome Space 状态机 |
| `RoomBaselineManager.kt` | 整洁基线扫描与乱放物品检测 |
| `CleaningTaskManager.kt` | 清洁模式区域/污渍/工具配置 |
| `ProfileManager.kt` | 健身档案：卡路里、肌肉群、经验值、历史记录 |
| `TripoClient` 相关 | 见 `network/` |

### 2.4 网络层 (`app/src/main/java/com/roomhero/app/network/`)

| 文件 | 职责 |
|---|---|
| `TripoClient.kt` | Tripo 3D API v3 客户端：text-to-model、任务轮询、GLB 缓存 |

### 2.5 平台层 (`app/src/main/java/com/roomhero/app/platform/`)

| 文件 | 职责 |
|---|---|
| `SpatialApplication.kt` | Application 入口：初始化所有 Manager |
| `LaunchActivity.kt` | 启动 Activity |

### 2.6 状态层 (`app/src/main/java/com/roomhero/app/viewmodel/`)

| 文件 | 职责 |
|---|---|
| `GameStateManager.kt` | 单例状态机：mode / phase / score / timeRemaining / targets / xpGained / baselineItemCount |

## 3. 数据流

### 3.1 模式切换

```
WelcomeWindow 按钮
    ↓
WelcomeController.selectMode(mode)
    ↓
GameStateManager.switchMode(mode)  →  _sessionId++
    ↓
GameStage key(sessionId) 触发 MainStageContent 重建
    ↓
CleanModeStage / OrganizeModeStage / FurnitureModeStage
```

### 3.2 游戏循环（以清洁模式为例）

```
SpatialView(update = { _, _ -> ... }, initial = { content, _ -> ... })
    update 每帧：processHandClick() + FeedbackManager.updateAnimations()
    initial：
        1. RoomSurfaceManager.awaitFloor() 等待地面
        2. DirtManager.spawnWithConfig(surface, config, ...)
        3. GameStateManager.setReady(totalCount)
        4. 启动两个协程：
           - 每 50ms 检测吸尘器光标附近彩带并计分
           - 每秒 tick，时间到触发结束 → AchievementManager / ChallengeManager
```

### 3.3 3D 奖励生成

```
游戏结束 → RewardManager.prepare(...)
    ↓
用户点击「生成 3D 奖励」→ RewardManager.spawnReward()
    ↓
对象池取空闲 Entity → TripoClient.generateModelAsync(prompt)
    ↓
生成中显示 loading 占位旋转
    ↓
GLB 下载完成 → ModelComponent 替换占位模型
```

## 4. 关键技术决策

### 4.1 为什么用单例 Manager 而不是 ViewModel？

PICO Spatial SDK 的 `SpatialView` 和 `WindowContainer` 生命周期与 Android ViewModel 不完全一致。单例 Manager 能跨窗口/舞台稳定共享状态，且代码更简单。

### 4.2 为什么 `compileSdk=35` 但 targetSdk=35？

项目使用 Android SDK Platform 37 编译环境，但 AGP 8.13.2 对 SDK 37 有警告，已通过 `android.suppressUnsupportedCompileSdk=37.0` 绕过，不影响运行。

### 4.3 为什么家具模式用 Kinematic 而不是纯物理？

自由整理的核心诉求是「试摆」，用户需要精细控制位置，不希望家具一放下就受重力坠落或碰撞弹飞。因此保留碰撞检测用于视觉警告，但位置由用户拖动决定。

### 4.4 多窗口实现方式

应用注册了 8 个独立 `WindowContainer`：HUD、Achievements、Help、Settings、Profile、FurnitureLibrary、DailyChallenges、Welcome。所有窗口在 `Main.kt` 中静态注册，`GameStage` 中通过 `context.openWindowContainer(id)` 打开。满足比赛「交互体验」多窗口硬性要求。

## 5. 二次开发指南

### 5.1 添加新模式

1. 在 `AppMode` 中增加枚举值
2. 在 `GameStage.kt` 的 `MainStageContent` 中增加分支
3. 新增 `XxxModeStage()` 和 `XxxManager`
4. 在 `WelcomeWindow` 和 `GameHUDWindow` 的 `ModeSelector` 中增加入口

### 5.2 添加新窗口

1. 创建 `ui/XxxWindow.kt`，实现 `WindowContainerScope.XxxWindow()`
2. 在 `Main.kt` 中注册 `WindowContainer(id = "Xxx")`
3. 在需要打开的地方调用 `context.openWindowContainer("Xxx")`

### 5.3 替换污渍/工具模型

将生成的 GLB 模型放到 `app/src/main/assets/tripo/` 并在 `TripoModelCatalog.kt` 中登记，运行时优先加载本地 assets，未找到再走 Tripo API。

## 6. 运行与构建

```bash
# Debug
cd "/Users/ec/Desktop/飞书/house hero/house-hero"
./gradlew :app:assembleDebug

# Release（unsigned，需自行签名后提交）
./gradlew :app:assembleRelease

# Emulator 运行
pico-cli emulator start
pico-cli app install app/build/outputs/apk/debug/app-debug.apk
pico-cli app launch com.roomhero.app
```
