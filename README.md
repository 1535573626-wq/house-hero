# House Hero — PICO Spatial 家务游戏化 MR 应用

【PICO Space Program 参赛作品】

> 赛道：**Spatial 空间应用创作 — Android Kotlin Compose**  
> 仓库：https://github.com/1535573626-wq/house-hero

## 一句话介绍

**House Hero** 把无聊的真实家务变成 MR 游戏：戴上 PICO 头显扫描房间，自家地面变成满是彩带的关卡，散落物品变成待归位目标，家具可以先在 MR 里试摆。打扫/整理/规划的过程被计时、计分、给成就、算卡路里。

## 核心玩法

| 模式 | 玩法 | 真实空间交互 |
|---|---|---|
| **清洁模式** | 多选区域（地面/沙发/桌面/玻璃/墙面），每个区域独立设置污渍类型（灰尘/落叶/泥巴/水渍/岩浆/彩带），系统自动匹配吸尘器/洗地机/抹布；连续清洁触发连击加分 | 真实平面检测、污渍 mesh、清洁光轨、空间音效 |
| **整理模式** | 先扫描“整洁基线”，之后识别乱放物品并拖回原位；连续放置触发连击加成 | 真实家具/桌面 mesh、目标虚线框、导航指引 |
| **设计模式** | 抓起家具占位模型试摆新布局，保存理想方案 | 真实家具 mesh、线框 ghost、碰撞警告、布局持久化 |

## 已集成的 PICO Spatial SDK 能力

| 能力 | 用法 | 状态 |
|---|---|---|
| **Spatial Mesh / Plane Tracking** | 扫描真实地面、桌面、家具 mesh；作为游戏表面 | ✅ |
| **Spatial ML / Sense Mesh** | 真实家具语义识别（TABLE/CABINET/SOFA/BED/CHAIR 等） | ✅ |
| **Spatial UI / Multi-Window** | 8 个 `WindowContainer`：Welcome / HUD / 成就 / 帮助 / 设置 / 个人主页 / 家具库 / 每日挑战 | ✅ |
| **Welcome Space** | 应用启动大厅，选择清洁/整理/设计模式 | ✅ |
| **HMD Tracking** | 头部光标与房间小地图朝向 | ✅ |
| **Hand Tracking / Gesture** | 捏合右手确认/放下家具（代码已接入，Emulator 缺权限，需真机验证） | 🟡 |
| **Controller Tracking** | 工具锚定到真实吸尘器/洗地机手柄位置 | ✅ |
| **Spatial Audio** | 清洁/整理/结束 3D 音效 | ✅ |
| **Spatial Anchor** | 家具布局持久化 | ✅ |
| **Tripo 3D 生成** | 已接入 v3 API、分类目录、assets 预置管道；当前环境不可直连时自动降级为程序化奖励 | ✅ |

## 新功能亮点

- **统一科幻 MR UI**：深空蓝灰底 + 青色发光描边 + 暖橙点缀；圆角毛玻璃面板；状态栏 + 右上角圆形房间小地图。
- **房间扫描与小地图**：进入模式前自动扫描房间，生成俯视图轮廓，并在地图上标记当前朝向。
- **大厅精简**：仅保留状态栏、今日目标环、三张大模式卡、右侧小地图。
- **清洁配置 2.0**：左右分栏选择区域与污渍；区域卡片带发光描边与勾选指示器。
- **游戏 HUD 2.0**：状态栏 + 中央大百分比/进度条 + 左侧连击徽章 + 右侧小地图/正计时器/得分/工具卡。
- **工具光标优化**：优先手部追踪 → 右手柄 → HMD 回退；无追踪时隐藏模型，避免 Emulator 中巨大模型遮挡画面。
- **正计时不限时**：游戏开始后 UI 卡片收缩为右上角圆形计时器，记录真实打扫时长。
- **成就静默解锁**：不在大厅显示未达成成就，仅在游戏过程中/结束后弹出已解锁成就。
- **健身环式档案**：根据模式、工具、时长估算卡路里；记录肌肉群、经验值、历史记录。
- **移除 emoji**：全部 UI 使用文字与图标，保持简洁科技感。

## 性能优化

- 材质共享与缓存
- 空间分区清洁检测
- 距离 LOD
- 分帧生成
- 对象池复用
- 性能 HUD（设置中开启）

## 运行方式

```bash
# 编译 debug
./gradlew :app:assembleDebug

# 启动 PICO Emulator
/Users/ec/.npm-global/bin/pico-cli emulator start

# 安装并运行
./gradlew :app:installDebug
/Users/ec/.npm-global/bin/pico-cli app launch com.roomhero.app
```

Release APK：
```bash
./gradlew :app:assembleRelease
# 输出：app/build/outputs/apk/release/app-release.apk
# 当前使用 debug keystore 签名，正式提交前替换为正式签名
```

## 项目结构

```
app/src/main/java/com/roomhero/app/
├── content/           # GameStage（三种模式舞台）
├── manager/           # 游戏逻辑、空间追踪、持久化
├── ui/                # SpatialUI 窗口
│   └── system/        # 统一设计系统组件
├── viewmodel/         # GameStateManager
├── network/           # TripoClient
└── platform/          # SpatialApplication / LaunchActivity
```

## 待完成 / 阻塞项

- [ ] **真机验证** — 手部追踪权限、真实 mesh 识别、Tripo 真实 API 调用需在真机确认。
- [ ] **正式签名** — 当前 Release 使用 debug keystore。
- [ ] **性能最终调优** — 真机后根据 FPS/帧时间进一步压 LOD/DrawCall。

## 开发环境

- Android Studio
- Android SDK Platform 37
- PICO Spatial SDK 6.2.8
- PICO Emulator 6.2
- Gradle 8.13
- Kotlin 2.1.20

## 相关文档

- [ROADMAP.md](ROADMAP.md) — 项目全景与进度
- [ARCHITECTURE.md](ARCHITECTURE.md) — 架构说明
- [TRIPO_TOKEN_PLAN.md](TRIPO_TOKEN_PLAN.md) — Tripo 积分使用计划
- [PROJECT_HANDOFF.md](../PROJECT_HANDOFF.md) — 交接/恢复上下文速查
