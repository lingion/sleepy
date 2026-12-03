# Protocol Matrix — 平顶山学院 (PDSU) kingo_new `#kbDiv`

| 维度 | 上游 `OpenWakeUp` (`KingoNewParser.kt`) | 修复前 Sleepy (`parseKingoSuperHtml`) | 实际课表形态 (PDSU 教师教学安排) | 修复后行为 |
|---|---|---|---|---|
| 单格多门课程 | `substringBefore('(')` / `substringBeforeLast(')')`，假定一格仅一课 | `substringBeforeLast('(')` / `substringAfterLast('(')`，保留最后一课、前序课程串入 `name` | 同格纵向堆叠 2–3 门课程，每条格式为 `课程名(周次 地点)` | 按 `<br>`/`<hr>`/`<div>`/`<p>` 换行及 `(.+?)[(（](\d[^()（）]*)[)）](?!\s*[(（]\d)` 逐条提取，同时保留 `高等数学(下)`、`大学英语(2)` |
| 逗号分段周次 + 尾标单双周 | `parseTypedWeeks` 明确逐段合并单双周，避免只给末段生效 | `emit()` 先 `split(',')`，仅末段继承 `单`/`双`，前段 `3-4,8-11` 误作每周 (`type=0`) | `3-4,8-11,13-18双周`、`3-4,8-11,13-18单周`、`3-4,7,9-10,12-18单周` | 若整串仅末尾存在单个 `单`/`双` 标记，传播至全部逗号分段并过滤无有效周次的空段 |
| `tbody` 表头行 | 直接按 `body.select("tr")` 索引 + 1 | 直接按 `body.select("tr")` 索引 + 1 | 若表头位于 `<tbody>` 首行，会导致节次整体下移 | 跳过含 `<th>` 或 `"星期一"` 的表头行后再映射节次 |
| 帧锚点 | — | `FrameTraversalTree.ANCHORS` 缺少 `"kbDiv"` | `#kbDiv` 容器 | 将 `"kbDiv"` 纳入 `ANCHORS` |
