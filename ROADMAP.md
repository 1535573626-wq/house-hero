# House Hero — 项目全景与进度

> 交互备忘：切换对话后快速恢复上下文用。  
> 更新时间：2026-12-10（统一风格 UI + 房间扫描/小地图 + Emulator 验证）

---

## 1. 一句话创意

**House Hero** = 把真实家务变成 MR 游戏的 PICO Spatial 应用。戴上头显扫描房间，地面变成满是彩带的关卡，散落物品变成待归位目标，真实家具变成可拖动试摆的 3D 占位模型；打扫/整理/规划的过程被计时、计分、给成就、算卡路里。

---

## 2. 已集成的 PICO Spatial SDK 能力

| SDK 能力 | 用法 | 状态 |
|---|---|---|
| Spatial Mesh / Plane Tracking | 扫描真实地面、桌面，锚定污渍/物品/家具 | ✅ |
| Spatial ML / Sense Mesh | 真实家具语义识别 | ✅ |
| Spatial UI / Multi-Window | 8 个 WindowContainer：Welcome / HUD / 成就 / 帮助 / 设置 / 个人主页 / 家具库 / 每日挑战 | ✅ |
| Welcome Space | 应用启动大厅 | ✅ |
| HMD Tracking | 头部光标与房间小地图朝向 | ✅ |
| Hand Tracking / Gesture | 捏合确认/放下（代码已接入，Emulator 缺权限） | 🟡 |
| Controller Tracking | 工具锚定到真实吸尘器/洗地机手柄 | ✅ |
| Spatial Audio | 清洁/整理/结束 3D 音效 | ✅ |
| Spatial Anchor | 家具布局持久化 | ✅ |
| Tripo 3D 生成 | v3 接口已接，assets 预置管道就绪；不可直连时降级程序化奖励 | ✅ |
| Animation / Particle | 奖励动画、成功反馈、结束粒子 | ✅ |

---

## 3. 当前已完成的模块

- [x] 项目骨架：Kotlin + Compose + PICO Spatial SDK 6.2.8
- [x] 三种模式：清洁 / 整理 / 设计（摆家具）
- [x] **统一风格 UI 2.0**：深空蓝灰底 + 青色发光描边 + 暖橙点缀；圆角毛玻璃面板
- [x] **大厅 Welcome Space**：状态栏 + 今日目标环 + 三张大模式卡 + 右侧房间小地图
- [x] **房间扫描与小地图**：进入模式前自动扫描，生成房间轮廓俯视图与当前朝向
- [x] **清洁模式 2.0**：多区域多选，每个区域独立设置污渍，自动匹配工具，连击加分
- [x] **整理模式 2.0**：整洁基线扫描、乱放物品检测、目标虚线框、衣柜导航线
- [x] **设计模式 2.0**：真实家具 mesh 线框占位、拖动试摆、碰撞警告、布局持久化
- [x] **游戏 HUD 2.0**：状态栏、中央百分比/进度条、连击徽章、小地图/计时器/得分/工具卡
- [x] **工具光标 2.0**：手/手柄/HMD 回退；无追踪时隐藏模型避免 Emulator 遮挡
- [x] **正计时不限时**：开始游戏后 HUD 卡片收缩为右上角圆形计时器
- [x] **成就系统**：本地成就，静默解锁并弹出提示
- [x] **健身档案**：卡路里估算、肌肉群、经验值、历史记录
- [x] **移除 emoji**：全部 UI 使用文字与图标
- [x] Build / Install / Emulator 截图验证通过

---

## 4. 还没做但计划做

### 第一优先级：真机验证

- [ ] 真机运行三模式基础流程，确认无崩溃。
- [ ] 验证 Hand Tracking 权限自动授予，捏合交互可用。
- [ ] 验证真实 mesh 识别与整洁基线效果。
- [ ] 真机性能测试，根据 FPS/帧时间决定是否进一步压 LOD。

### 第二优先级：Tripo 真实模型落地

- [ ] Phase 1：在可访问 Tripo API 的网络下生成 1 个奖杯模型验证（~25 积分）。
- [ ] Phase 2：整理容器 + 家具预置模型（8-12 个，~200-300 积分）。
- [ ] 详细预算见 `TRIPO_TOKEN_PLAN.md`。

### 第三优先级：提交材料

- [ ] 替换正式签名并打包 release APK。
- [ ] 录制 1 分钟完整流程演示视频（清洁/整理/设计）。
- [ ] 更新 README / PROJECT_HANDOFF 与代码状态保持一致。

---

## 5. 当前阻塞项

- [ ] **无真机** → 手部追踪、真实 mesh 识别、Tripo 真实 API、真机性能都只能在 Emulator 上有限验证。
- [x] **Hand Tracking 权限在 Emulator 未生效** → 已确认是 Emulator 系统限制，真机 manifest 权限已声明。
- [x] **Android SDK 平台版本统一** → `compileSdk/targetSdk=35`，移除多余的 `android.suppressUnsupportedCompileSdk`。
- [x] **Tripo API 尚未真实调用** → v3 接口已接，程序化奖励兜底，不阻塞 Emulator 演示。
- [ ] **正式签名** → 当前 Release 使用 debug keystore。
- [ ] **SpatialPack metadata 警告** → SDK manifest 合并提示，不影响运行。

---

## 6. 仓库与运行命令

```bash
cd "/Users/ec/Desktop/飞书/house hero/house-hero"
./gradlew :app:assembleDebug

# 启动 Emulator
/Users/ec/.npm-global/bin/pico-cli emulator start

# 安装并启动
./gradlew :app:installDebug
/Users/ec/.npm-global/bin/pico-cli app launch com.roomhero.app

# 截图
/Users/ec/.npm-global/bin/pico-cli capture screenshot --spatial --size 1920x1080 --out screenshot.png
```

GitHub: https://github.com/1535573626-wq/house-hero.git
