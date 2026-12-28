# VERSIONING (公开)

本项目版本号遵循 [Semantic Versioning 2.0.0](https://semver.org/spec/v2.0.0.html)。

格式:`MAJOR.MINOR.PATCH[-prerelease]`,对应 git tag 前缀 `v`(如 `v1.2.3`、`v1.2.3-rc.1`)。

## 何时递增

- **MAJOR**(不兼容的 API/数据变更):用户数据/课程表导入格式破坏性变化、迁移数据库结构需要用户主动操作、移除已发布功能。
- **MINOR**(向后兼容的功能新增):新增教务协议/学校、新增用户可见功能、新增小组件变体、新增主题。
- **PATCH**(向后兼容的缺陷修复):bug 修复、性能提升、UI 微调、文档。

预发布标签(`-rc.N`、`-beta.N`)用于灰度发布,优先推给测试用户。

## 构建时如何确定版本

[应用构建脚本](app/build.gradle.kts)中的 `versionFromGit()` 会比较两个候选版本。无需手改 `versionName` 或 `versionCode`。

| 来源 | 取值方式 |
|---|---|
| Git 标签 | `git describe --tags --match 'v*.*.*' --abbrev=0` 找到的最近可达标签。去掉开头的 `v`，保留预发布后缀。 |
| 发布说明 | 扫描 `docs/release-notes-v*.md` 文件名，取最大的三段数字版本。这里不保留预发布后缀。 |

每个候选的 `versionCode` 都按 `MAJOR × 10000 + MINOR × 100 + PATCH` 计算。构建采用版本码较大的候选，相同时保留 Git 标签。只有一个候选时直接使用它。两者都缺失时回退到 `0.0.0` 和 `1`，不应分发该构建。

例如，最近标签为 `v1.1.1` 时，加入 `docs/release-notes-v1.1.2.md` 就能在打标签前构建 `1.1.2`（`10102`）。预发布后缀不参与计算，`v1.1.2-rc.1` 和 `v1.1.2` 的版本码相同。

普通 Debug 包在版本名后加 `-debug`。截图构建使用 `-Psleepy.screenshots=true` 省略该后缀，应用 ID 仍为 `com.lingion.sleepy.debug`。

## 支持策略

项目以当前主版本的最新次版本为主要维护对象，不承诺长期支持（LTS）。安全修复范围以 [SECURITY.md](SECURITY.md) 为准。

## 发布流程

维护者先提交与目标标签同名的双语说明，例如 `docs/release-notes-v1.1.2.md`。[版本脚本](scripts/bump-version.sh)检查说明文件、工作区和已有标签，再在本地创建附注标签。推送标签后，[Release 工作流](.github/workflows/release.yml)会核对说明文件、APK 版本和签名。若仓库里已有更高版本的说明，构建版本可能高于本次标签，校验会失败。

贡献流程见 [CONTRIBUTING.md](CONTRIBUTING.md)，截图和发布产物见 [CI 自动化](docs/ci-automation.md)。

## 出处

SemVer 与本文档结构参考:

- [Semantic Versioning 2.0.0](https://semver.org/spec/v2.0.0.html)
- [Keep a Changelog 1.1.0](https://keepachangelog.com/en/1.1.0/)
- [GitHub flow + branch protection](https://docs.github.com/en/get-started/using-github/github-flow)
- [Trunk Based Development](https://trunkbaseddevelopment.com/)
