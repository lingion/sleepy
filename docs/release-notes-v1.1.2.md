# Sleepy v1.1.2

You can adjust the text on timetable cards, resume a school import from either Add screen, and open a file from another app to create a timetable or add courses to the one on your home screen.

## What's New

### Set the text size and position on grid cards

Open **Me**, then **Timetable settings**. Under **View settings**, choose **Card text** to preview the course name and the room or teacher separately. Set each font to 70%–160% and adjust its horizontal and vertical position. Set a limit of 1–10 lines for the name and 1–6 for the second field. The defaults are 6 and 2 lines. If you hide the second field, only the name controls appear. (PR #576)

In **Period headers**, adjust the font size and column width independently from 70% to 150%, or reset both together. The preview uses the same sizing rules as the timetable. When you narrow the column, Sleepy uses the spare space before shrinking the text. Row height also limits how large the text can get. (PR #576)

### Import from Banner and Stud.IP

- **Banner** reads registered classes on the Student Detail Schedule page, including separate meetings with their own dates and times. Open that page and select the option to import the current page. The directory now lists McGill University and Saint Mary's University in Canada. (PR #579)
- **Stud.IP** uses the teaching dates and weekly timetable for the semester you select. The directory now lists Leibniz Universität Hannover and the University of Oldenburg in Germany. (PR #580)

## Improvements and Fixes

### Import and export

- Open **Import drafts** at the top right of either Add timetable or Add course to resume a school import or confirm deletion. You can keep a draft when leaving after courses load, even with a partially filled period. Resuming remembers the destination timetable, including after a backup merge. Saving the courses clears the draft. (PR #568, #575)
- When opening a file from another app, choose a new timetable or append to the one on the home screen. For text, file and timetable imports into an existing timetable, you can also replace it after reviewing the name, start date and period times. Backing up the original is on by default. (PR #571)
- Tap anywhere on a course row to select it, then confirm at the bottom of the screen. When updating from school, you can see when changes are being saved. Import dialogs show the result of exporting a diagnostic report. (PR #566)
- The preview lists dates when more than two courses overlap. Appending shows only dates newly pushed over that limit. The preview, school setup, timetable editor and export count repeated meetings of the same course name once. (PR #566, #571)
- The file picker and Open with accept up to 5 MiB of timetable text, including UTF-8, UTF-16 with a byte order mark and GBK-compatible CSV. CSV and HTML imports recognize more Chinese weekday names and report skipped rows. (PR #566)
- Sharing in Sleepy's own format creates a `.sleepy` file. It preserves explicitly timed periods before period 1 and handles line breaks in fields. A course in period 0 or earlier needs a matching time entry. Otherwise, import moves it to period 1 and shows a warning. (PR #566)
- Exports use the timetable’s active period times. Sleepy cleans up file names and removes incomplete downloads when a write fails. If a share link is too large, you can send a file instead. (PR #566)
- ICS export uses the actual dates of selected weeks and looks up times by period number. Reimport preserves odd and even weeks, teacher names and custom times even when the room is blank. WakeUp-compatible JSON retains notes, aliases and color mode. System calendar entries keep custom start and end times. (PR #566, #567)

### Backups, editing and undo

- Older iOS backups now restore integer settings such as reminder minutes and undo depth using the types Android expects. Invalid values are skipped. Android system backup and device transfer include custom themes. Sleepy's widget backup also includes Today appearance and wide week grid settings. (PR #565, #566)
- Restore distinguishes unrelated files, backups from a newer format and damaged archives. It checks the database and preferences before writing. Database changes commit together, then preferences are applied file by file. Restore skips courses whose timetable is missing, reports the restored count and identifies unrecognized modules. Merging reconnects timetable references while respecting local selections. (PR #566)
- Deleting the default timetable makes the newest remaining one the default. Deleting the selected timetable switches to the default. Undo restores the selection and holiday swaps. A failed undo or redo keeps the step available to retry. (PR #566)
- School updates preserve the shared base hours when a seasonal timetable is active. Editing a period before or after regular classes updates just that period. The course editor keeps Save at the bottom of the screen. Date pickers open on the selected date. You can tap the entire custom time row when rescheduling a class. (PR #566)

### Reminders, widgets and appearance

- Reminders use the timetable’s time zone. Simultaneous reminders can appear separately. When the current timetable uses the live notification, other enabled timetables use banners. Changing the system clock or time zone reschedules reminders, Do Not Disturb and widget updates. A failed automatic holiday refresh waits five minutes before retrying for the same year. (PR #566)
- Wide Today and Two-Day widgets refresh at the end of class. Widgets refresh across midnight, keep their last content on database read errors and clear instance settings when removed. Tapping the footer or capsule opens the widget editor. Single-column Today rows use 11 sp for course names. The week grid distinguishes an empty week from a missing timetable. Widget previews reflect the theme and the size of the widget on your home screen. (PR #566, #572)
- An empty timetable keeps its toolbar. Today and course details give long times and field labels more room. Screen readers announce the previous and next week buttons. (PR #566)
- The custom theme editor opens on its own page and asks before discarding edits. Custom colors adjust for contrast. Classic and Liquid Glass now share more consistent spacing and text styles in reminders, settings and dialogs. Import, widget and language screens follow the app language more closely. (PR #566, #569, #574)
- In About, you can view the debug console address, reveal the token and check when it expires. Turning it off asks for confirmation and resets the virtual clock, mock rules and directory overrides. The console checks request origins and includes open dialogs in screenshots. Session reset keeps import drafts by default. The clock response uses one time reading. (PR #567, #577)

## Known Limitations

The four new school entries have been checked against public pages and sample data. Student account imports are still unverified. For Banner, check the semester start date and add any classes with times marked TBA. Stud.IP requires access to the school's REST API and returns a typical week. Check alternating weeks, cancellations and holidays before saving.

## Verification

- Before publishing, GitHub Actions runs the app and Liquid Glass runtime tests, runs Android lint and checks the version and signing certificate of each release APK.
- Android version 1.1.2, version code 10102. The release includes arm64-v8a, armeabi-v7a, x86_64 and universal APKs. Check each download against `sha256sums.txt`.

# Sleepy v1.1.2

这次可以单独调整网格卡片上的两段文字，在添加课表和添加课程时继续导入草稿，从其他应用打开文件时也可以新建课表或追加到首页当前课表。

## 新增功能

### 调整网格卡片文字和节次栏

打开「我的」里的「课表设置」，在「视图专属设置」中点「卡片文字」。课程名和下方的教室或教师信息可以分开预览，各自调整字号和上下、左右位置。字号范围为 70% 到 160%，课程名的行数上限可设为 1 到 10 行，默认 6 行。副信息可设为 1 到 6 行，默认 2 行。隐藏副信息后，页面只显示课程名的调节项。（PR #576）

在「节次表头」里，字号和栏宽都能在 70% 到 150% 之间单独调整，也能一起恢复默认值。预览和实际课表共用一套尺寸规则。收窄节次栏时会先用掉留白，再按需缩小文字。字号能放大到什么程度也取决于行高。（PR #576）

### 从 Banner 和 Stud.IP 导入课表

- **Banner** 支持读取已注册课程及各个上课时段的日期和时间。打开 Student Detail Schedule，选择「导入此页」。目录新增加拿大麦吉尔大学和圣玛丽大学。（PR #579）
- **Stud.IP** 按所选学期读取授课起止日期和每周课表。目录新增德国汉诺威莱布尼茨大学和奥尔登堡大学。（PR #580）

## 改进与修复

### 导入与导出

- 添加课表和添加课程时，点右上角的「导入草稿」就能继续教务导入，删除时会先请你确认。抓到课程后退出可以保留草稿，作息时间只填了一半也能重新打开。合并恢复备份后，草稿仍能找到对应课表。课程写入成功后会清除这份草稿。（PR #568、#575）
- 从其他应用打开文件时，可以新建课表，也可以追加到首页正在显示的课表。向已有课表导入文本、文件或另一张课表时，还可以选择「覆盖当前课表」，核对名称、开学日期和作息后再写入。「备份原课表」默认开启。（PR #571）
- 点课程所在行的任意位置就能勾选，在页面底部确认。从教务更新课表时，页面会显示写入进度。导出排查包后，可以直接在导入弹窗里看到结果。（PR #566）
- 导入预览会列出课程重叠超过两层的日期。追加时只提示本次新增的超限日期。导入预览、教务配置、课表编辑和导出按课程名统计门数，同一门课的多个时段只算一门。（PR #566、#571）
- 文件选择器和「用其他应用打开」都能读取最大 5 MiB 的课表文本，支持 UTF-8、带字节序标记的 UTF-16 和兼容 GBK 的中文 CSV。导入 CSV 和 HTML 时能识别更多中文星期写法，并提示跳过的行。（PR #566）
- 选择原生格式分享会生成 `.sleepy` 文件，保留明确标注时间的课前节次和字段内换行。第 0 节及更早的课需要有对应的时间行，缺少时会按第 1 节导入并提示。（PR #566）
- 导出使用课表当天生效的作息。保存时会处理文件名中的特殊字符，写入失败会清理未完成的下载项。课表超出链接容量时会提示改用文件分享。（PR #566）
- 导出 ICS 时按指定周次的实际日期生成事件，按节号查找时间。重新导入时保留单双周，教室留空也能正确读取教师和自定义时间。兼容 WakeUp 的 JSON 保留备注、别名和颜色模式。写入系统日历时保留自定义起止时间。（PR #566、#567）

### 备份、编辑与撤回

- 恢复旧版 iOS 备份时，课前提醒分钟数、撤回深度等整数设置按 Android 需要的类型写入，跳过无效值。Android 系统备份和换机迁移新增自定义主题。Sleepy 备份中的小组件模块新增今日小组件外观和宽版周网格设置。（PR #565、#566）
- 恢复时会分别提示文件类型不符、备份格式版本过高和文件损坏。写入前先解析数据库和偏好数据。数据库写入在同一个事务中完成，随后逐文件写入偏好。恢复时会跳过缺少所属课表的课程，报告实际恢复数量，并列出未识别的模块。合并恢复会重新关联课表编号，优先保留本机已有选择。（PR #566）
- 删除默认课表时，剩下的课表中最新创建的一张成为默认课表。删除当前课表会切换到默认课表，撤回时一并恢复选中状态和调休映射。撤回或重做失败后可以重试这一步。（PR #566）
- 使用季节作息时，从教务更新课程会保留共享作息的基准时间。编辑课前或课后时段只改动对应节次。课程编辑页的保存按钮固定在屏幕底部。日期选择器会定位到已选日期，调课时点「自定义时间」整行都能切换。（PR #566）

### 提醒、小组件与界面

- 提醒按课表时区安排，同一时刻的多门课可以分别提醒。当前课表使用流体云时，其他开启提醒的课表使用横幅。修改系统时间或时区后，应用会重新安排提醒、上课勿扰和小组件刷新。节假日自动更新失败后，同一年份间隔五分钟再试。（PR #566）
- 宽版今日和双日小组件会在下课时刷新。小组件支持跨日刷新，读取数据库失败时保留上次内容，移除时清理该实例的设置。点页脚或胶囊可进入编辑页。今日小组件单栏课名使用 11 sp。周网格会区分本周无课和还没创建课表，编辑预览会参考桌面上的实际尺寸和主题。（PR #566、#572）
- 空课表保留顶栏。今日页的时间和课程详情里的字段名能按内容加宽。读屏时能听到上一周和下一周按钮的用途。（PR #566）
- 自定义主题有了独立的编辑页，会按对比度调整配色，退出时会先确认是否放弃修改。经典和液态玻璃两种风格统一了提醒、设置和弹窗里的多处间距和文字样式。导入、小组件和语言页面补齐了跟随应用语言的文案。（PR #566、#569、#574）
- 关于页可以查看调试控制台的地址、令牌及到期时间。关闭时会先请你确认，再复位虚拟时钟、模拟规则和目录覆盖。控制台会校验请求来源，截图也会包含打开的弹窗。重置会话默认保留导入草稿，时钟接口每次响应只读取一次时间。（PR #567、#577）

## 已知限制

四所新增学校已核对公开入口并用样例测试，学生账号登录后的导入仍待验证。使用 Banner 时请核对开学日期，时间标为 TBA 的课程需另行补录。Stud.IP 需要学校开放相应的 REST 接口，返回的是典型周课表，保存前请核对隔周课、临时停课和节假日。

## 验证

- 发布前，GitHub Actions 会运行应用单元测试、液态玻璃运行时测试和 Android lint，并核对每个正式 APK 的版本和签名证书。
- Android 版本 1.1.2，版本码 10102。提供 arm64-v8a、armeabi-v7a、x86_64 和通用 APK，下载后可用 `sha256sums.txt` 核对文件。
