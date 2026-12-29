# Material 3 迁移验收记录

以下为 2026-09-19 的历史验证，基线为 `d50223a0`。当前导航见 [SleepyNavHost.kt](../../app/src/main/java/com/lingion/sleepy/ui/nav/SleepyNavHost.kt)，字号和布局见[设计规范](../design/typography-hierarchy-20261225.md)。

## 当时的构建与设备验证

- **单测:** `./gradlew :app:testDebugUnitTest` → `tests=2044 failures=0 errors=0`
- **release 编译:** `./gradlew :app:assembleRelease` → BUILD SUCCESSFUL (3m 39s, 49 tasks)
- **debug 编译:** `./gradlew :app:assembleDebug` → BUILD SUCCESSFUL
- **emulator-5556 冷启动冒烟:** MainActivity 启动 → Mine → 外观与主题 → 春绿预设切换 → 深色模式 → 切回 Mine tab, 全程 pidof 稳定, logcat `FATAL EXCEPTION` = 0
- **widget 渲染验证:** WidgetRenderActivity today/weeklist/weekgrid 三档启动 → UI tree 含 `Widget Preview` → logcat `render failed` = 0
- **截图存档:**
  - `m3-screenshots/smoke-light-schedule-empty.png` — 浅色主题空课表页(主题派生基线)
  - `m3-screenshots/smoke-dark-appearance-spring-green.png` — 春绿预设 + 深色模式设置页
  - `m3-screenshots/smoke-widget-today-render.png` — Today widget bitmap 渲染
