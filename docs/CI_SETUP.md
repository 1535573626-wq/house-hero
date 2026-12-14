# GitHub Actions 接入指南

本项目已加入 `.github/workflows/android-ci.yml`，包含两个 job：

| Job | 触发条件 | 做什么 |
|---|---|---|
| `build` | push / PR 到 `main`、手动触发 | 单元测试 → 构建 Debug APK → 构建 Release APK → 上传两个 APK 为 artifact |
| `release` | 推送 `v*` 标签（需 `build` 通过） | 还原签名 keystore → 正式签名构建 → 上传 APK → 创建 GitHub Release |

## 一、你需要做的事（3 步）

### 步骤 1：确认仓库已启用 Actions

仓库地址：`https://github.com/1535573626-wq/house-hero`

进入 **Settings → Actions → General**，确认 **Actions permissions** 选的是允许工作流运行（`Allow all actions and reusable workflows` 或至少 `Allow actions created and maintained by PICO`）。

### 步骤 2：签名 Secrets（仅正式发布需要）

**Settings → Secrets and variables → Actions → New repository secret**，逐个添加：

| Secret 名 | 是否必需 | 内容 | 说明 |
|---|---|---|---|
| `RELEASE_KEYSTORE_BASE64` | 仅正式发布需要 | keystore 文件的 base64 编码 | 见下方生成命令 |
| `RELEASE_KEYSTORE_PASSWORD` | 仅正式发布需要 | keystore 密码 | |
| `RELEASE_KEY_ALIAS` | 仅正式发布需要 | 密钥别名 | |
| `RELEASE_KEY_PASSWORD` | 仅正式发布需要 | 密钥密码 | |

keystore 的 base64 编码（在本地执行，输出粘贴到 Secret）：

```bash
base64 -i ~/path/to/release.keystore | tr -d '\n'
```

> **不配签名也能跑通**：`app/build.gradle.kts` 里 release 构建在没有 `RELEASE_KEYSTORE` 环境变量时会自动回退到 debug 签名，所以 `build` job 永远不会因为缺签名而失败。只有打正式标签时才需要上面四个签名 Secret。

> **不需要配置 Tripo token Secret**：本仓库是公开仓库，CI 不把任何 API 密钥编译进 APK（详见第五节）。使用者可在应用内 **设置 → Tripo API Token** 自行填写。

### 步骤 3：验证

推送到 `main` 后打开仓库的 **Actions** 页签，应该能看到 `Android CI / Build & Test` 跑起来。

本地也可以手动触发：**Actions → Android CI → Run workflow**。

## 二、CI 环境说明

工作流用到的环境（已在本地验证可达）：

- **JDK 17**（`actions/setup-java`，Temurin）
- **Android SDK Platform 35 + Build-Tools 35.0.0**（`android-actions/setup-android` + `sdkmanager`）
- **Gradle 8.13**（走仓库自带的 `gradlew`，分发源为 `mirrors.cloud.tencent.com`，支持断点续传）
- **PICO Spatial SDK 6.2.8**：由 `settings.gradle.kts` 中已配置的字节仓库提供：
  `https://artifact.bytedance.com/repository/Volcengine`
  （已确认该仓库返回 200，Maven Central 上不存在该构件）

`local.properties` 不入库，CI 在构建前写入：

```properties
sdk.dir=$ANDROID_HOME
TRIPO_API_TOKEN=
```

构建脚本的 token 读取优先级：`local.properties` → 环境变量 `TRIPO_API_TOKEN` → `/tmp/tripo_token.txt`。

> 环境变量排在 `/tmp` 文件之前，是为了让 CI 注入的值不会被本机残留的临时文件遮蔽。

## 三、密钥安全策略（重要）

本仓库是 **public** 仓库，因此：

- **CI 不注入任何 Tripo 密钥**，构建出的 APK 里 `BuildConfig.TRIPO_API_TOKEN` 为空字符串。
- **使用者可在应用内自行填写密钥**：设置面板 → **Tripo API Token** → 输入 `tsk_` 开头的 token → 保存。
  token 存于应用私有 `SharedPreferences`，不外传、不入库、不进版本库。
