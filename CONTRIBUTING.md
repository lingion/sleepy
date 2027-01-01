# 贡献指南 (Contributing)

感谢你对 Sleepy 的关注！无论是报 bug、交 PR 还是让学校支持教务直连，这里都有你要的信息。

中文为主，英文亦可。想先摸清代码结构，看 [wiki 的架构总览](https://github.com/lingion/sleepy/wiki/Architecture) 与 [代码库地图](https://github.com/lingion/sleepy/wiki/Codebase-Map)；功能细节、适配流程、测试体系也都在 [wiki](https://github.com/lingion/sleepy/wiki) 里。

## 构建环境

```bash
git clone https://github.com/lingion/sleepy.git
cd sleepy
./gradlew :app:assembleDebug
```

需要 JDK 25 和 Android SDK Platform 37.2。Gradle 由仓库自带的 Wrapper 下载，不用另装。首次构建要联网下载 Gradle 和依赖。Android Studio 需支持 [AGP 9.5](https://developer.android.com/build/releases/agp-9-5-0-release-notes)。

Debug、Release 和 Benchmark 构建都会用 Python 3 裁剪 [Glasmio 图标资源](third-party/uihelper-sfcompose/README.md)。默认命令在 Windows 上是 `python`，其他系统上是 `python3`。可用 `-Psleepy.python=解释器路径` 指定。

提交 PR 前先运行与改动相关的行为测试。PR 的 [CI 工作流](.github/workflows/ci.yml)会运行 Debug 单测、液态玻璃模块宿主测试、Release 控制台生命周期测试、Lint 和 Release 打包。完整 Release 单测由 [Nightly](docs/ci-automation.md#22-nightly-main-体检-githubworkflowsnightlyyml) 单独运行。

### JDK

- 完整版本记录在 [`.tool-versions`](.tool-versions)，CI、Nightly 和 Release 都从该文件安装。安装对应的 Temurin JDK，把 `JAVA_HOME` 指向它的根目录（不是 `bin`），并把 `bin` 加入 `PATH`；Android Studio 的 Gradle JDK 选同一版本。用 asdf 的话可以通过 Java 插件执行 `asdf install`。
- 用 `./gradlew --version`（Windows 为 `.\gradlew.bat --version`）检查 `Daemon JVM`，不要只看 `java -version`。
- [`gradle/gradle-daemon-jvm.properties`](gradle/gradle-daemon-jvm.properties) 将 Gradle Daemon 限定为 Java 25，本机缺少时会自动下载。它只限定主版本，不会升级本机已有 JDK 的补丁版本。
- Java / Kotlin 编译目标保持 17，最低 Android 版本不变。
- 手动更新 JDK 版本后执行 `python scripts/jdk_config.py` 同步下载地址，再执行 `python scripts/jdk_config.py --check` 验证。日常补丁更新由 Renovate 提交 PR，见 [JDK 自动更新](docs/ci-automation.md#23-jdk-补丁更新-renovatejson)。

### Android SDK

```bash
sdkmanager "platforms;android-37.2" "build-tools;36.0.0"
```

项目没有固定 `buildToolsVersion`，AGP 9.5 默认使用 Build Tools 36.0.0。

遇到 `SDK XML versions up to 3` 或 `SDK XML file of version 4` 警告时：

1. 确认是用仓库的 `gradlew` / `gradlew.bat` 构建。
2. 在 Android Studio 的 SDK Manager、SDK Tools 中更新 **Android SDK Command-line Tools (latest)**。
3. 让 IDE、`ANDROID_HOME` 和 `local.properties` 的 `sdk.dir` 指向同一个 SDK。
4. 命令行使用该 SDK 的 `cmdline-tools/latest/bin/sdkmanager`，避免 `PATH` 命中旧的 `tools/bin/sdkmanager`。参见 [sdkmanager 官方文档](https://developer.android.com/tools/sdkmanager)。

### 构建内存

本地 Gradle 和 Kotlin 守护进程的堆上限分别为 4 GiB 和 6 GiB。全量构建会同时编译多个变体，进程总内存还包括堆外开销和测试进程。要临时调整 Kotlin 堆，可运行 `./gradlew build -Pkotlin.daemon.jvmargs=-Xmx8g`。

GitHub Actions 使用 3 GiB 的 Gradle 堆和 2 GiB 的 Kotlin 堆。新增构建工作流时，请沿用 [CI](.github/workflows/ci.yml) 的 `GRADLE_OPTS`。若在独立容器中运行 Gradle，还需将 `GRADLE_OPTS` 和 `GITHUB_ACTIONS=true` 传入容器。

### Windows

PowerShell 和 CMD 都可以直接构建，不需要 WSL 或 Git Bash。JDK 按上文配置，再将 `ANDROID_HOME` 指向 SDK 根目录，或在项目根目录的 `local.properties` 里写 `sdk.dir=C:/Users/your-name/AppData/Local/Android/Sdk`（用正斜杠，换成实际路径，此文件已被 Git 忽略）。然后在项目根目录运行：

```powershell
.\gradlew.bat --version
.\gradlew.bat assembleDebug
.\gradlew.bat testDebugUnitTest
```

### 产物

调试包输出到 `app/build/outputs/apk/debug/`，按架构分包：arm64-v8a（主流真机）、armeabi-v7a（32 位设备）、x86_64（模拟器），另有 universal 包。

## 提 Bug

用 issue 模板（Bug Report / Feature Request / School Adaptation），不要开空白 issue。

- **教务直连问题**：附上用 [适配采集器](docs/adapt-kit/README.md) 抓的 `sleepy-adapt-*.zip` 包，定位会快很多。
- 报障时写清：机型 / Android 版本 / 学校 / 复现步骤。

## 提 PR

1. **从 `main` 拉个人 topic 分支**，不要直接向 `main` 推送；当前不需要共享的 `dev` 分支。命名：
   - 新功能 `feat/<scope>-<topic>`
   - 修 bug `fix/<scope>-<topic>` 或 `fix/issue-<N>-<topic>`
   - 教务适配 `adapt/<school-slug>-<topic>`
   - 文档 `docs/<topic>`

   以下示例假设 `origin` 指向 `lingion/sleepy`，`fork` 指向你的派生仓库。先用 `git remote -v` 核对名称，按实际配置替换。

   ```bash
   git fetch origin main
   git switch --no-track -c feat/your-topic origin/main
   # 在个人分支完成修改并提交
   git push -u fork HEAD
   ```

   从 fork 的个人分支向 `lingion/sleepy:main` 发起 Pull Request。后续提交推到同一分支即可更新 PR。
2. **一个分支一个主题**；小步 commit，格式 `<type>(<scope>): <subject>`，`<type>` ∈ {feat, fix, refactor, docs, test, chore, perf, build}。
3. **验证改动对应的行为**。例如修改新版正方解析器时：

   ```bash
   ./gradlew :app:testDebugUnitTest --tests '*JwNewZfParserTest'
   ```

   教务适配运行该校 fixture 测试。修改 WebView 采集脚本时运行对应的 `tools/test-*-fetch.js` 或 `scripts/test_*_capture.cjs`，实际执行采集逻辑。学校目录的测试资源在构建时从主资产生成，无需手动复制。只改文档不需要先完成 Android 全量测试。

   测试应调用生产逻辑并检查结果。不要用源码字符串、函数名、注释、动画参数或复制到测试里的业务函数作为行为证据。已有行为覆盖的场景不重复添加测试。完整检查仍可在本地运行 `./gradlew :app:testDebugUnitTest :app:lintDebug`。

   采集器改动在 `tools/sleepy-collector` 运行 `go test -p 1 -parallel 1 ./...`。默认测试不下载浏览器、不访问线上更新服务。需要验证真实浏览器采集时，运行 `SLEEPY_CFT_E2E=1 go test -p 1 -parallel 1 ./...`，可能下载约 180 MB 的 Chrome；CI 会启用这组集成测试。

4. PR 描述写清动机和行为变化；关联 issue 用 `ref #N`（不用 `Fixes #N`，由维护者合并后统一关闭）。
5. **合并走 PR + squash**。维护者在检查通过后合并到 `main`。`commit-lint` 会逐条校验 PR 中的提交信息。
6. [CI 工作流](.github/workflows/ci.yml)包含八项检查，分别为 `commit-lint`、`release-notes-consumers`、`school-catalog-check`、`collector-test`、`jw-fetch-js-test`、`android-unit-test`、`android-lint` 和 `android-assemble`。
7. 构建会比较最近可达标签和发布说明文件名中的最高版本，详见 [VERSIONING.md](VERSIONING.md)。维护者推送版本标签后触发正式发布。

## 云端构建与测试

需要调试包时，可在启用 Actions 的 fork 推送分支，或由有权限的维护者手动构建 PR 的合并引用。PR 检查结果见 Checks。设备测试需另行运行，详细命令和产物说明见 [CI 自动化](docs/ci-automation.md)。

## 教务适配的特殊要求

新增/修改学校适配不是普通代码提交，额外要求：

新增学校必须同时补齐教务入口和城市推荐数据，字段模板、官网核查要求与验证命令见 [新增学校与城市推荐数据规范](docs/adding-school-city.md)。城市表的键必须与目录名称完全一致；不能按校名中的地名猜城市。

1. **调研归档**：解析规则要能对上真实页面。你的采集包（`sleepy-adapt.zip`）就是最好的依据；提交时说明页面上哪个元素对应哪条解析规则。
2. **致谢**：参考他人维护的教务或课表项目时，在 PR 中列出来源，维护者会更新来源清单与官网开源声明。应用内「关于 → 开源声明」打开官网页面。
3. **测试**：每所学校带 fixture 测试；解析规则改动必须先有失败的测试再修（红→绿）。

## Commit 身份

- 贡献者用本人邮箱，遵守上面的 commit 格式。
- commit 尾注不要加 AI 署名（如 `Co-Authored-By: ...`），保持历史干净。
