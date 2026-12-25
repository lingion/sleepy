# 贡献指南 (Contributing)

感谢你对 Sleepy 的关注！无论是报 bug、交 PR 还是让学校支持教务直连，这里都有你要的信息。

中文为主，英文亦可。想先摸清代码结构，看 [wiki 的架构总览](https://github.com/lingion/sleepy/wiki/Architecture) 与 [代码库地图](https://github.com/lingion/sleepy/wiki/Codebase-Map)；功能细节、适配流程、测试体系也都在 [wiki](https://github.com/lingion/sleepy/wiki) 里。

## 构建环境

```bash
git clone https://github.com/lingion/sleepy.git
cd sleepy
./gradlew :app:assembleDebug
```

需要 JDK 25 和 Android SDK Platform 37。Gradle 由仓库自带的 Wrapper 下载，不用另装；首次构建要联网下载 Gradle 和依赖。Android Studio 需支持 [AGP 9.5](https://developer.android.com/build/releases/agp-9-5-0-release-notes)。

提交 PR 前先运行与改动相关的行为测试。完整单测、lint 和 Release 构建由 PR CI 执行。

### JDK

- 完整版本记录在 [`.tool-versions`](.tool-versions)，CI、Nightly 和 Release 都从该文件安装。安装对应的 Temurin JDK，把 `JAVA_HOME` 指向它的根目录（不是 `bin`），并把 `bin` 加入 `PATH`；Android Studio 的 Gradle JDK 选同一版本。用 asdf 的话可以通过 Java 插件执行 `asdf install`。
- 用 `./gradlew --version`（Windows 为 `.\gradlew.bat --version`）检查 `Daemon JVM`，不要只看 `java -version`。
- [`gradle/gradle-daemon-jvm.properties`](gradle/gradle-daemon-jvm.properties) 将 Gradle Daemon 限定为 Java 25，本机缺少时会自动下载。它只限定主版本，不会升级本机已有 JDK 的补丁版本。
- Java / Kotlin 编译目标保持 17，最低 Android 版本不变。
- 手动更新 JDK 版本后执行 `python scripts/jdk_config.py` 同步下载地址，再执行 `python scripts/jdk_config.py --check` 验证。日常补丁更新由 Renovate 提交 PR，见 [JDK 自动更新](docs/ci-automation.md#23-jdk-补丁更新-renovatejson)。

### Android SDK

```bash
sdkmanager "platforms;android-37.0" "build-tools;36.0.0"
```

项目没有固定 `buildToolsVersion`，AGP 9.5 默认使用 Build Tools 36.0.0。

遇到 `SDK XML versions up to 3` 或 `SDK XML file of version 4` 警告时：

1. 确认是用仓库的 `gradlew` / `gradlew.bat` 构建。
2. 在 Android Studio 的 SDK Manager、SDK Tools 中更新 **Android SDK Command-line Tools (latest)**。
3. 让 IDE、`ANDROID_HOME` 和 `local.properties` 的 `sdk.dir` 指向同一个 SDK。
4. 命令行使用该 SDK 的 `cmdline-tools/latest/bin/sdkmanager`，避免 `PATH` 命中旧的 `tools/bin/sdkmanager`。参见 [sdkmanager 官方文档](https://developer.android.com/tools/sdkmanager)。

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

   首次开始一个变更时，可以直接执行：

   ```bash
   git fetch origin
   git switch -c feat/your-topic origin/main
   git push -u origin HEAD
   ```

   如果是修 bug 或教务适配，把 `feat/your-topic` 换成对应的 `fix/...` 或 `adapt/...`。后续只在这个个人分支上 commit 和 push，再发起目标为 `main` 的 Pull Request。
2. **一个分支一个主题**；小步 commit，格式 `<type>(<scope>): <subject>`，`<type>` ∈ {feat, fix, refactor, docs, test, chore, perf, build}。
3. **验证改动对应的行为**。例如修改新版正方解析器时：

   ```bash
   ./gradlew :app:testDebugUnitTest --tests '*JwNewZfParserTest'
   ```

   教务适配运行该校 fixture 测试。修改 WebView 采集脚本时运行对应的 `tools/test-*-fetch.js` 或 `scripts/test_*_capture.cjs`，实际执行采集逻辑。学校目录的测试资源在构建时从主资产生成，无需手动复制。只改文档不需要先完成 Android 全量测试。

   测试应调用生产逻辑并检查结果。不要用源码字符串、函数名、注释、动画参数或复制到测试里的业务函数作为行为证据。已有行为覆盖的场景不重复添加测试。完整检查仍可在本地运行 `./gradlew :app:testDebugUnitTest :app:lintDebug`。

   采集器改动在 `tools/sleepy-collector` 运行 `go test -p 1 -parallel 1 ./...`。默认测试不下载浏览器、不访问线上更新服务。需要验证真实浏览器采集时，运行 `SLEEPY_CFT_E2E=1 go test -p 1 -parallel 1 ./...`，可能下载约 180 MB 的 Chrome；CI 会启用这组集成测试。

4. PR 描述写清动机和行为变化；关联 issue 用 `ref #N`（不用 `Fixes #N`，由维护者合并后统一关闭）。
5. **合并走 PR + squash**(不要 merge / rebase 进 main)。main 受 ruleset 保护：禁直推、禁非 fast-forward、必需 CI 全绿（commit-lint / collector-test / android-unit-test / android-assemble）。PR 里的**每条 commit message** 都要符合上面的 `<type>(<scope>): <subject>` 格式——commit-lint job 逐条校验。
6. 贡献者的 PR 分支推到 `origin` 不需要额外批准；**合入 main 由维护者 squash 合并**。
7. 版本号 / Release 由维护者打 `v*.*.*` tag 触发（`scripts/bump-version.sh`），不需要在 PR 里手改 `build.gradle.kts`——版本构建时从 tag 派生，见 [VERSIONING.md](VERSIONING.md)。

## 云端算力（不想本地编译也能干活）

本地环境跑不动的活都可以交给 GitHub Actions（public 仓库免费）：**云端打任意架构 debug APK**、**KVM 模拟器 instrumentation 测试**、**依赖自动升级 PR**、**main 每日体检**。贡献者提交 PR 后若要 self-check 产物，直接手动触发对应 workflow 即可，无需申请任何权限。命令速查与边界说明见 [docs/ci-automation.md](docs/ci-automation.md)。

## 教务适配的特殊要求

新增/修改学校适配不是普通代码提交，额外要求：

新增学校必须同时补齐教务入口和城市推荐数据，字段模板、官网核查要求与验证命令见 [新增学校与城市推荐数据规范](docs/adding-school-city.md)。城市表的键必须与目录名称完全一致；不能按校名中的地名猜城市。

1. **调研归档**：解析规则要能对上真实页面。你的采集包（`sleepy-adapt.zip`）就是最好的依据；提交时说明页面上哪个元素对应哪条解析规则。
2. **致谢**：参考他人维护的教务或课表项目时，在 PR 中列出来源，维护者会更新来源清单与官网开源声明。应用内「关于 → 开源声明」打开官网页面。
3. **测试**：每所学校带 fixture 测试；解析规则改动必须先有失败的测试再修（红→绿）。

## Commit 身份

- 贡献者用本人邮箱，遵守上面的 commit 格式。
- commit 尾注不要加 AI 署名（如 `Co-Authored-By: ...`），保持历史干净。