- 该 token 的作用范围仅限「排行榜奖品等实时生成的 3D 模型」。**污渍模型已预置 16 个 GLB** 在
  `app/src/main/assets/tripo/`，不受 token 影响，缺 token 也能正常游玩。
- 开发者本地构建若想带上自己的密钥，按优先级把 token 写进 `local.properties`、
  环境变量 `TRIPO_API_TOKEN`，或 `/tmp/tripo_token.txt`（避免把 key 贴进对话）。

> **不要把真实 token 提交进仓库**：APK 内的字符串可被轻易提取，公开仓库的 Release 产物等同于公开发布密钥。

## 四、分支保护（可选但推荐）

给 `main` 加保护规则，让 CI 成为合并前置条件：

1. **Settings → Branches → Add rule**（或编辑已有 `main` 规则）
2. Branch name pattern：`main`
3. 勾选 **Require status checks to pass before merging**
4. 搜索并勾选 **`Build & Test`**（就是 `build` job 的检查名）
5. 建议同时勾选 **Require branches to be up to date before merging**

## 五、发布流程

```bash
git tag v1.0.0
git push origin v1.0.0
```

推送标签后 `release` job 会自动运行，产出已签名的 `app-release.apk` 并创建 GitHub Release（自动生成 release notes）。

## 六、常见问题

| 现象 | 原因与处理 |
|---|---|
| `refusing to allow a Personal Access Token to create or update workflow .github/workflows/... without workflow scope` | 推送 workflow 文件用的 PAT 缺少 `workflow` 权限。三种解法见下方「推送 workflow 文件被拒」 |
| 构建报 `Could not find com.pico.spatial.core:core:6.2.8` | 字节仓库不可达。检查 `settings.gradle.kts` 中该仓库配置是否被改动 |
| `sdkmanager` 步骤失败 | runner 的 `ANDROID_HOME` 未就绪，确认 `android-actions/setup-android` 步骤在 `sdkmanager` 之前 |
| Release APK 无法安装到真机 | 未配置签名 Secret，产物用的是 debug 签名。补齐四个签名 Secret 后重新打标签 |
| 单元测试失败 | `StainScalingTest` 覆盖污渍密度换算与结算评级，改动 `StainScaling` 或 `CleaningEvaluator` 时需同步更新断言 |
| APK 里 3D 模型生成不可用 | 公开构建不嵌密钥。在应用 **设置 → Tripo API Token** 填入自己的 token；污渍模型已预置，不受影响 |

## 七、推送 workflow 文件被拒（workflow scope）

GitHub 规定：用 **PAT** 推送 `.github/workflows/` 下的文件必须具备 `workflow` scope。
只有 `repo` scope 的 PAT 会被拒绝（GitHub API 写该目录也返回 404）。三种解法任选其一：

### 解法 A：给 PAT 加 `workflow` scope（推荐）

1. **Settings → Developer settings → Personal access tokens → Tokens (classic)**
2. 点开你正在用的那个 token → **Edit**（需重新输入密码）
3. 勾选 **`workflow`** scope → **Update token**
4. 本地重新登录一次凭据后推送：

```bash
git add .github/workflows/android-ci.yml
git commit -m "ci: add GitHub Actions workflow"
git push origin main
```

### 解法 B：改用 SSH 推送（无需改 PAT）

1. 生成密钥（若已有可跳过）：

```bash
ssh-keygen -t ed25519 -f ~/.ssh/househero_github -C "househero-deploy"
```

2. 复制公钥，粘贴到 GitHub **Settings → SSH and GPG keys → New SSH key**：

```bash
pbcopy < ~/.ssh/househero_github.pub
```

3. 临时用 SSH remote 推送（不改全局配置）：

```bash
git push git@github.com:1535573626-wq/house-hero.git main
```

> 若 SSH 连不上 22 端口（本机常见），GitHub 提供 443 端口备用通道：
> `ssh -T -p 443 git@ssh.github.com`

### 解法 C：用 GitHub 网页直接创建文件

仓库 → **Add file → Create new file** → 路径填 `.github/workflows/android-ci.yml` → 粘贴本仓库
`.github/workflows/android-ci.yml` 的内容 → 直接提交。网页端账号登录态不受 PAT scope 限制。
