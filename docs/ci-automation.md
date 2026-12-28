# CI 自动化与构建指南

| 想做什么 | 在哪里查看或运行 |
|---|---|
| 检查 PR 的编译、测试、Lint 和目录数据 | PR 的 Checks 页，任务定义见 [CI](../.github/workflows/ci.yml) |
| 构建指定架构、分支或 PR 合并结果的调试包 | [Debug APK Build](../.github/workflows/debug-apk.yml) |
| 拍摄手机、平板和小组件截图 | [README Screenshots](../.github/workflows/readme-screenshots.yml) |
| 运行全量 Gradle 构建和全部 Release 单测 | [Nightly Main Check](../.github/workflows/nightly.yml) |
| 发布正式版 | 维护者推送版本标签，触发 [Release](../.github/workflows/release.yml) |

PR 的 `android-assemble` 检查打包和 R8。若要在同一设备上与正式版并存，请选择 Debug APK Build 生成的 `com.lingion.sleepy.debug`。

---

## 构建环境

完整的 Temurin JDK 25 版本由根目录 `.tool-versions` 管理。CI、Nightly 和 Release 使用 `setup-java` 的 `java-version-file` 读取当前提交中的版本，不在构建时追踪最新补丁。Release 标签因此保留其选定的 JDK 版本，实际 Java 和 Gradle JVM 信息也会写入构建日志。

Debug 构建读取目标源码的 `.tool-versions`（只读取版本数据，不执行源码）；历史源码没有该文件时，使用可信工作流源码 `tooling/.tool-versions`。独立签名任务始终使用可信工作流的版本文件。构建容器挂载 runner 安装的 JDK。本地应安装 `.tool-versions` 指定版本；Gradle 的 Daemon 配置只限定主版本，不能代替本地补丁版本管理。

