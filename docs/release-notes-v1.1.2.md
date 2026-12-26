# Sleepy v1.1.2

Timetable grid cards and the period column gained fine-grained text controls, the import flow recovered several features a recent rewrite had dropped, a large batch of UI styling was unified across the app, and the debug console was hardened.

## What's New

### Adjustable grid card text and period column

Settings → Schedule Display → Grid now has a "Card Text" page with a live preview: course name and room/teacher each get their own font size, max line count, and vertical/horizontal position (stored as a 0–1 ratio of the card's remaining space, so it survives any card-size change). The period column on the left also gained its own font-size and column-width sliders (70%–150%, one-tap reset to default); width and font size are solved together so the column widens as text grows and shrinks text before truncating time labels when space is tight. All eight new preferences migrate with preference backups, and the settings preview now renders from the exact same sizing logic as the real grid, so what you see while adjusting matches what you get (PR #576).

## Improvements and Fixes

- **Import flow regressions from the recent rewrite were restored:** overwriting the current schedule from an imported file, appending an externally-opened file to the current schedule, and the warning when a day would stack more than two overlapping courses are all back, each re-verified against the current import pipeline (PR #571). The import-draft "resume or discard" entry is back on the add-schedule page's top-right icon, where it was before the rewrite moved it onto the schedule-management page (PR #568, #575).
- **Import drafts are more reliable:** a draft with an incomplete period row (missing a start or end time) no longer fails to decode entirely; the draft now remembers which schedule it targets instead of always creating a new one, and a merge-restore also updates a paused draft's target schedule ID if that schedule's ID changed (PR #568); it's deleted immediately after a successful write instead of lingering and risking a duplicate import; and exiting after courses have been parsed now offers to keep the draft (PR #568).
- **Restoring a backup from iOS no longer crashes** when an integer preference such as the pre-class reminder minutes or undo depth has the wrong type or is out of range — that setting is now skipped instead (PR #565).
- **Restoring a backup is more robust:** a restore first decodes the backup's database and preference data, then restores the database inside a single transaction, with preferences written file by file after that transaction commits; overwrite-restore now skips courses missing their owning schedule and reports how many courses it actually restored, matching what merge-restore already did; and merge-restore remaps widget and current-schedule preferences to the new schedule IDs — preferring a choice already made on this device, carrying holiday-swap mappings along with the remapped schedule, and skipping any reference it can't resolve (PR #566).
- **Backups cover more settings and report more clearly:** Android's own backup and device-transfer now also include today-widget appearance and wide-week-grid settings (custom themes were already included); a restore now tells you specifically when you picked the wrong file, the backup is from a newer app version, or the file is corrupted, and lists any modules it couldn't recognize after a successful restore (PR #566).
- **Deleting the default schedule now hands off cleanly:** the most recently created of the remaining schedules becomes the new default; deleting the current schedule switches to the default, and undo/redo restore the right selection and holiday-swap mappings too (PR #566).
- **Seasonal period schedules are preserved:** updating courses from your school keeps the shared period schedule's base times; adding or editing a pre- or post-class period only rewrites the period that changed, and a pre-class period now also works together with seasonal schedules (PR #566).
- **Course counts are consistent:** import previews, school-sync setup, schedule editing, and export all count courses by name, merging multiple sessions of the same course; a course with some sessions in conflict and others not can count toward both (PR #566).
- **Deleting or editing a schedule's undo history is more durable:** undoing a schedule deletion now restores its holiday-swap mappings too; deleting a nonexistent course, an empty course group, or a nonexistent course group no longer leaves a no-op step on the undo stack (deleting a schedule itself still takes its snapshot first); a failed undo or redo no longer silently drops that step; and when editing a schedule, its courses, or its period schedule, the database write and its undo snapshot now happen inside the same transaction (switching the default schedule and other operations keep their own path, and the undo manager keeps separate in-memory state) (PR #566).
- **File import handles more encodings and sizes:** the file picker and Open-with now share the same reader, supporting UTF-8, BOM UTF-16, and GBK-compatible Chinese CSV files, with a 5 MB limit and a clear message for an oversized, empty, or unreadable file (PR #566).
- **Export/import round-tripping is more accurate** for ICS calendar files — re-importing now restores odd/even-week events, generates a specified week's events from its actual date, looks up times by period number, and no longer misaligns the teacher name and custom times when the room is left blank (odd/even-week export itself already worked before this release) — WakeUp-compatible JSON and share text (remarks, alias, and color mode are preserved; a weekday outside 1–7, a duration under one period, or a non-positive period number with no valid basis is now rejected instead of silently stored), and CSV/HTML table imports (more Chinese weekday spellings are recognized, and rows that can't be parsed are reported) (PR #566).
- **Native-format sharing and export are more reliable:** the native-format share option now actually produces a `.sleepy` file; export and sharing for a schedule bound to its own period schedule use whichever period schedule is in effect that day; a link that's too large now suggests sharing a file instead; and invalid filename characters are replaced and incomplete downloads are cleaned up after a failed save (PR #566).
- **The native file format round-trips more completely:** a period 0 or a negative period with an explicit time now keeps its course and pre-class attributes; an undeclared period 0 is treated as period 1 with a warning; and a round trip no longer breaks lines on carriage returns or silently drops a repeated schedule header (PR #566).
- **Writing to the system calendar keeps a file-imported course's custom start/end time** instead of falling back to the period default (PR #567).
- **A large pass unified UI styling app-wide:** dialog action buttons, pill and rounded-corner shapes, glass card corners, the subpage top bar, bottom-sheet titles, and radio/checkbox controls now all go through shared components instead of each screen implementing its own; in-page feedback now uses an inline banner instead of a toast that doesn't follow the theme; the course-edit save button is pinned to the bottom instead of requiring a scroll; and several hardcoded Chinese strings in import, locale, and widget-naming screens now follow the app's language setting (PR #566, #569).
- **General UI cleanup:** extra whitespace, line spacing, and inconsistent padding were cleaned up across the reminders page and others, for both the classic and Liquid Glass styles (PR #574); the Today widget's course-name text reverted to 11sp so it no longer crowds the card edge, a regression from an earlier appearance-settings change (PR #572).
- **The in-app debug console was hardened:** turning debug mode off now actually resets the virtual clock, mock-response rules, and directory overrides instead of leaving them active; requests are now size-limited and rejected if they look like they came from a browser; failed unlock/enable attempts return a proper error instead of a fake success; the About-page debug panel can show and copy the current token; and a reset no longer wipes a user's saved schedules by name-keyword matching — it now requires an explicit confirmation and only ever touches its own internal tables (PR #567).
- **The clock debug interface no longer reads system time twice per request**, which could return a response off by a millisecond across a boundary (PR #577).
- README rewritten in English and Chinese with freshly captured cloud screenshots replacing every old image (PR #570); the screenshot pipeline is now PR-label-triggered and automatically retaken before each release (PR #573).

### Reminders, holidays, and widget data

- Overlapping pre-class reminders for different courses at the same time can now show separately: with the fluid-cloud (Dynamic Island–style) reminder, other schedules that also have reminders on fall back to a normal banner (PR #566).
- Changing the system time or time zone now correctly reschedules course reminders, auto-DND, and widget refreshes; alarms are computed in the app's schedule time zone (currently `Asia/Shanghai`), and the daily digest reschedules the next reminder after it fires (PR #566).
- The wide today and two-day widgets now also refresh when a class ends, and home-screen widgets gained a scheduled refresh across midnight; a database read failure keeps the widget's last content instead of blanking it, and removing a widget cleans up its saved instance settings (PR #566).
- A failed automatic holiday-calendar fetch now backs off for five minutes before retrying for that year; manual refresh is unaffected (PR #566).

## Known Limitations

- `CourseEditScreenFlowTest`'s `filledCardsAndPickedColorAreCarriedIntoExistingCourse` case has intermittently timed out on CI (most recently on the #574 run). PR #566 and #576 each made changes to the scroll-into-view sequencing that are plausible fixes, and PR #577 added failure diagnostics, but as of this release the exact cause hasn't been confirmed fixed — it passed cleanly in this release's own test run, but watch for a recurrence.
- PR #566 and #567 are very large squashed changes (116 and 35 sub-commits respectively) spanning dozens of files each. Beyond the full automated test suite, lint, and the attribution contract, these were not all individually re-verified by hand for this release.
- The rewritten README's screenshots and the new grid card-text settings preview have not been checked across different screen densities or tablet layouts.

## Verification

- Mainline baseline for this release covers v1.1.1 (`02519867a`) through PR #565, #566, #567, #568, #569, #570, #571, #572, #573, #574, #575, #576, and #577.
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
- **导入草稿更可靠：** 草稿里某一节只填了开始或结束时间时不再整份解码失败；草稿现在会记住自己原本要写入的课表，而不是总新建一张，合并恢复时若该课表编号发生变化，暂存的草稿也会同步更新目标编号（PR #568）；写入成功后立即删除草稿，不再滞留导致重复导入的风险；抓到课程后退出会询问是否保留草稿（PR #568）。
- **恢复 iOS 备份不再崩溃：** 课前提醒分钟数、撤销深度等整数设置若类型不对或超出范围，现在会直接跳过该设置，而不是导致崩溃（PR #565）。
- **课表备份与恢复更稳：** 恢复时先解析备份中的数据库和偏好数据，再把数据库恢复放进同一个事务；偏好则在该事务提交后逐文件写入。覆盖恢复现在会跳过缺少所属课表的课程，并按实际恢复的课程数给出提示，这与合并恢复原有的做法一致；合并恢复会把小组件和当前课表偏好重新映射到新的课表编号——优先沿用本机已有的选择，调休映射随课表一起迁移，无法对应的引用则直接跳过（PR #566）。
- **备份覆盖的设置更多，提示也更明确：** Android 系统备份与换机迁移现在也包含今日小组件外观和宽版周视图设置（自定义主题此前已经包含）；恢复时会具体提示选错文件、备份版本过新或文件损坏，恢复成功后还会列出无法识别的模块（PR #566）。
- **删除默认课表后的交接更顺畅：** 剩余课表中最新创建的一张会成为新的默认课表；删除当前课表时会切到默认表，撤销和重做也会一并恢复正确的选中状态和调休映射（PR #566）。
- **季节作息得到保留：** 从教务更新课程时会保留共享作息表的基准时间；新增或修改课前、课后时段时只写回改过的那一节，课前时段现在也能和季节作息共同生效（PR #566）。
- **课程门数统计更一致：** 导入预览、教务配置、课表编辑和导出现在都按课程名统计，同一门课的多个上课时段会合并计数；部分时段冲突、部分不冲突的课程可以同时计入两边（PR #566）。
- **删除或编辑课表的撤回历史更耐用：** 撤回删除课表时会一并恢复调休映射；删除不存在的课程、空课程组或不存在的课程组不再在撤回栈上留一条空操作（删除课表本身仍会先拍快照）；撤回或重做失败时不再悄悄丢掉那一步；修改课表、课程或作息时，相关的数据库写入与撤销快照现在放进同一个事务（切换默认课表等操作走的是另一条路径，撤销管理器也保留独立的内存状态）（PR #566）。
- **文件导入支持更多编码和大小：** 文件选择器与「用其他应用打开」现在共用同一套读取逻辑，支持带 BOM 的 UTF-8、UTF-16，兼容 GBK 的中文 CSV 文件；上限为 5 MB，文件过大、为空或读取失败都有明确提示（PR #566）。
- **导入导出的格式往返更准确：** ICS 日历文件方面，重新导入现在能恢复单双周事件、按实际日期生成指定周次的事件、按节号查时间；教室留空时教师和自定义时间也不再错位（单双周导出本身在本版之前就已支持）；WakeUp 兼容 JSON 与分享文本方面，备注、别名和颜色模式得以保留，星期超出 1 至 7、持续节数小于 1、或缺少有效依据的非正节号现在会被拒绝而不是悄悄存入；CSV、HTML 表格导入方面，能识别更多星期写法，解析不了的行会被报告（PR #566）。
- **原生格式的分享与导出更可靠：** 分享菜单里的原生格式选项现在真的会生成 `.sleepy` 文件；绑定了独立作息表的课表在导出和分享时统一使用当天实际生效的作息；链接容量超限时会提示改用文件分享；课表名中的非法文件名字符会被替换，保存失败时还会清理下载目录中的待定文件（PR #566）。
- **原生文件格式的往返更完整：** 文件声明了具体时间的第 0 节或负数节次现在能保留课程和课前时段属性；未声明的第 0 节按第 1 节处理并提醒；往返时不再因回车符而断行，也不再静默忽略重复出现的课表表头（PR #566）。
- **写入系统日历时会保留文件导入课程的自定义起止时间**，不再回退成该节次的默认时间（PR #567）。
- **一轮大范围改动统一了全仓的界面样式：** 弹窗动作按钮、胶囊与圆角形状、玻璃卡片圆角、二级页面顶栏、底部弹层标题、单选与复选控件现在都走共享组件，不再各页各写一套；页面内反馈改用跟随主题的提示条，不再用不跟随主题的系统吐司；课程编辑页的保存按钮固定在底部，不用滑到底才能按；导入、多语言与小组件命名页面里的若干中文硬编码文案也改成跟随应用语言（PR #566、#569）。
- **界面细节清理：** 清理了提醒页等多个页面里多余的空白、行距和不一致的内边距，经典和液态玻璃两种风格都包括（PR #574）；今日小组件的课名字号改回 11sp，不再贴住卡片边缘——这是此前外观设置改动带来的一处回归（PR #572）。
- **应用内调试控制台做了加固：** 关闭调试模式现在会真正复位虚拟时钟、模拟响应规则和目录覆盖，而不是让它们继续生效；请求现在有大小限制，看起来像是浏览器发来的请求会被拒绝；解锁或开启失败时返回正确的错误而不是假装成功；关于页的调试面板可以查看并复制当前令牌；重置不会再按名称关键词误删用户自己的课表——现在需要显式确认，且只会动到控制台自己的内部表（PR #567）。
- **时钟调试接口不再每次请求读两次系统时间**，此前这可能导致跨毫秒边界时返回的时间相差一毫秒（PR #577）。
- README 中英文全文重写，全部配图换成云端重新拍摄的截图（PR #570）；截图流水线现在支持按 PR 标签触发，并会在每次发版前自动重拍（PR #573）。

### 提醒、节假日与小组件数据

- 同一时段多门课程的课前提醒现在可以分开显示：使用流体云提醒时，其他同样开启了提醒的课表会改用普通横幅提醒（PR #566）。
- 更改系统时间或时区后，课程提醒、自动勿扰和小组件刷新现在都能正确重新安排；闹钟统一按应用课表所用的时区（目前为 `Asia/Shanghai`）换算，每日摘要触发后也会重新安排下一次提醒（PR #566）。
- 宽版今日、双日小组件现在也会在课程结束时刷新，桌面小组件新增了跨日的刷新安排；数据库读取失败时会保留小组件原有内容而不是清空，删除小组件时也会清理对应的实例设置（PR #566）。
- 节假日数据自动拉取失败后，同一年份会暂停重试五分钟；手动刷新不受影响（PR #566）。

## 已知限制

- `CourseEditScreenFlowTest` 的 `filledCardsAndPickedColorAreCarriedIntoExistingCourse` 用例在 CI 上偶发超时（最近一次是 #574 那次构建）。PR #566 和 #576 都对滚动定位的时序做了看起来合理的修正，#577 又补充了失败诊断，但截至本次发版，具体原因并未被确认修复——本次发版自己跑的测试里这个用例干净通过，但仍需留意是否复发。
- PR #566 和 #567 都是体量很大的压缩提交（分别压缩了 116 条和 35 条子提交），各自涉及几十个文件。除了完整的自动化测试套件、lint 和致谢契约检查之外，本次发版没有对其中每一处改动逐一人工复核。
- 重写后 README 的截图和网格卡片文字设置的新预览，尚未在不同屏幕密度或平板布局下验收。

## 验证

- 本次主线基线范围为 v1.1.1（`02519867a`）至 PR #565、#566、#567、#568、#569、#570、#571、#572、#573、#574、#575、#576 以及 #577。
- 本地打标签前对合入候选的验证：`./gradlew :app:testDebugUnitTest :app:lintDebug`（1835 项测试、0 失败、0 错误；lint 0 错误 / 395 条警告，在项目既有基线之内）、`scripts/test_attributions.py`（6/6 通过）、`./gradlew :app:assembleRelease` 均成功。
- 标签触发的 Release 工作流会重新运行单元测试、构建正式签名 APK、核对 APK 签名证书与发布密钥，并附带 `sha256sums.txt`。
- 版本号：`versionName 1.1.2`，`versionCode 10102`，由标签 `v1.1.2` 派生。
- 各 APK 的 SHA-256 写在随本版本附带的 `sha256sums.txt` 中（上面本地打标签前的构建用的是占位版本号 1.1.1，不是最终发布产物）。
- 本次发版全部 13 个 PR 均由维护者本人（@lingion）提交，本轮没有外部贡献者。
