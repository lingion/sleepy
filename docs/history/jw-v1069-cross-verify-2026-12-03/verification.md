# v1.0.69 教务跨仓核验结果

## Gate status

Step 1 scope：完成。

Step 2 GitHub 多源检索：完成。12 条查询均通过 `gh api search/repositories` 执行，12 条返回 0 个仓库命中。查询和结果见 `candidates.json`。

Step 3 外部候选逐仓协议提取：无候选可派单。Sleepy 本仓代码和既有历史证据已按变更范围阅读；外部候选逐仓阅读不适用。

Step 4 协议矩阵：完成，见 `protocol-matrix.md`。

Step 5 当前代码阅读：完成，见 `current-code-state.md`。

Step 5.5 致谢清单：本轮外部候选为 0，因此没有新的教务研究仓库归属条目。Glasmio 是本版本新增运行依赖，已单独加入 `ATTRIBUTIONS.json` 与 `ACKNOWLEDGEMENTS.md`，并通过归属测试。

Step 7 fixture 与回归：完成。本轮定向 parser 测试和目录路由测试均通过。

Step 8 全测试：本轮 Release 构建已通过 app 单元测试、Liquid Glass runtime host tests、assembleRelease；主线 CI 在 `d6b13e62e` 上的 Android unit test、assemble、lint、collector、JW fetch、school catalog、release-notes consumer 和 commit lint 均通过。

Step 9 归档：完成。本目录包含 scope、candidates、findings、protocol-matrix、current-code-state、attribution-candidates 六件文件及本 verification。

## Boundary

入口探测不等于认证导入。九个新增目录条目的 URL 探测结果为 7 个 HTTP 200、2 个同校 HTTP 302；本轮没有真实账号、真实 Android WebView、真实学期选择或成功课程回传证据。Release Notes 必须保留“未验证”限制。
