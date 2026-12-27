# CI 自动化 / 免费算力手册 ("CI 白嫖厨房")

本仓库是 **public**,GitHub Actions 对 public 仓库的 Linux/Windows runner **完全免费、不设分钟数上限**(macOS runner 也是 free tier,只是并发低、要排队)。这意味着凡是"本地跑不动、跑不得、跑得慢"的重活,都可以甩给 CI 的云端机器:4 核 16G、海外直连带宽、干净的 Linux/macOS 环境。

一句话:**你只负责 `git push` 和点按钮,算力账单 GitHub 买单。**

> 适用边界:Actions 的设计用途是"构建 / 测试 / 部署"。不要用它挖矿、当网盘/CDN、挂代理、长时间纯下载刷流量——那会触发 fair-use 封禁。下面每一项都是正经 CI 用途。

---

## 0. 为什么需要它(本地痛点对照)

| 本地跑不了的事 | 原因 | CI 怎么解决 |
|---|---|---|
| Android clean build / R8 / Robolectric | 3.2G 内存 + swap 撑不住,JVM 一炸全卡 | Linux runner 16G 内存随便造 |
| 模拟器 instrumentation 测试 | 本地没 KVM 或内存不够起 emulator | Linux runner 有硬件加速 KVM |
| iOS 打包 / 模拟器测试 | 本机是 Linux,根本没有 Xcode/macOS | macOS runner 原生 xcodebuild |
| 海外依赖 / 数据采集 | 本地代理下载 GitHub 掉到 ~3KB/s | runner 海外直连,快几十倍 |
| 依赖升级 / 定时体检 | 手工做容易忘、占用本地机器 | dependabot + schedule 自动开 PR |

---

## 构建环境

完整的 Temurin JDK 25 版本由根目录 `.tool-versions` 管理。CI、Nightly 和 Release 使用 `setup-java` 的 `java-version-file` 读取当前提交中的版本，不在构建时追踪最新补丁。Release 标签因此保留其选定的 JDK 版本，实际 Java 和 Gradle JVM 信息也会写入构建日志。

Debug 构建读取目标源码的 `.tool-versions`（只读取版本数据，不执行源码）；历史源码没有该文件时，使用可信工作流源码 `tooling/.tool-versions`。独立签名任务始终使用可信工作流的版本文件。构建容器挂载 runner 安装的 JDK。本地应安装 `.tool-versions` 指定版本；Gradle 的 Daemon 配置只限定主版本，不能代替本地补丁版本管理。

