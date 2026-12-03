# v1.0.69 教务协议矩阵

| 变更面 | 旧风险 | 当前选择规则 | 负对照/边界 | 证据 |
|---|---|---|---|---|
| 静态脚本标识符 | 改名、Unicode 声明、成员路径空白使 ASCII 正则失配 | 按同一对象的声明、成员路径和课程结构绑定 | 注释、字符串示例、后续菜单赋值不构成课程绑定 | #483；JwStaticScriptIdentifierRenameTest、JwLegacyScriptBindingTest |
| ECUPL 年表与作息 | 同页其他活动或表格污染来源选择 | 复用实际 TaskActivity 与 marshalTable 绑定 | 无活动绑定、混合来源和无关表格拒绝猜选 | #484；JwEcuplRenamedScriptIdentifiersTest、JwEcuplMixedSourcePeriodsTest |
| 本科 HTML 容器 | 重复、装饰或拆分表格被拼成课表 | 对候选表逐个完整解析，选择完整结构 | 冲突布局、无课程证据和嵌套边界不合并 | #485；JwUndergradHtmlContainerRenameTest |
| 学校目录 | 无 URL 的 pending 行仍进入可选目录 | 目录只保留有入口行；新增入口仍标记未验证 | URL 可达不等于账号导入成功，不标 supported | #500；schools.json、manifest.json、route test |
| 公开入口 | 入口状态不明 | 记录 HTTP 200 或同站 302 的探测结果 | 没有真实登录、学期选择和课程回传证据 | 2026-12-03 curl probes |

本轮 GitHub 外部候选检索共 12 条查询，返回 0 个仓库命中，因此没有外部协议实现可作横向证据，也没有外部候选需要 Step 3 逐仓派单或 Step 5.5 归属。
