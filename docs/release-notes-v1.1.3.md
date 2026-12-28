# Sleepy v1.1.3

This update fixes timetable import for students at Jilin Business and Technology College (吉林工商学院). It also moves school web pages below the status bar in the Liquid Glass theme, so you can tap the menu at the top of the page.

## Improvements and Fixes

### School import

- Importing from Jilin Business and Technology College used to stop with HTTP 400, because the school's Chaoxing system blocks students from the first timetable address Sleepy tried. Sleepy now switches to the address meant for students and carries on. Other schools whose Chaoxing system blocks students in the same way get the same treatment. If your login has expired, you are still asked to log in again. (PR #590)
- In the Liquid Glass theme, the school web page used to start at the very top of the screen, so its own menu sat under the Android status bar and could not be tapped. The page now starts right below the status bar. Sleepy's floating toolbar stays where it was, and the Classic theme is unchanged. (PR #590)

### Documentation and cleanup

- The FAQ, README, contributor guide and school directory guide now match v1.1.2. (PR #589)
- Unused code, old test files and unused libraries were removed. This does not change any feature. (PR #587)
- Four more open-source projects are credited on the acknowledgements page. They helped us confirm the student timetable addresses. (PR #590)

## Known Limitations

The fix for Jilin Business and Technology College has been tested with sample responses, and an import with a real student account is still to be confirmed. After importing, please compare the courses, weeks and times with the school website.

## Verification

- Before publishing, GitHub Actions runs the app unit tests, Liquid Glass runtime tests and Android lint, then checks the version and signing certificate of every release APK.
- Android 1.1.3, version code 10103. APKs are available for arm64-v8a, armeabi-v7a, x86_64 and universal. Check your download against `sha256sums.txt`.
- Contributors this release include @jim139129 (code cleanup and documentation updates, PR #587 and #589).

# Sleepy v1.1.3

这一版修复了吉林工商学院的课表导入。使用液态玻璃主题时，教务网页改为从状态栏下方开始显示，网页顶部的菜单可以正常点击。

## 改进与修复

### 教务导入

- 吉林工商学院的超星教务系统不允许学生访问 Sleepy 最先请求的课表地址，导入会停在 HTTP 400。现在会改用学生端地址继续导入。其他学校的超星系统如果同样拒绝学生访问，也按这个办法处理。登录过期时，仍会提示重新登录。（PR #590）
- 在液态玻璃主题下，教务网页原先从屏幕最顶端开始显示，网页自己的菜单被安卓状态栏盖住，点不到。现在网页从状态栏下沿开始。Sleepy 的浮动工具栏位置不变，经典主题也没有变化。（PR #590）

### 文档与清理

- 常见问题、README、贡献指南和学校目录说明已更新到 v1.1.2 的内容。（PR #589）
- 清理了不再使用的代码、旧测试文件和依赖库，不改变任何功能。（PR #587）
- 致谢页新增四个开源项目，它们帮助我们核对了学生端课表地址。（PR #590）

## 已知限制

吉林工商学院的修复已用样例响应测试，真实学生账号的导入仍待确认。导入后请对照学校网站，核对课程、周次和时间。

## 验证

- 发布前，GitHub Actions 会运行应用单元测试、液态玻璃运行时测试和 Android lint，并核对每个正式 APK 的版本和签名证书。
- Android 版本 1.1.3，版本码 10103。提供 arm64-v8a、armeabi-v7a、x86_64 和通用 APK，下载后可用 `sha256sums.txt` 核对文件。
- 本版贡献者包括 @jim139129（代码清理与文档更新，PR #587、#589）。