使用 `./gradlew --version`（Windows 为 `.\gradlew.bat --version`）检查 `Daemon JVM`，不要仅依赖 `java -version`：后者可能与 `JAVA_HOME` 或 IDE 选择的 JDK 不同。Java / Kotlin 的编译目标保持 17，`minSdk=26`；升级构建 JDK 不提高最低 Android 版本。安装步骤见[贡献指南](../CONTRIBUTING.md#构建环境)。

依赖升级后，至少验证 `:app:testDebugUnitTest`、`:app:lintDebug` 和 `:app:assembleRelease`；Release 控制台生命周期测试使用 `./gradlew -I scripts/console-lifecycle.init.gradle :app:testReleaseUnitTest --tests '*ReleaseConsoleLifecycleTest'`。CI 和 Release 还会执行 `python3 scripts/jdk_config.py --check`，阻止版本文件与 Gradle 备用下载地址不一致的提交进入发布构建。

## 1. 获取 debug APK

### 1.1 提交分支后自动构建

向 Sleepy 的 `main` 发起非草稿 PR、更新已有 PR 或推送 `main` 后，Debug APK Build 会固定本次事件的源码身份，并在一次性无凭证容器中构建。构建和独立签名都成功后，可信签名任务会在原 PR 评论各架构的下载链接；后续成功构建会更新同一条机器人评论，不重复刷屏。评论只表示 APK 可用，单元测试和 lint 仍以 PR Checks 为准。

官方 PR、main push 和手动选择 ref 的最终 debug 包统一使用现有 `DEBUG_KEYSTORE_BASE64` 证书。构建 runner 不接触官方密钥，独立签名 runner 只从官方 `main` 读取签名工具。fork 的分支 push 只生成临时签名包，不进入官方仓库的 PR 评论链。

### 1.2 手动选择源码与架构

打开 **Actions → Debug APK Build → Run workflow**。上方分支选择决定工作流版本；`ref` 留空时构建所选分支的固定提交，填写时可指定分支、标签、完整 SHA 或 `refs/pull/编号/merge`，例如 `refs/pull/123/merge`。只有在 `main` 工作流上使用开放 PR 的合并引用时，签名成功后才会在对应 PR 更新官方 APK 评论；脚本会通过 PR API 核对 PR 状态、head SHA 和 merge SHA，拒绝任意分支的伪 PR 评论。出现合并冲突时，先解决冲突再构建。`build-info.json` 的 `source_sha` 记录本次实际打包的提交。

官方仓库手动选择分支也会在同一构建页交付官方签名包：签名任务固定调用官方 `main` 的可复用工作流，签名工具也只从官方 `main` 读取；上方所选分支仅提供构建流程与默认源码目标。`ref` 留空仍构建所选分支的固定提交，填写时覆盖源码目标，`abi=all` 分别提供四种下载。

此修复必须先合入官方 `main`，并同步到上方所选的工作流分支。历史分支或标签里的旧工作流不会自动升级；构建这类源码时，上方选择 `main`，在下方 `ref` 填目标分支、标签或完整 SHA。独立 fork 仍不进入官方签名。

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

`abi` 可选 `all`、`arm64-v8a`、`armeabi-v7a`（V7A）、`x86_64`、`universal`。单选会改变实际 APK 生成配置，不只筛选上传文件。显式指定 ref 的构建和不同 ABI 请求不会互相取消；同一个目标与架构的后续手动请求会替代之前未完成的请求。

### 1.3 下载、源码身份与签名

进入对应的 **Debug APK Build** 运行，等待 `sign-debug` 成功后，在该页的 **Artifacts** 下载名称含 `official` 的架构包。登录 GitHub 即可下载，官方包保留 7 天。每个 ZIP 包含该架构 APK、`build-info.json` 和 `sha256sums.txt`。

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

### 1.4 模拟器测试

当前仓库没有名为 Android Emulator Test 的手动工作流。模拟器或设备测试请按项目实际测试工具执行，不使用此前文档中的失效命令。

### 1.5 iOS 无签名 IPA 构建(见 sleepy-ios 仓库)
```bash
# 在 sleepy-ios 目录 (默认分支是 master)
gh workflow run "iOS Build" -f ref=master -f config=Release
```
- macOS runner 跑 `xcodegen` + `xcodebuild`,产出无签名 IPA(供 AltStore 重签)。
- 本机没有 Xcode,这条路径**只能靠 CI**。

### 1.6 全量截图 (`.github/workflows/readme-screenshots.yml`)

用当前代码的 debug 包在云端模拟器上拍全部手机、平板和小组件截图，深色、浅色各一套，四台模拟器并行，约 20 到 30 分钟。只拍 Material 主题。有三种触发方式：

- **PR 可选项**：给 PR 加 `screenshots` 标签，按加标签时的代码拍一次。之后再推送不会自动重拍，需要时移除标签再加回去。这项检查不影响合并。
- **手动运行**：`gh workflow run "README Screenshots" --repo lingion/sleepy --ref main`
- **发版 PR** 的源分支以 `release/` 开头。CI 在 `android-assemble` 里同时验证 Release 和截图专用 Debug 能成功打包。`android-unit-test-results` 保存对应提交的单测报告。排查失败时按提交查看作业日志，修复后在原分支继续跑 CI。
- **发版**时，推送版本标签触发 Release。先运行单元测试和 lint，再从同一提交构建签名 Release 包和截图用的 x86_64 Debug 包。流水线核对包名、版本号、架构及正式签名后，把已构建的 Debug 包交给四台模拟器。截图包保留独立的应用 ID，页面上显示正式版本号。

标签运行的单测和 lint 报告保存在 `release-checks`，与截图产物 `readme-screenshots` 一起保留 14 天。浅色图和专用的深色网格图在根目录，深色套图放在 `dark/`。模拟器会检查目标页、重复图片和明暗模式。发布前，流程从本次产物逐一取出 README 所需图片并运行 `scripts/validate_readme_assets.py`，再用官网已有的 `scripts/import-shots.py` 检查并转换两套图。检查通过才用已核验的 APK、校验文件和双语发布说明创建 GitHub Release。模拟器故障可在运行页选择 **Re-run failed jobs** 补跑。

发布后，`sync-screenshots` 使用校验过的图片更新两个仓库。有图片变化才提交，直接进两个仓库的 main，不建分支也不开 PR。提交前确认本版仍是最新正式版，且改动只含 `docs/screenshots/` 或 `src/assets/screenshots/` 下的 png。主线在发版期间前进时，先再次确认本版仍是最新正式版，再接到最新提交之后重试，不强推；与主线上的图片冲突时不提交并报错。官网收到提交后由 `build-deploy` 部署。单独手动运行和 PR 标签触发只生成截图产物。

`SLEEPY_SITE_DISPATCH_TOKEN` 需属于维护者，在两个仓库有管理员角色和写入内容的权限，才能越过主线保护直接提交，并能向官网发送发布事件。发版说明由维护者一次确认，截图和官网同步均通过自动检查。

---

## 2. 全自动、你不用管的工作流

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
gh run watch <run-id>
gh run view <run-id> --log-failed

# 下载构建 run 的全部官方安装包
gh run download <run-id> --pattern '*official*'

# 一次性看最近 run 和产物名
gh run list --workflow "Debug APK Build" --limit 5
```

> 提示:`workflow_dispatch` 只有当工作流文件存在于**默认分支(main)**时才能触发。给其他项目加同类能力时,先合进 main 再点,别在临时分支上试。

---

## 4. 免费额度与硬限制(避免踩坑)

- public 仓库:Linux/Windows/macOS runner 全免费,分钟数无限(受 fair-use 约束)。
- 单个 job 最长 **6 小时**,超时被截断。本仓库最重的模拟器 job 设了 60 分钟。
- artifact 保留 1–90 天(官方 debug 包 7 天，待签名中间产物 1 天);cache 总额 10 GB/仓库,LRU 淘汰。
- 并发:free plan 最多 20 个并发 job、5 个并发 macOS。所以 `concurrency` 块里都配了 `cancel-in-progress`,同类任务只保留最新一次。
- **secret 不进日志**:本仓库的 `RELEASE_KEYSTORE_BASE64` / `DEBUG_KEYSTORE_BASE64` 只从仓库 secrets 注入,fork PR 读不到,不会泄露。

---

## 5. 给贡献者:怎么加一条新的"白嫖"能力

1. 在 `.github/workflows/` 新建 `*.yml`,优先用 `workflow_dispatch + inputs`(手动、可参数化),别污染 PR 门禁。
2. 密钥只在明确受信任的路径通过 `secrets.*` 注入，禁止向外部源码构建传入已有签名密钥。需要固定签名的主线构建缺密钥必须失败，不能静默回退。
3. 加 `concurrency` + `timeout-minutes` + `permissions: contents: read`(最小权限)。
4. **把它合进 main**,否则 dispatch 点不动。
5. 回到本页 §1/§2 补一行说明,让下一个人知道有这道菜。

需要大算力又装不下的工具(ffmpeg、OCR、大型代码扫描),照这个模式加一个 dispatch workflow 即可,不必要求每个贡献者本地都装。