使用 `./gradlew --version`（Windows 为 `.\gradlew.bat --version`）检查 `Daemon JVM`，不要仅依赖 `java -version`：后者可能与 `JAVA_HOME` 或 IDE 选择的 JDK 不同。Java / Kotlin 的编译目标保持 17，`minSdk=26`；升级构建 JDK 不提高最低 Android 版本。安装步骤见[贡献指南](../CONTRIBUTING.md#构建环境)。

依赖升级后，至少验证 `:app:testDebugUnitTest`、`:app:lintDebug` 和 `:app:assembleRelease`；Release 控制台生命周期测试使用 `./gradlew -I scripts/console-lifecycle.init.gradle :app:testReleaseUnitTest --tests '*ReleaseConsoleLifecycleTest'`。CI 和 Release 还会执行 `python3 scripts/jdk_config.py --check`，阻止版本文件与 Gradle 备用下载地址不一致的提交进入发布构建。

## 1. 获取 debug APK

### 1.1 提交分支后自动构建

上游仓库推送 `main`、启用 Actions 的 fork 推送分支，都可以触发 [Debug APK Build](../.github/workflows/debug-apk.yml)。仅创建或更新 PR 不会自动触发这个工作流。要为 PR 获取官方调试包，可按下一节手动构建合并引用。

上游的构建和签名分开执行。[独立签名任务](../.github/workflows/debug-sign.yml)从官方 `main` 读取签名工具。fork 构建使用临时签名，只上传保留 1 天的 `debug-signing-input-*` 产物，不会生成带 `official` 的下载包或更新上游 PR 评论。

### 1.2 手动选择源码与架构

打开 **Actions → Debug APK Build → Run workflow**。上方分支选择决定工作流版本；`ref` 留空时构建所选分支的固定提交，填写时可指定分支、标签、完整 SHA 或 `refs/pull/编号/merge`，例如 `refs/pull/123/merge`。只有在 `main` 工作流上使用开放 PR 的合并引用时，签名成功后才会在对应 PR 更新官方 APK 评论；脚本会通过 PR API 核对 PR 状态、head SHA 和 merge SHA，拒绝任意分支的伪 PR 评论。出现合并冲突时，先解决冲突再构建。`build-info.json` 的 `source_sha` 记录本次实际打包的提交。

例如，为开放的 PR #123 构建官方调试包，可在上游仓库运行以下命令。请把 123 换成实际编号。

```bash
gh workflow run "Debug APK Build" --repo lingion/sleepy --ref main -f ref=refs/pull/123/merge -f abi=all
```

上游手动选择其他分支时，签名仍由 `main` 的可复用工作流完成，但不会更新 PR 评论。要构建历史代码，建议选择 `main` 上的工作流，在 `ref` 中指定旧分支、标签或完整 SHA。

```bash
# 从选中的分支运行，只生成 V7A APK；将仓库名换成自己的 fork
# 该分支需要包含新版工作流与辅助工具。
gh workflow run "Debug APK Build" --repo YOUR_LOGIN/sleepy \
  --ref feature/example -f abi=armeabi-v7a

# 使用 main 的工作流构建任意已有分支，只生成 V7A APK
# 目标分支可以早于这次 CI 改动，辅助工具来自工作流版本。
gh workflow run "Debug APK Build" --repo lingion/sleepy \
  --ref main -f ref=feature/example -f abi=armeabi-v7a

# 使用 main 的工作流构建历史标签的 universal 包
gh workflow run "Debug APK Build" --repo lingion/sleepy \
  --ref main -f ref=v1.0.63 -f abi=universal

# 最新主线包，ref 留空，允许使用项目固定 debug 签名
gh workflow run "Debug APK Build" --repo lingion/sleepy --ref main -f abi=all
```

`abi` 可选 `all`、`arm64-v8a`、`armeabi-v7a`（V7A）、`x86_64` 或 `universal`。单选只构建指定的 APK。手动构建按仓库、目标引用和 ABI 分组，同组后续请求会取消仍在进行的 `assemble-debug` 作业，不同组可以并行。目标引用按字面区分，`ref` 留空时取运行工作流的完整 Git 引用，因此留空与显式填写 `main` 属于不同组。

### 1.3 下载、源码身份与签名

在上游仓库的 **Debug APK Build** 运行页等待 `sign-debug` 成功，再从 **Artifacts** 下载名称含 `official` 的架构包。官方调试包保留 7 天，每个 ZIP 包含 APK、`build-info.json` 和 `sha256sums.txt`。

构建与签名之间会暂时出现 `debug-signing-input-运行ID-尝试编号` 中间 ZIP。全部官方包上传成功后，流程自动删除它及同一运行旧尝试的包，最终页面只保留本次所选 ABI 的官方包。签名失败不发布最终包；上传失败会保留中间产物供排查，最多 1 天。重跑时选择 **Re-run all jobs**，确保构建与签名对应同一个尝试编号。

官方 APK 和 artifact 名包含源码上下文、源码短 SHA、架构、运行编号和尝试编号，例如 `sleepy-debug-official-pr423-a1b2c3d4e5f6-armeabi-v7a-r20-a1`。完整 SHA、实际包名、版本、签名证书指纹和原构建地址记录在元数据中。机器人评论只保留当前 PR head 对应的成功构建，过期构建不会覆盖新链接。

```bash
gh run list --repo lingion/sleepy --workflow "Debug APK Build" --limit 5
gh run download RUN_ID --repo lingion/sleepy --pattern '*official*armeabi-v7a*' --dir ./debug-download
# 进入下载目录后，对照 sha256sums.txt 校验 APK 与元数据
shasum -a 256 -c sha256sums.txt
```

目标源码的 Gradle 在一次性容器中执行。JDK、SDK、Git 元数据和注入工具以只读方式挂载，官方密钥只提供给独立签名 runner。

同包名、同证书且版本允许升级时，可跨次覆盖安装。过去临时签名的包无法直接迁移为官方签名，安装时仍可能提示签名冲突；不要为测试而直接卸载有数据的旧包。

当前源码的 debug 包使用 `com.lingion.sleepy.debug`，与正式版并存；历史分支可能尚未区分包名，以摘要和元数据中核验出的实际包名为准。历史代码是否还能编译也取决于其 Gradle、AGP 和依赖兼容性，工作流不会改写历史源码来修复构建。

APK 构建成功只代表出了包，PR 的测试与 lint 结果需另看。现有 CI 中的 `apks-debug-signing` 是使用 debug 签名的 release 构建，用于检查 release/R8 链路，不能与本工作流的真正 debug 包混淆。

### 1.4 Android 设备测试

`./gradlew :app:assembleDebugAndroidTest` 只构建设备测试包。要实际运行，请连接测试设备或启动模拟器后执行 `./gradlew :app:connectedDebugAndroidTest`。测试会安装调试应用和测试包，建议使用专用设备或模拟器。截图工作流只执行截图流程。

### 1.5 临时 Release 构建

[Adhoc Release APK (unpublished)](../.github/workflows/release-apk-adhoc.yml) 供维护者手动构建，使用正式签名并校验证书。它不创建标签或 GitHub Release。iOS 的工作流由 [sleepy-ios](https://github.com/lingion/sleepy-ios) 独立维护。

### 1.6 全量截图 (`.github/workflows/readme-screenshots.yml`)

[README Screenshots](../.github/workflows/readme-screenshots.yml) 用 Debug 包在云端模拟器上拍摄手机、平板和小组件截图，包含 Material 主题的深色与浅色两套。以下三种方式会触发截图。

- **PR 可选项**：给 PR 加 `screenshots` 标签，按加标签时的代码拍一次。之后再推送不会自动重拍，需要时移除标签再加回去。这项检查不影响合并。
- **手动运行**：`gh workflow run "README Screenshots" --repo lingion/sleepy --ref main`
- **发版**时，推送版本标签触发 Release。先运行单元测试和 lint，再从同一提交构建签名 Release 包和截图用的 x86_64 Debug 包。流水线核对包名、版本号、架构及正式签名后，把已构建的 Debug 包交给四台模拟器。截图包保留独立的应用 ID，页面上显示正式版本号。

源分支以 `release/` 开头的 PR 会在 `android-assemble` 中额外构建截图专用 Debug 包。这个检查只验证打包，实际拍摄需要以上任一触发方式。

排查 PR 单测失败时，可在对应 CI 运行页下载 `android-unit-test-results`，其中包含应用和液态玻璃模块生成的测试结果 XML，保留 7 天。

标签运行的单测和 Lint 报告保存在 `release-checks`，与截图产物 `readme-screenshots` 一起保留 14 天。浅色图和专用的深色网格图在根目录，深色套图放在 `dark/`。发布前，流水线运行 `scripts/validate_readme_assets.py`，再用官网的 `scripts/import-shots.py` 检查并转换两套图。检查通过后才创建 GitHub Release。

发布后，`sync-screenshots` 使用校验过的图片更新两个仓库。有图片变化才提交，直接进两个仓库的 main，不建分支也不开 PR。提交前确认本版仍是最新正式版，且改动只含 `docs/screenshots/` 或 `src/assets/screenshots/` 下的 png。主线在发版期间前进时，先再次确认本版仍是最新正式版，再接到最新提交之后重试，不强推；与主线上的图片冲突时不提交并报错。官网收到提交后由 `build-deploy` 部署。单独手动运行和 PR 标签触发只生成截图产物。

`SLEEPY_SITE_DISPATCH_TOKEN` 需属于维护者，在两个仓库有管理员角色和写入内容的权限，才能越过主线保护直接提交，并能向官网发送发布事件。发版说明由维护者一次确认，截图和官网同步均通过自动检查。

---

## 2. 定时检查与依赖更新

### 2.1 Dependabot 依赖升级 (`.github/dependabot.yml`)
Dependabot 每周检查 Gradle 和 GitHub Actions 依赖，每月检查 collector 的 Go 依赖，按生态分组提交 PR。实际采用的版本以合入 `main` 的配置为准。

### 2.2 Nightly main 体检 (`.github/workflows/nightly.yml`)
Nightly Main Check 每天北京时间 02:30 检查 `main`。在 Actions 中手动选择分支运行时，始终执行全量检查。

定时运行先查询同一分支的 Nightly 历史。只有最近一次全量检查的 Gradle 构建和学校目录校验都成功、提交 SHA 未变且距该次启动不足 7 天时，才跳过这两个任务。仅执行了前置检查的记录不会重置 7 天计时。首次运行、提交变化、上次失败或取消、已满 7 天、查询历史失败时都会全量运行。运行摘要会显示判断原因。

全量检查时，学校目录校验独立运行。Gradle 先从仓库根目录运行所有模块接入 `build` 的编译、打包、单测和 lint 任务，再单独执行全部 Release 单测。

```bash
./gradlew build --continue --max-workers=1 --no-build-cache --rerun-tasks --stacktrace --console=plain
./gradlew :app:testReleaseUnitTest --init-script scripts/console-lifecycle.init.gradle \
  --max-workers=1 --no-build-cache --rerun-tasks --stacktrace --console=plain
```

第二条命令为 Robolectric 提供 Compose 测试宿主。两次调用保持独立，正式 APK 打包时不会引入该宿主。工作流还用固定版本的 sleepy-site 生成 `SLEEPY_RELEASE_MIRROR_FIXTURE` 指向的 HTML，避免镜像解析测试因缺少样本而跳过。单独在本地运行上述命令时，需要自行提供这个环境变量才能覆盖该用例。

每次重新执行任务，并限制并发以降低编译内存峰值。部分任务失败时，Gradle 会继续运行依赖已满足的其他任务，最终仍报告失败。可在运行页下载保留 7 天的 `nightly-gradle-reports`，查看各模块的测试和 lint 报告。需要设备或模拟器的测试不在 `build` 任务图内。

### 2.3 JDK 补丁更新 (`renovate.json`)

Renovate 专门管理 Temurin JDK；Gradle 依赖、GitHub Actions 和 Go 依赖继续由 Dependabot 管理。机器人每天在北京时间 00:00–03:59 的时间窗口检查官方 `adoptium/temurin25-binaries` 正式发布，将 `.tool-versions` 与 `gradle/gradle-daemon-jvm.properties` 的版本更新放在同一个 PR 中。配置仅允许 Java 25 的正式补丁和构建号更新，不自动升级 Java 主版本，也不自动合并。

两处版本使用同一官方发布源。`scripts/jdk_config.py --check` 确认 Gradle 文件与 `.tool-versions` 派生结果一致。更新 PR 运行单元测试、Lint 和 Release 打包检查。手动修改 `.tool-versions` 后，运行 `python scripts/jdk_config.py` 重新生成备用下载配置。

启用条件：将 `renovate.json` 合入默认分支，并为本仓库安装或授权 [Renovate GitHub App](https://github.com/apps/renovate)。仅提交配置文件不会自动安装 App。Renovate 获得仓库访问权限后按配置检查版本并创建升级 PR，无需新增个人访问令牌或自建定时任务。

---

## 3. 命令速查

```bash
# 列出所有工作流
gh workflow list

# 触发一个(带参数)
gh workflow run "Debug APK Build" -f abi=universal

# 看某次 run 的状态 / 日志
gh run watch RUN_ID
gh run view RUN_ID --log-failed

# 下载构建 run 的全部官方安装包
gh run download RUN_ID --pattern '*official*'

# 一次性看最近 run 和产物名
gh run list --workflow "Debug APK Build" --limit 5
```

将 `RUN_ID` 换成运行编号。操作 fork 时可加 `--repo YOUR_LOGIN/sleepy` 指定仓库。在默认分支上确认工作流支持 `workflow_dispatch` 后，再选择要运行的分支。

---

## 4. 维护工作流

- 按作业配置最小权限和超时。并发策略依任务而定，例如 Nightly 保留进行中的运行，截图任务按触发来源分组。
- 只在受信任的签名流程中使用项目签名密钥。官方签名缺失时应中止，避免分发临时签名包。
- 修改事件、参数或产物保留时间时，同步更新本页和相关工作流测试。
