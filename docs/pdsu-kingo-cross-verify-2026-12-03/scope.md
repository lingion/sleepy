# Scope — 平顶山学院 (PDSU) kingo_new 教务适配修复

- **学校全称**: 平顶山学院 (Pingdingshan University, `PDSU`)
- **目录标识**: `moe:4141010919`
- **教务入口**: `http://jiaowu.pdsu.edu.cn/cas/login.action`
- **协议类型**: `kingo_new` (新青果 / 金智教务)
- **任务类型**: 既有协议 bug 修复 (`JwKingoParser` / `WakeUpCompat.parseKingoSuperHtml` `#kbDiv` 链与周次单双周尾标传播)
- **任务来源**: 生产反馈平顶山学院教师课表（青果教学安排网格）通过 `kingo_new` 导入时出现严重漏课与字段错乱（实际课表含多节同格堆叠课程及逗号分段周次+尾标单双周，导入仅识别出 9 条记录）。
- **涉及代码**:
  - `app/src/main/java/com/lingion/sleepy/data/jw/JwWakeUpCompatParsers.kt` (`WakeUpCompat.parseKingoSuperHtml` 的 `emit` 与 `chain3 #kbDiv`)
  - `app/src/main/java/com/lingion/sleepy/ui/screen/imports/JwWebViewFrameCapture.kt` (`FrameTraversalTree.ANCHORS`)
  - `app/src/test/java/com/lingion/sleepy/data/jw/JwKingoTeachingArrangementTest.kt`
