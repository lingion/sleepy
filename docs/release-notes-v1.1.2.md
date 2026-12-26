# Sleepy v1.1.2

Timetable grid cards and the period column gained fine-grained text controls, the import flow recovered several features a recent rewrite had dropped, a large batch of UI styling was unified across the app, and the debug console was hardened.

## What's New

### Adjustable grid card text and period column

Settings → Schedule Display → Grid now has a "Card Text" page with a live preview: course name and room/teacher each get their own font size, max line count, and vertical/horizontal position (stored as a 0–1 ratio of the card's remaining space, so it survives any card-size change). The period column on the left also gained its own font-size and column-width sliders (70%–150%, one-tap reset to default); width and font size are solved together so the column widens as text grows and shrinks text before truncating time labels when space is tight. All eight new preferences migrate with preference backups, and the settings preview now renders from the exact same sizing logic as the real grid, so what you see while adjusting matches what you get (PR #576).

## Improvements and Fixes

- **Import flow regressions from the recent rewrite were restored:** overwriting the current schedule from an imported file, appending an externally-opened file to the current schedule, and the warning when a day would stack more than two overlapping courses are all back, each re-verified against the current import pipeline (PR #571). The import-draft "resume or discard" entry is back on the add-schedule page's top-right icon, where it was before the rewrite moved it onto the schedule-management page (PR #568, #575).
- **Import drafts are more reliable:** a draft with an incomplete period row (missing a start or end time) no longer fails to decode entirely; the draft now remembers which schedule it targets instead of always creating a new one; it's deleted immediately after a successful write instead of lingering and risking a duplicate import; and exiting after courses have been parsed now offers to keep the draft (PR #568).
- **Timetable backup and restore is more robust:** a crash restoring preferences written by iOS (`ClassCastException` from a width mismatch) is fixed; restoring is now wrapped in a single transaction with orphaned course rows filtered out; merge-restore remaps widget and current-schedule preferences to the new schedule IDs instead of leaving them pointing at the wrong or a deleted schedule; and the day's today-widget-appearance and wide-week-grid settings are now included in backups (PR #565, #566).
- **Deleting or editing a schedule's undo history is more durable:** undoing a schedule deletion now restores its holiday-swap mappings too; a delete with no matching target no longer leaves a no-op step on the undo stack; a failed undo or redo no longer silently drops that step; and each write's read, undo-snapshot, and database commit now happen inside one transaction instead of being vulnerable to concurrent writes (PR #566).
- **Export/import round-tripping is more accurate** for ICS calendar files (correct odd/even-week events, period times, and field order), JSON and table/text imports (remarks, alias, and color mode are preserved; out-of-range rows are now rejected instead of silently stored), and a pre-class period that used to vanish on a round trip through the app's own format (PR #566).
- **A large pass unified UI styling app-wide:** dialog action buttons, pill and rounded-corner shapes, glass card corners, the subpage top bar, bottom-sheet titles, and radio/checkbox controls now all go through shared components instead of each screen implementing its own; in-page feedback now uses an inline banner instead of a toast that doesn't follow the theme; the course-edit save button is pinned to the bottom instead of requiring a scroll; and several hardcoded Chinese strings in import, locale, and widget-naming screens now follow the app's language setting (PR #566, #569).
- **General UI cleanup:** extra whitespace, line spacing, and inconsistent padding were cleaned up across the reminders page and others, for both the classic and Liquid Glass styles (PR #574); the Today widget's course-name text reverted to 11sp so it no longer crowds the card edge, a regression from an earlier appearance-settings change (PR #572).
- **The in-app debug console was hardened:** turning debug mode off now actually resets the virtual clock, mock-response rules, and directory overrides instead of leaving them active; requests are now size-limited and rejected if they look like they came from a browser; failed unlock/enable attempts return a proper error instead of a fake success; the About-page debug panel can show and copy the current token; and a reset no longer wipes a user's saved schedules by name-keyword matching — it now requires an explicit confirmation and only ever touches its own internal tables (PR #567).
- **The clock debug interface no longer reads system time twice per request**, which could return a response off by a millisecond across a boundary (PR #577).
- README rewritten in English and Chinese with freshly captured cloud screenshots replacing every old image (PR #570); the screenshot pipeline is now PR-label-triggered and automatically retaken before each release (PR #573).

## Known Limitations

- `CourseEditScreenFlowTest`'s `filledCardsAndPickedColorAreCarriedIntoExistingCourse` case has intermittently timed out on CI (most recently on the #574 run). PR #566 and #576 each made changes to the scroll-into-view sequencing that are plausible fixes, and PR #577 added failure diagnostics, but as of this release the exact cause hasn't been confirmed fixed — it passed cleanly in this release's own test run, but watch for a recurrence.
- PR #566 and #567 are very large squashed changes (116 and 35 sub-commits respectively) spanning dozens of files each. Beyond the full automated test suite, lint, and the attribution contract, these were not all individually re-verified by hand for this release.
- The rewritten README's screenshots and the new grid card-text settings preview have not been checked across different screen densities or tablet layouts.

## Verification

- Mainline baseline for this release covers v1.1.1 (`ed537d77e`) through PR #565, #566, #567, #568, #569, #570, #571, #572, #573, #574, #575, #576, and #577.
- Local pre-tag verification on the merge candidate: `./gradlew :app:testDebugUnitTest :app:lintDebug` (1835 tests, 0 failures, 0 errors; lint 0 errors / 395 warnings, within the project's accepted baseline), `scripts/test_attributions.py` (6/6 passed), and `./gradlew :app:assembleRelease` all succeeded.
- The tag-triggered Release workflow reruns unit tests, builds production-signed APKs, verifies their signing certificates against the release keystore, and attaches `sha256sums.txt`.
- Release version: `versionName 1.1.2`, `versionCode 10102`, derived from tag `v1.1.2`.
- APK SHA-256 values are listed in `sha256sums.txt` attached to this release (the pre-tag local build above used placeholder version 1.1.1 and is not the shipped artifact).
- All 13 pull requests in this release were authored by the maintainer (@lingion); no external contributors this round.

---

# Sleepy v1.1.2

课表网格卡片和左侧节次栏新增了细粒度的文字控制，导入流程恢复了此前重写时漏掉的几项功能，全仓做了一轮界面样式统一，调试控制台也做了加固。

## 新增功能

### 网格卡片文字与节次栏可调

设置 → 课表显示 → 网格现在有一个「卡片文字」页面，带实时预览：课程名和教室/教师各自有独立的字号、最多行数和上下/左右位置（存成卡片剩余空间的 0 到 1 比例，卡片大小变化也不会失效）。左侧节次栏同样新增了自己的字号和栏宽滑杆（70% 到 150%，一键恢复默认）；宽度和字号联动求解，文字变长时栏会变宽，空间不够时先缩字再避免时间被截断。新增的八项偏好随偏好备份迁移，设置页预览现在和真实网格用同一套尺寸逻辑，调整时看到的就是最终效果（PR #576）。

## 改进与修复

- **恢复了导入流程在上次重写中丢失的几项功能：** 从文件导入时覆盖当前课表、把外部打开的文件追加到当前课表、以及某天课程叠加超过两层时的提示，三项都已恢复并对照当前导入流程重新核实（PR #571）。导入草稿「继续或放弃」的入口回到了添加课表页右上角的图标——重写时它曾被挪到课表管理页（PR #568、#575）。
- **导入草稿更可靠：** 草稿里某一节只填了开始或结束时间时不再整份解码失败；草稿现在会记住自己原本要写入的课表，而不是总新建一张；写入成功后立即删除草稿，不再滞留导致重复导入的风险；抓到课程后退出会询问是否保留草稿（PR #568）。
- **课表备份与恢复更稳：** 修复了恢复 iOS 写入的偏好时的崩溃（宽度不一致导致的 `ClassCastException`）；恢复现在整个放进一个事务，并过滤掉孤儿课程行；合并恢复会把小组件和当前课表偏好重新映射到新的课表编号，不再指向错误或已删除的课表；今日小组件外观和宽版周视图设置现在也包含在备份里（PR #565、#566）。
- **删除或编辑课表的撤回历史更耐用：** 撤回删除课表时会一并恢复调休映射；目标不存在的删除不再在撤回栈上留一条空操作；撤回或重做失败时不再悄悄丢掉那一步；每次写入的读取、撤回快照与落库现在放进同一个事务，不再受并发写入影响（PR #566）。
- **导入导出的格式往返更准确：** ICS 日历文件（单双周事件、节次时间、字段顺序都已修正）、JSON 与表格/文本导入（备注、别名和颜色模式得以保留；越界的行现在会被拒绝而不是悄悄存入）、以及此前在本应用自己格式里往返会消失的课前时段（PR #566）。
- **一轮大范围改动统一了全仓的界面样式：** 弹窗动作按钮、胶囊与圆角形状、玻璃卡片圆角、二级页面顶栏、底部弹层标题、单选与复选控件现在都走共享组件，不再各页各写一套；页面内反馈改用跟随主题的提示条，不再用不跟随主题的系统吐司；课程编辑页的保存按钮固定在底部，不用滑到底才能按；导入、多语言与小组件命名页面里的若干中文硬编码文案也改成跟随应用语言（PR #566、#569）。
- **界面细节清理：** 清理了提醒页等多个页面里多余的空白、行距和不一致的内边距，经典和液态玻璃两种风格都包括（PR #574）；今日小组件的课名字号改回 11sp，不再贴住卡片边缘——这是此前外观设置改动带来的一处回归（PR #572）。
- **应用内调试控制台做了加固：** 关闭调试模式现在会真正复位虚拟时钟、模拟响应规则和目录覆盖，而不是让它们继续生效；请求现在有大小限制，看起来像是浏览器发来的请求会被拒绝；解锁或开启失败时返回正确的错误而不是假装成功；关于页的调试面板可以查看并复制当前令牌；重置不会再按名称关键词误删用户自己的课表——现在需要显式确认，且只会动到控制台自己的内部表（PR #567）。
- **时钟调试接口不再每次请求读两次系统时间**，此前这可能导致跨毫秒边界时返回的时间相差一毫秒（PR #577）。
- README 中英文全文重写，全部配图换成云端重新拍摄的截图（PR #570）；截图流水线现在支持按 PR 标签触发，并会在每次发版前自动重拍（PR #573）。

## 已知限制

- `CourseEditScreenFlowTest` 的 `filledCardsAndPickedColorAreCarriedIntoExistingCourse` 用例在 CI 上偶发超时（最近一次是 #574 那次构建）。PR #566 和 #576 都对滚动定位的时序做了看起来合理的修正，#577 又补充了失败诊断，但截至本次发版，具体原因并未被确认修复——本次发版自己跑的测试里这个用例干净通过，但仍需留意是否复发。
- PR #566 和 #567 都是体量很大的压缩提交（分别压缩了 116 条和 35 条子提交），各自涉及几十个文件。除了完整的自动化测试套件、lint 和致谢契约检查之外，本次发版没有对其中每一处改动逐一人工复核。
- 重写后 README 的截图和网格卡片文字设置的新预览，尚未在不同屏幕密度或平板布局下验收。

## 验证

- 本次主线基线范围为 v1.1.1（`ed537d77e`）至 PR #565、#566、#567、#568、#569、#570、#571、#572、#573、#574、#575、#576 以及 #577。
- 本地打标签前对合入候选的验证：`./gradlew :app:testDebugUnitTest :app:lintDebug`（1835 项测试、0 失败、0 错误；lint 0 错误 / 395 条警告，在项目既有基线之内）、`scripts/test_attributions.py`（6/6 通过）、`./gradlew :app:assembleRelease` 均成功。
- 标签触发的 Release 工作流会重新运行单元测试、构建正式签名 APK、核对 APK 签名证书与发布密钥，并附带 `sha256sums.txt`。
- 版本号：`versionName 1.1.2`，`versionCode 10102`，由标签 `v1.1.2` 派生。
- 各 APK 的 SHA-256 写在随本版本附带的 `sha256sums.txt` 中（上面本地打标签前的构建用的是占位版本号 1.1.1，不是最终发布产物）。
- 本次发版全部 13 个 PR 均由维护者本人（@lingion）提交，本轮没有外部贡献者。
