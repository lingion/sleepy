package com.lingion.sleepy.ui.nav

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.VerticalDivider
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRailItemDefaults
import com.lingion.sleepy.ui.component.liquidglass.glassControl
import com.lingion.sleepy.ui.component.liquidglass.GlasmioDockTabEntry
import com.lingion.sleepy.ui.component.liquidglass.SleepyGlasmioDockHost
import com.lingion.sleepy.ui.component.liquidglass.SleepyGlasmioPageHost
import com.lingion.sleepy.ui.component.liquidglass.glasmioChromeEnabled
import com.lingion.sleepy.ui.component.liquidglass.SleepyGlasmioNavigationScrollState
import com.lingion.sleepy.ui.component.liquidglass.rememberSleepyGlasmioNavigationScrollState
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import android.widget.Toast
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.lingion.sleepy.R
import com.lingion.sleepy.ui.component.NavDockSpec
import com.lingion.sleepy.ui.component.OfficialNavIconMotion
import com.lingion.sleepy.ui.component.NavPartIcon
import com.lingion.sleepy.ui.component.observePressTracker
import com.lingion.sleepy.ui.component.rememberOfficialNavIconMotion
import com.lingion.sleepy.ui.component.PillNavigationBar
import com.lingion.sleepy.ui.component.PillNavItemSpec
import com.lingion.sleepy.ui.component.PillBarState
import com.lingion.sleepy.ui.component.LocalNavExtraBottomPadding
import com.lingion.sleepy.ui.component.SinglePageTabContent
import com.lingion.sleepy.ui.screen.edit.AddCourseScreen
import com.lingion.sleepy.ui.screen.mine.AllTablesScreen
import com.lingion.sleepy.ui.screen.mine.CourseListScreen
import com.lingion.sleepy.ui.screen.mine.AppearanceScreen
import com.lingion.sleepy.ui.screen.mine.PeriodHeaderSettingsScreen
import com.lingion.sleepy.ui.screen.mine.EditTableScreen
import com.lingion.sleepy.ui.screen.mine.BackupScreen
import com.lingion.sleepy.ui.screen.mine.ScheduleDisplayScreen
import com.lingion.sleepy.ui.screen.mine.GeneralSettingsScreen
import com.lingion.sleepy.ui.screen.mine.HolidaySettingsScreen
import com.lingion.sleepy.ui.screen.mine.ExportScreen
import com.lingion.sleepy.ui.screen.mine.TableReminderScreen
import com.lingion.sleepy.ui.screen.mine.ReminderScreen
import com.lingion.sleepy.ui.screen.mine.AboutScreen
import com.lingion.sleepy.util.UpdateNotifier
import com.lingion.sleepy.ui.screen.mine.PeriodTablesScreen
import com.lingion.sleepy.ui.screen.mine.PeriodTableEditScreen
import com.lingion.sleepy.ui.screen.schedule.ScheduleScreen
import com.lingion.sleepy.ui.screen.schedule.ScheduleViewModel
import com.lingion.sleepy.ui.screen.schedule.ViewMode
import com.lingion.sleepy.ui.screen.today.TodayScreen
import com.lingion.sleepy.ui.screen.today.CompactTodayPane
import com.lingion.sleepy.ui.screen.manage.ManagementPage
import com.lingion.sleepy.ui.screen.mine.MineScreen
import com.lingion.sleepy.ui.screen.widget.WidgetEditScreen
import com.lingion.sleepy.ui.screen.widget.WidgetManagementScreen
import com.lingion.sleepy.ui.screen.mine.WidgetSettingsScreen
import com.lingion.sleepy.ui.screen.widget.WidgetGalleryScreen
import com.lingion.sleepy.ui.theme.SleepyTheme
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import com.lingion.sleepy.util.AppPrefs
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.MainActivity
import com.lingion.sleepy.MainTabs
import com.lingion.sleepy.Tab
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import androidx.activity.compose.BackHandler

/**
 * issue#45: 顶层 NavHost。
 *
 * AppRoot 持导航意图(哪个 tab、底栏形态、视图模式),NavHost 持栈;两者通过
 * SleepyNavigator 解耦 — 页面只调 nav.openXxx(),不碰 NavHostController。
 *
 * 弃表语义(EditTable/PeriodTableEdit)放**路由内** BackHandler:旋转/进程恢复
 * 跟着返回栈走,各页自管弃表,与旧"14 个 if 分支共享一个 BackHandler"模型说再见。
 * NavHost 自带 13 个 onBack 拦截覆盖(pop 弹栈),per-route BackHandler 覆写
 * 其上的 edit-discard 拦截 — BackHandler 的"最后注册者优先"语义正好支持。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SleepyNavHost(
    nav: NavBackStack<NavKey>,
    navigator: SleepyNavigator,
    currentTab: Tab,
    setCurrentTab: (Tab) -> Unit,
    navDock: Boolean,
    onNavDockChange: (Boolean) -> Unit,
    scheduleViewMode: ViewMode,
    onScheduleViewModeChange: (ViewMode) -> Unit,
    themeMode: String,
    onThemeModeChange: (String) -> Unit,
    deepLinkCourse: CourseEntity?,
    onDeepLinkConsumed: () -> Unit,
    mainVm: ScheduleViewModel,
    currentTableId: Long?,
    mainScope: CoroutineScope,
    onCreateNewTable: () -> Unit,
    pillBarState: PillBarState,
) {
    val session = navigator.session
    val updateNoticeVisible by UpdateNotifier.noticeVisible.collectAsState()

    // Keep typed stack and entry content under the official androidx.navigation3 NavDisplay.
    // editingCourse is intentionally not saveable. Drop a restored edit key if its
    // in-memory session is absent, rather than showing an empty editing form.
    val currentRoute = navigator.backStack.lastOrNull() as? SleepyRoute.AddCourse
    LaunchedEffect(currentRoute, deepLinkCourse?.id) {
        if (currentRoute?.editing == true && session.editingCourse == null && deepLinkCourse == null) {
            navigator.pop()
        }
    }

    // 深度链接: 外部深链(小组件/快捷方式)→ 编辑/查看课程。AppRoot 把课程给到
    // editingCourseFlow,这里消费:进 AddCourse + 把课程绑到 session。
    LaunchedEffect(deepLinkCourse?.id) {
        val course = deepLinkCourse ?: return@LaunchedEffect
        session.beginEditCourse(course)
        navigator.openAddCourse(courseId = course.id, editing = true)
        onDeepLinkConsumed()
    }

    val forwardTransform = sleepyForwardTransform()
    val popTransform = sleepyPopTransform()
    val predictivePopTransform = sleepyPredictivePopTransform()

    // 转场底衬: content 家族缩放动画(0.92↔1)期间页面四周会露出底层,
    // 无底衬时露的是窗口默认白底(Theme.Material.Light.NoActionBar),
    // 进出子页动画即现白边。铺一层 background 色兜住缩放边缘, 随主题即时切换。
    val hostContext = LocalContext.current
    val startView by AppPrefs.startViewFlow(hostContext).collectAsState(initial = AppPrefs.getStartView(hostContext))
    val todayFirst = startView == "today"
    val homeTab = if (todayFirst) Tab.Today else Tab.Schedule
    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    NavDisplay(
        backStack = nav,
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            remember {
                androidx.navigation3.runtime.NavEntryDecorator<NavKey> { entry ->
                    androidx.navigation3.runtime.NavEntry(navEntry = entry) { route ->
                        androidx.compose.runtime.CompositionLocalProvider(
                            LocalNavigationEntryActive provides (nav.lastOrNull() == route)
                        ) {
                            com.lingion.sleepy.ui.component.liquidglass.GlassHost(
                                enabled = com.lingion.sleepy.ui.theme.LocalUiStyle.current == com.lingion.sleepy.ui.theme.UiStyle.LiquidGlass,
                            ) {
                                if (route == SleepyRoute.Main) {
                                    entry.Content()
                                } else {
                                    SleepyGlasmioPageHost { entry.Content() }
                                }
                            }
                        }
                    }.Content()
                }
            },
        ),
        onBack = { navigator.pop() },
        transitionSpec = { forwardTransform },
        popTransitionSpec = { popTransform },
        predictivePopTransitionSpec = { _ -> predictivePopTransform },
        entryProvider = entryProvider {
        entry<SleepyRoute.Main> {

            MainRoute(
                currentTab = currentTab,
                setCurrentTab = setCurrentTab,
                navigator = navigator,
                mainVm = mainVm,
                currentTableId = currentTableId,
                mainScope = mainScope,
                navDock = navDock,
                onNavDockChange = onNavDockChange,
                scheduleViewMode = scheduleViewMode,
                onScheduleViewModeChange = onScheduleViewModeChange,
                onCreateNewTable = onCreateNewTable,
                updateNoticeVisible = updateNoticeVisible,
                pillBarState = pillBarState,
            )
        }

        entry<SleepyRoute.AddTable> {
            val context = LocalContext.current
            com.lingion.sleepy.ui.screen.imports.AddTableScreen(
                onBack = { navigator.pop() },
                onCreateNewTable = onCreateNewTable,
                onJwImportRequested = {
                    context.startActivity(android.content.Intent(
                        context, com.lingion.sleepy.ui.screen.imports.JwImportActivity::class.java
                    ))
                },
                onImported = { navigator.pop() },
                viewModel = mainVm,
            )
        }

        entry<SleepyRoute.AddCourseEntry> { key ->
            val targetId = key.tableId
            val context = LocalContext.current
            com.lingion.sleepy.ui.screen.imports.AddTableScreen(
                onBack = { navigator.pop() },
                onCreateNewTable = { navigator.openAddCourse() },
                onJwImportRequested = {
                    context.startActivity(android.content.Intent(
                        context, com.lingion.sleepy.ui.screen.imports.JwImportActivity::class.java
                    ).putExtra(com.lingion.sleepy.ui.screen.imports.JwImportActivity.EXTRA_TARGET_TABLE_ID, targetId))
                },
                onImported = { navigator.pop() },
                targetTableId = targetId,
                addingCourses = true,
                viewModel = mainVm,
            )
        }

        entry<SleepyRoute.AddCourse> { key ->
            // 基线 §1.3 例外: 编辑课程会话**不纳入**任何保存作用域。
            // editingCourse 是纯内存态(NavSession), 进程恢复后必为 null, 所以这条
            // 路由被系统恢复出来时上方 LaunchedEffect 会把它弹掉 → 回到主 Tab。
            // 手动新增(editing=false)走空表单, 属正常可恢复路径。
            val courseId = key.courseId
            val editing = key.editing
            val editingCourse = remember(editing, courseId, session.editingCourse?.id) {
                if (editing) session.editingCourse else null
            }
            AddCourseScreen(
                onBack = {
                    session.clearEditCourse()
                    if (!navigator.pop()) {
                        // 栈只有 MAIN,直接清课程态即可
                    }
                },
                onSaved = {
                    session.clearEditCourse()
                    if (!navigator.pop()) { /* 同上 */ }
                    setCurrentTab(homeTab)
                },
                editingCourse = editingCourse,
                initialSlot = if (key.week > 0) com.lingion.sleepy.ui.screen.edit.InitialCourseSlot(key.tableId, key.week, key.day, key.node, key.step) else null,
            )
        }

        entry<SleepyRoute.AllTables> {
            val context = LocalContext.current
            AllTablesScreen(
                onBack = { navigator.pop() },
                onCreateNewTable = onCreateNewTable,
                onOpenEditTable = { tableId -> navigator.openEditTable(tableId = tableId) },
                onUpdateFromJw = { tableId ->
                    context.startActivity(android.content.Intent(context, com.lingion.sleepy.ui.screen.imports.JwImportActivity::class.java)
                        .putExtra(com.lingion.sleepy.ui.screen.imports.JwImportActivity.EXTRA_TARGET_TABLE_ID, tableId)
                        .putExtra(com.lingion.sleepy.ui.screen.imports.JwImportActivity.EXTRA_UPDATE_TABLE, true))
                },
            )
        }

        entry<SleepyRoute.CourseList> {
            CourseListScreen(onBack = { navigator.pop() })
        }

        entry<SleepyRoute.CreateTable> { key ->
            var saved by rememberSaveable { mutableStateOf(false) }
            val finish = {
                if (!saved) {
                    saved = true
                    mainVm.releaseEditorCreation(key.requestId)
                    if (nav.lastOrNull() == key) navigator.pop()
                }
                Unit
            }
            val discard: (EditorCreation) -> Unit = { creation ->
                if (!saved) creation.discardAndClose {
                    mainVm.releaseEditorCreation(key.requestId)
                    if (nav.lastOrNull() == key) navigator.pop()
                }
            }
            NewEditorDestination(
                requestId = key.requestId,
                title = R.string.edit_table_title,
                creationFor = { restoredId ->
                    mainVm.newTableEditorCreation(key.requestId, restoredId,
                        key.prevDefault.takeUnless { it == SleepyRoute.NO_ID })
                },
                onDiscard = discard,
                onSaved = finish,
            ) { id ->
                val creation = remember(key.requestId) {
                    mainVm.newTableEditorCreation(key.requestId, id,
                        key.prevDefault.takeUnless { it == SleepyRoute.NO_ID })
                }
                EditTableScreen(
                    tableId = id,
                    pendingNewTableId = if (saved) null else id,
                    onOpenHoliday = { navigator.openTableHoliday(it) },
                    onBack = finish,
                    onDiscardPending = { discard(creation) },
                    onSaved = { creation.completeSave() },
                    onDeleted = finish,
                    onSaveStarted = { creation.tryBeginSave() },
                    onSaveJob = { creation.trackSave(it) },
                    viewModel = mainVm,
                )
            }
        }

        entry<SleepyRoute.EditTable> { key ->
            val routeTableId = key.tableId.takeUnless { it == SleepyRoute.NO_ID }
            val routePendingNew = key.pendingNew.takeUnless { it == SleepyRoute.NO_ID }
            val routePrevDefault = key.prevDefault.takeUnless { it == SleepyRoute.NO_ID }

            // 本地 pending 态:用户保存/删除/弃表后清掉,系统返回只看这个。
            // 直接用路由参数会让"保存后按返回又触发弃表"这类历史 bug 复发。
            var pending by rememberSaveable { mutableStateOf<Long?>(routePendingNew) }
            var prevDefault by rememberSaveable { mutableStateOf<Long?>(routePrevDefault) }

            // 弃表兜底:系统返回手势 + 系统返回键都走这里。EditTableScreen 自带
            // 的"返回"按钮调 onBack(不清 pending),"保存"调 onSaved(也不清),由
            // 我们的 in-screen 返回按钮决定是否触发弃表;此处只兜系统返回。
            BackHandler(enabled = pending != null) {
                val discardId = pending; val fallback = prevDefault
                pending = null; prevDefault = null
                if (discardId != null) mainVm.discardNewTable(discardId, fallback)
                navigator.pop()
            }

            EditTableScreen(
                tableId = routeTableId,
                onOpenHoliday = { tableId -> navigator.openTableHoliday(tableId) },
                pendingNewTableId = pending,
                onBack = { navigator.pop() },
                onDiscardPending = {
                    val discardId = pending; val fallback = prevDefault
                    pending = null; prevDefault = null
                    if (discardId != null) mainVm.discardNewTable(discardId, fallback)
                    navigator.pop()
                },
                onSaved = {
                    pending = null; prevDefault = null
                    navigator.pop()
                },
                onDeleted = {
                    pending = null; prevDefault = null
                    navigator.pop()
                    setCurrentTab(homeTab)
                },
            )
        }

        entry<SleepyRoute.Appearance> {
            AppearanceScreen(
                onBack = { navigator.pop() },
                themeMode = themeMode,
                onThemeModeChange = onThemeModeChange,
                navDock = navDock,
                onNavDockChange = onNavDockChange,
            )
        }

        entry<SleepyRoute.PeriodHeaderSettings> {
            PeriodHeaderSettingsScreen(onBack = { navigator.pop() })
        }

        // ----------------------------------------------------------------
        entry<SleepyRoute.General> {
            GeneralSettingsScreen(onBack = { navigator.pop() })
        }
        entry<SleepyRoute.ScheduleDisplay> {
            ScheduleDisplayScreen(
                onBack = { navigator.pop() },
                onOpenPeriodHeaderSettings = { navigator.openPeriodHeaderSettings() },
            )
        }
        entry<SleepyRoute.Backup> {
            BackupScreen(onBack = { navigator.pop() })
        }
        entry<SleepyRoute.TableHoliday> { key ->
            HolidaySettingsScreen(
                onBack = { navigator.pop() },
                tableId = currentTableId,
                initialTableId = key.tableId,
                viewModel = mainVm,
            )
        }

        entry<SleepyRoute.Holiday> {
            HolidaySettingsScreen(
                onBack = { navigator.pop() },
                tableId = currentTableId,
                viewModel = mainVm
            )
        }

        entry<SleepyRoute.Export> {
            ExportScreen(onBack = { navigator.pop() })
        }

        entry<SleepyRoute.TableReminder> {
            TableReminderScreen(onBack = { navigator.pop() })
        }

        entry<SleepyRoute.Reminder> {
            ReminderScreen(
                onOpenTableReminder = { navigator.openTableReminder() },
                onBack = { navigator.pop() },
                onOpenHoliday = { navigator.openHoliday() },
            )
        }

        entry<SleepyRoute.About> {
            AboutScreen(
                onBack = { navigator.pop() },
                updateNoticeVisible = updateNoticeVisible,
            )
        }
        entry<SleepyRoute.License> {
            AboutScreen(onBack = { navigator.pop() })
        }
        // ----------------------------------------------------------------
        entry<SleepyRoute.WidgetManagement> {
            WidgetManagementScreen(
                onBack = { navigator.pop() },
                onSelect = { widgetId -> navigator.openWidgetEdit(widgetId) },
                onOpenWidgetGallery = { navigator.openWidgetGallery() },
            )
        }

        entry<SleepyRoute.WidgetSettings> {
            WidgetSettingsScreen(
                onBack = { navigator.pop() },
                onOpenWidgetManagement = { navigator.openWidgetManagement() },
                onOpenScheduleDisplay = { navigator.openScheduleDisplay() },
            )
        }

        entry<SleepyRoute.WidgetGallery> {
            WidgetGalleryScreen(
                onBack = { navigator.pop() },
            )
        }

        entry<SleepyRoute.WidgetEdit> { key ->
            WidgetEditScreen(
                widgetId = key.widgetId,
                onBack = { navigator.pop() },
            )
        }

        // ----------------------------------------------------------------
        entry<SleepyRoute.PeriodTables> {
            PeriodTablesScreen(
                onBack = { navigator.pop() },
                onOpenEdit = { periodId -> navigator.openPeriodEdit(periodId, isNew = false) },
                onCreateNew = { navigator.createPeriodTableAndEdit() },
            )
        }

        entry<SleepyRoute.CreatePeriodTable> { key ->
            var saved by rememberSaveable { mutableStateOf(false) }
            val finish = {
                if (!saved) {
                    saved = true
                    mainVm.releaseEditorCreation(key.requestId)
                    if (nav.lastOrNull() == key) navigator.pop()
                }
                Unit
            }
            val discard: (EditorCreation) -> Unit = { creation ->
                if (!saved) creation.discardAndClose {
                    mainVm.releaseEditorCreation(key.requestId)
                    if (nav.lastOrNull() == key) navigator.pop()
                }
            }
            NewEditorDestination(
                requestId = key.requestId,
                title = R.string.period_tables_title,
                creationFor = { mainVm.newPeriodEditorCreation(key.requestId, it) },
                onDiscard = discard,
                onSaved = finish,
            ) { id ->
                val creation = remember(key.requestId) { mainVm.newPeriodEditorCreation(key.requestId, id) }
                PeriodTableEditScreen(
                    periodTableId = id,
                    isNewUnsaved = !saved,
                    onDiscardPending = { discard(creation) },
                    onSaveStarted = { creation.tryBeginSave() },
                    onSaveJob = { creation.trackSave(it) },
                    onSaved = { creation.completeSave() },
                    // The copy is saved independently. Remove the unsaved source
                    // before revealing the list so it cannot leave an empty shell.
                    onCopied = { discard(creation) },
                    onBack = finish,
                    viewModel = mainVm,
                )
            }
        }

        entry<SleepyRoute.PeriodEdit> { key ->
            val periodId = key.periodId
            val routeIsNew = key.isNew
            // 镜像 PeriodTableEditScreen 的 unsavedNew 模式:用户保存/弃表后清掉,
            // 系统的返回兜底据此决定是否弃残留行。
            var unsavedNew by rememberSaveable { mutableStateOf(routeIsNew) }

            BackHandler(enabled = unsavedNew) {
                unsavedNew = false
                mainVm.discardNewPeriodTable(periodId)
                navigator.pop()
            }

            PeriodTableEditScreen(
                periodTableId = periodId,
                isNewUnsaved = unsavedNew,
                onBack = {
                    unsavedNew = false
                    navigator.pop()
                },
            )
        }
        }
    )
    }
}

/**
 * 主页签路由:含底栏(Scaffold 或悬浮 Dock),4 个 tab。
 *
 * 返回键处理:栈空(在 MAIN 上)才接管 — 切到课表页 + 双击退出。
 * 其它页面的返回由 NavHost 自动 pop 处理,这里不拦(拦了反而把栈 pop 错)。
 */
@OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
@Composable
private fun MainRoute(
    currentTab: Tab,
    setCurrentTab: (Tab) -> Unit,
    navigator: SleepyNavigator,
    mainVm: ScheduleViewModel,
    currentTableId: Long?,
    mainScope: CoroutineScope,
    navDock: Boolean,
    onNavDockChange: (Boolean) -> Unit,
    scheduleViewMode: ViewMode,
    onScheduleViewModeChange: (ViewMode) -> Unit,
    onCreateNewTable: () -> Unit,
    updateNoticeVisible: Boolean,
    pillBarState: PillBarState,
) {
    val holder: SaveableStateHolder = rememberSaveableStateHolder()
    val ctxForExit = LocalContext.current
    val startView by AppPrefs.startViewFlow(ctxForExit).collectAsState(initial = AppPrefs.getStartView(ctxForExit))
    val todayFirst = startView == "today"
    val homeTab = if (todayFirst) Tab.Today else Tab.Schedule
    val orderedTabs = remember(todayFirst) {
        if (todayFirst) listOf(Tab.Today, Tab.Schedule, Tab.Manage, Tab.Mine)
        else listOf(Tab.Schedule, Tab.Today, Tab.Manage, Tab.Mine)
    }
    val navItems = orderedTabs.map { PillNavItemSpec(it.icon, stringResource(it.labelRes), badge = updateNoticeVisible && it == Tab.Mine, motionKey = it.motionKey) }
    // Glasmio owns one shared compact-progress clock. Each primary page keeps its
    // own LazyListState so switching tabs does not reset the bar or the page scroll.
    val todayListState = rememberLazyListState()
    val manageListState = rememberLazyListState()
    val mineListState = rememberLazyListState()
    val activeScrollState = when (currentTab) {
        Tab.Today -> todayListState
        Tab.Manage -> manageListState
        Tab.Mine -> mineListState
        Tab.Schedule -> null
    }
    val navigationScrollState = if (glasmioChromeEnabled()) {
        rememberSleepyGlasmioNavigationScrollState(scrollState = activeScrollState)
    } else null
    // 双击退出只在默认主页生效;其它 tab 第一次返回回默认主页。
    var lastBackAt by remember { mutableStateOf(0L) }
    BackHandler(enabled = currentTab != homeTab) {
        setCurrentTab(homeTab)
    }
    BackHandler(enabled = currentTab == homeTab) {
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastBackAt < 2000L) {
            (ctxForExit as? android.app.Activity)?.finish()
        } else {
            lastBackAt = now
            Toast.makeText(ctxForExit, R.string.exit_press_back_again, Toast.LENGTH_SHORT).show()
        }
    }

    // issue#45 ③横屏/平板: 自研 PillNavigationBar 无此形态,官方 NavigationRail 有 → 用官方。
    // 官方没有悬浮药丸 Dock → Compact 且 navDock=true 时保留自研 PillNavigationBar(dock=true)。
    val activity = ctxForExit as? android.app.Activity
    val sizeClass = activity?.let { calculateWindowSizeClass(it) }
    val isCompact = sizeClass == null || sizeClass.widthSizeClass == WindowWidthSizeClass.Compact
    // 同学报修(2026-10-27): 平板竖屏宽度也过 !isCompact 闸 → 被强分双栏,比例不适。
    // 双栏再加横屏闸: 竖屏判据用逐帧真实几何(宽<高),不依赖 orientation 枚举(分屏/自由窗口下枚举不可靠)。
    val configuration = LocalConfiguration.current
    val portrait = configuration.screenWidthDp < configuration.screenHeightDp

    if (!isCompact && !portrait) {
        // 平板宽屏 Master-Detail (PLAN:wide-merged):
        // 左 50% = ScheduleScreen 永久固定;右 50% = Today/Manage/Mine (跟用户切 rail 项);
        // Rail: 当前选中的 tab 跟 Schedule 组合成跑道胶囊(高亮),其它两个普通单图标。
        // 默认 currentTab = Tab.Schedule (Compact 分支默认),宽屏派生为 Tab.Today
        // 让右半默认显示今日、slot 1 胶囊默认高亮,两侧一致。
        // 红点显示条件 = 真实 updateNoticeVisible (云端有新 release + 用户未 dismiss)。
        // 图标专属动效: rail 形态与贴底共用同一接线真源(选中边沿 = currentTab,
        // 非 effectiveRightTab — Schedule→Today 派生切换不误放脉冲)。
        val officialMotion = rememberOfficialNavIconMotion(Tab.entries.map { it.motionKey }, currentTab.ordinal)
        val effectiveRightTab: Tab = if (currentTab == Tab.Schedule) Tab.Today else currentTab
        val onTabletEditCourse: (CourseEntity) -> Unit = { course ->
            navigator.session.beginEditCourse(course)
            navigator.openAddCourse(course.id, editing = true)
        }
        val onTabletGoImport: () -> Unit = {
            setCurrentTab(Tab.Manage)
            navigator.openAddTable()
        }
        val onTabletManualAdd: () -> Unit = { navigator.openAddCourse() }
        val colors = MaterialTheme.colorScheme
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .consumeWindowInsets(WindowInsets.safeDrawing)
        ) {
            NavigationRail {
                // 当前选中的 tab 跟 Schedule 组合成跑道胶囊(强高亮 primaryContainer);
                // 其它两个 tab 是普通 NavigationRailItem 单图标(标准 selected 态)。
                when (effectiveRightTab) {
                    Tab.Today -> {
                        CombinedRailItem(
                            selected = true,
                            scheduleIcon = Tab.Schedule.icon,
                            tabIcon = Tab.Today.icon,
                            tabShowUpdateDot = false,
                            onClick = { setCurrentTab(Tab.Today) },
                            tab = Tab.Today,
                            motion = officialMotion,
                        )
                        PlainRailItem(
                            selected = false,
                            tab = Tab.Manage,
                            showUpdateDot = false,
                            onClick = { setCurrentTab(Tab.Manage) },
                            motion = officialMotion,
                        )
                        PlainRailItem(
                            selected = false,
                            tab = Tab.Mine,
                            showUpdateDot = updateNoticeVisible,
                            onClick = { setCurrentTab(Tab.Mine) },
                            motion = officialMotion,
                        )
                    }
                    Tab.Manage -> {
                        PlainRailItem(
                            selected = false,
                            tab = Tab.Today,
                            showUpdateDot = false,
                            onClick = { setCurrentTab(Tab.Today) },
                            motion = officialMotion,
                        )
                        CombinedRailItem(
                            selected = true,
                            scheduleIcon = Tab.Schedule.icon,
                            tabIcon = Tab.Manage.icon,
                            tabShowUpdateDot = false,
                            onClick = { setCurrentTab(Tab.Manage) },
                            tab = Tab.Manage,
                            motion = officialMotion,
                        )
                        PlainRailItem(
                            selected = false,
                            tab = Tab.Mine,
                            showUpdateDot = updateNoticeVisible,
                            onClick = { setCurrentTab(Tab.Mine) },
                            motion = officialMotion,
                        )
                    }
                    Tab.Mine -> {
                        PlainRailItem(
                            selected = false,
                            tab = Tab.Today,
                            showUpdateDot = false,
                            onClick = { setCurrentTab(Tab.Today) },
                            motion = officialMotion,
                        )
                        PlainRailItem(
                            selected = false,
                            tab = Tab.Manage,
                            showUpdateDot = false,
                            onClick = { setCurrentTab(Tab.Manage) },
                            motion = officialMotion,
                        )
                        CombinedRailItem(
                            selected = true,
                            scheduleIcon = Tab.Schedule.icon,
                            tabIcon = Tab.Mine.icon,
                            tabShowUpdateDot = updateNoticeVisible,
                            onClick = { setCurrentTab(Tab.Mine) },
                            tab = Tab.Mine,
                            motion = officialMotion,
                        )
                    }
                    else -> {
                        PlainRailItem(
                            selected = false,
                            tab = Tab.Today,
                            showUpdateDot = false,
                            onClick = { setCurrentTab(Tab.Today) },
                            motion = officialMotion,
                        )
                        PlainRailItem(
                            selected = false,
                            tab = Tab.Manage,
                            showUpdateDot = false,
                            onClick = { setCurrentTab(Tab.Manage) },
                            motion = officialMotion,
                        )
                        PlainRailItem(
                            selected = false,
                            tab = Tab.Mine,
                            showUpdateDot = updateNoticeVisible,
                            onClick = { setCurrentTab(Tab.Mine) },
                            motion = officialMotion,
                        )
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 左: 课表永久固定 (地球毁灭也不变)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surfaceContainerLow)
                ) {
                    ScheduleScreen(
                        viewMode = scheduleViewMode,
                        onViewModeChange = onScheduleViewModeChange,
                        onGoImport = onTabletGoImport,
                        onManualAdd = onTabletManualAdd,
                        onAddAt = navigator::openAddCourseAt,
                        onCreateTable = onCreateNewTable,
                        onEditCourse = onTabletEditCourse,
                        viewModel = mainVm,
                    )
                }
                // 暗色 gap — 12dp 沟槽 (背景 = background)
                Box(
                    modifier = Modifier
                        .width(12.dp)
                        .fillMaxSize()
                        .background(colors.background)
                )
                // 右: Today/Manage/Mine 单页切换
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surfaceContainerLow)
                ) {
                    RightHalfContent(
                        currentTab = effectiveRightTab,
                        mainVm = mainVm,
                        navigator = navigator,
                        onTabletEditCourse = onTabletEditCourse,
                        onTabletManualAdd = onTabletManualAdd,
                    )
                }
            }
        }
    } else if (navDock) {
        if (glasmioChromeEnabled()) {
            val dockTabs = orderedTabs.map { tab ->
                GlasmioDockTabEntry(tab, stringResource(tab.labelRes), tab.icon)
            }
            SleepyGlasmioDockHost(
                tabs = dockTabs,
                selectedKey = currentTab,
                onSelect = setCurrentTab,
                navigationScrollState = navigationScrollState,
            ) {
                MainTabs(
                    currentTab = currentTab,
                    setCurrentTab = setCurrentTab,
                    navigator = navigator,
                    mainVm = mainVm,
                    mainScope = mainScope,
                    todayListState = todayListState,
                    manageListState = manageListState,
                    mineListState = mineListState,
                    navigationScrollConnection = navigationScrollState?.nestedScrollConnection,
                    viewMode = scheduleViewMode,
                    onViewModeChange = onScheduleViewModeChange,
                    onCreateNewTable = onCreateNewTable,
                    holder = holder,
                    updateNoticeVisible = updateNoticeVisible,
                )
            }
        } else {
        // Compact + 悬浮 Dock: Classic / API < 31 回退至原 PillNavigationBar
        val backdrop = rememberLayerBackdrop()
        var dockOverlayPx by remember { mutableStateOf(0) }
        val densityForDock = LocalDensity.current
        val dockExtraDp = if (dockOverlayPx > 0) {
            with(densityForDock) { dockOverlayPx.toDp() }
        } else NavDockSpec.capsuleHeight + NavDockSpec.bottomFloat
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .windowInsetsPadding(WindowInsets.statusBars)
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                LocalNavExtraBottomPadding provides dockExtraDp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .layerBackdrop(backdrop)
                ) {
                    MainTabs(
                        currentTab = currentTab,
                        setCurrentTab = setCurrentTab,
                        navigator = navigator,
                        mainVm = mainVm,
                        mainScope = mainScope,
                    todayListState = todayListState,
                    manageListState = manageListState,
                    mineListState = mineListState,
                        viewMode = scheduleViewMode,
                        onViewModeChange = onScheduleViewModeChange,
                        onCreateNewTable = onCreateNewTable,
                        holder = holder,
                        updateNoticeVisible = updateNoticeVisible,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    // 测量整个遮挡区域，包含系统导航栏和悬浮间距，供页面预留滚动空间。
                    .onSizeChanged { size -> dockOverlayPx = size.height }
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(bottom = NavDockSpec.bottomFloat)
            ) {
                PillNavigationBar(
                    modifier = Modifier.testTag("app_navigation_dock"),
                    items = navItems,
                    selectedIndex = orderedTabs.indexOf(currentTab).coerceAtLeast(0),
                    onSelect = { orderedTabs.getOrNull(it)?.let(setCurrentTab) },
                    dock = true,
                    state = pillBarState,
                    backdrop = backdrop,
                )
            }
        }
        }
    } else {
        // Compact + 贴底: 官方有 NavigationBar → 用官方(替自研贴底形态)
        // 2026-11-08 报障"更新后底栏图标不动"正落在此分支: 官方 item 图标此前
        // 从未接驱动 → 接线表 + 按压跟踪在此挂上(dock 分支不受影响)。
        val orderedIndex = orderedTabs.indexOf(currentTab).coerceAtLeast(0)
        val officialMotion = rememberOfficialNavIconMotion(orderedTabs.map { it.motionKey }, orderedIndex)
        if (LocalUiStyle.current == UiStyle.LiquidGlass) {
            // Sample the page behind the bar and keep the measured bar height available to scroll content.
            val backdrop = rememberLayerBackdrop()
            val colors = MaterialTheme.colorScheme
            val density = LocalDensity.current
            var barHeightPx by remember { mutableIntStateOf(0) }
            val fallbackBarHeight = with(density) {
                80.dp + WindowInsets.navigationBars.getBottom(this).toDp()
            }
            val barHeight = if (barHeightPx > 0) {
                with(density) { barHeightPx.toDp() }
            } else {
                fallbackBarHeight
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.background)
                    .windowInsetsPadding(WindowInsets.statusBars)
            ) {
                CompositionLocalProvider(LocalNavExtraBottomPadding provides barHeight) {
                    Box(Modifier.fillMaxSize().layerBackdrop(backdrop)) {
                        MainTabs(
                            currentTab = currentTab,
                            setCurrentTab = setCurrentTab,
                            navigator = navigator,
                            mainVm = mainVm,
                            mainScope = mainScope,
                    todayListState = todayListState,
                    manageListState = manageListState,
                    mineListState = mineListState,
                            viewMode = scheduleViewMode,
                            onViewModeChange = onScheduleViewModeChange,
                            onCreateNewTable = onCreateNewTable,
                            holder = holder,
                            updateNoticeVisible = updateNoticeVisible,
                        )
                    }
                    com.lingion.sleepy.ui.component.liquidglass.GlassAttachedNavigationBar(
                        backdrop = backdrop,
                        modifier = Modifier.align(Alignment.BottomCenter),
                        onHeightChanged = { barHeightPx = it },
                    ) {
                        orderedTabs.forEachIndexed { idx, tab ->
                            NavigationBarItem(
                                colors = NavigationBarItemDefaults.colors(indicatorColor = colors.secondaryContainer),
                                modifier = Modifier.observePressTracker(officialMotion.pressTrackerFor(idx)!!),
                                selected = currentTab == tab,
                                onClick = { setCurrentTab(tab) },
                                icon = { NavigationTabIcon(tab, updateNoticeVisible && tab == Tab.Mine, officialMotion, motionSlot = idx) },
                                label = { Text(stringResource(tab.labelRes)) },
                            )
                        }
                    }
                }
            }
        } else {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                bottomBar = {
                    NavigationBar {
                        orderedTabs.forEachIndexed { idx, tab ->
                            NavigationBarItem(
                                colors = NavigationBarItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.secondaryContainer),
                                modifier = Modifier.observePressTracker(officialMotion.pressTrackerFor(idx)!!),
                                selected = currentTab == tab,
                                onClick = { setCurrentTab(tab) },
                                icon = { NavigationTabIcon(tab, updateNoticeVisible && tab == Tab.Mine, officialMotion, motionSlot = idx) },
                                label = { Text(stringResource(tab.labelRes)) },
                            )
                        }
                    }
                },
            ) { padding ->
                Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                    MainTabs(
                        currentTab = currentTab,
                        setCurrentTab = setCurrentTab,
                        navigator = navigator,
                        mainVm = mainVm,
                        mainScope = mainScope,
                    todayListState = todayListState,
                    manageListState = manageListState,
                    mineListState = mineListState,
                        viewMode = scheduleViewMode,
                        onViewModeChange = onScheduleViewModeChange,
                        onCreateNewTable = onCreateNewTable,
                        holder = holder,
                        updateNoticeVisible = updateNoticeVisible,
                    )
                }
            }
        }
    }
}

/**
 * 官方 NavigationBar / NavigationRail 的 tab 图标 — Mine 且有更新提醒时右上角画主题色小圆点。
 * 三种导航形态(贴底/Rail/悬浮 Dock)与自研 PillNavigationBar 共用同一 noticeVisible 状态。
 *
 * [motion] = 官方形态接线表(rememberOfficialNavIconMotion); 传入时图标层接驱动,
 * 与 dock 形态同一套四个专属动效。为 null 时退化为原始静态图标(逐位与改前一致)。
 * 红点画在变换层之外 —— 只动图标, 红点位置不受影响。
 */
@Composable
private fun GlassNavigationIcon(
    tab: Tab,
    selected: Boolean,
    showUpdateDot: Boolean,
    motion: OfficialNavIconMotion? = null,
) {
    if (LocalUiStyle.current == UiStyle.LiquidGlass) {
        Box(
            Modifier.size(width = 64.dp, height = 32.dp)
                .glassControl(shape = RoundedCornerShape(percent = 50))
                .then(if (selected) Modifier.background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(percent = 50)) else Modifier),
            contentAlignment = Alignment.Center,
        ) { NavigationTabIcon(tab, showUpdateDot, motion) }
    } else {
        NavigationTabIcon(tab, showUpdateDot, motion)
    }
}

@Composable
internal fun NavigationTabIcon(tab: Tab, showUpdateDot: Boolean, motion: OfficialNavIconMotion? = null, motionSlot: Int = tab.ordinal) {
    val colors = MaterialTheme.colorScheme
    val driver = motion?.driverFor(motionSlot)
    if (!showUpdateDot) {
        NavPartIcon(driver = driver, fallback = tab.icon, iconSize = 24.dp)
        return
    }
    Box {
        NavPartIcon(driver = driver, fallback = tab.icon, iconSize = 24.dp)
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(7.dp)
                .background(colors.primary, androidx.compose.foundation.shape.CircleShape)
        )
    }
}

/**
 * Master-Detail 跑道胶囊导航项 — Schedule + 任意 tab 图标组合,无 label。
 * 56dp 宽 × 64dp 高;上下两半各塞图标,中线分隔;选中整组**强高亮**(primaryContainer)。
 * 自研容器,绕开 NavigationRailItem 默认 24dp 图标槽位。
 * `tabShowUpdateDot` = true 时在"从 tab"图标右上角画 7dp 红点(原 NavigationTabIcon 风格)。
 */
@Composable
private fun CombinedRailItem(
    selected: Boolean,
    scheduleIcon: androidx.compose.ui.graphics.vector.ImageVector,
    tabIcon: androidx.compose.ui.graphics.vector.ImageVector,
    tabShowUpdateDot: Boolean = false,
    onClick: () -> Unit,
    tab: Tab? = null,
    motion: OfficialNavIconMotion? = null,
) {
    val colors = MaterialTheme.colorScheme
    // MD3E (Task 7b): 跑道胶囊选中进/出色走 fastEffects 缓动, 禁瞬时硬切。
    val containerColor by animateColorAsState(
        targetValue = if (selected) colors.primaryContainer else androidx.compose.ui.graphics.Color.Transparent,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "combinedRailContainer",
    )
    val iconColor by animateColorAsState(
        targetValue = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "combinedRailIcon",
    )
    // 上半"课表"永久固定(宽屏 currentTab 恒为右侧 tab), 只下半"从 tab"接专属动效。
    val tabDriver = tab?.let { motion?.driverFor(it.ordinal) }
    val tracker = tab?.let { motion?.pressTrackerFor(it.ordinal) }
    Column(
        modifier = Modifier
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .then(if (tracker != null) Modifier.observePressTracker(tracker) else Modifier)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .width(56.dp)
                .glassControl(shape = RoundedCornerShape(percent = 50), tint = containerColor)
                .clip(RoundedCornerShape(percent = 50))
                .background(containerColor)
                .padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier.size(28.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(scheduleIcon, contentDescription = "课表", tint = iconColor, modifier = Modifier.size(22.dp))
            }
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 10.dp),
                thickness = 0.5.dp,
                color = colors.onSurfaceVariant.copy(alpha = SleepyTheme.Alpha.hairline),
            )
            Box(
                modifier = Modifier.size(28.dp),
                contentAlignment = Alignment.Center,
            ) {
                NavPartIcon(driver = tabDriver, fallback = tabIcon, iconSize = 22.dp, tint = iconColor, contentDescription = "从 tab")
                if (tabShowUpdateDot) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(7.dp)
                            .background(colors.primary, androidx.compose.foundation.shape.CircleShape)
                    )
                }
            }
        }
    }
}

/**
 * Master-Detail 普通 rail 项 — 单图标 + 标准 NavigationRailItem 风格。
 * 用于"当前选中胶囊"以外的另两个 tab。
 */
@Composable
private fun PlainRailItem(
    selected: Boolean,
    tab: Tab,
    showUpdateDot: Boolean,
    onClick: () -> Unit,
    motion: OfficialNavIconMotion? = null,
) {
    // 按压跟踪挂整项(比图标 24dp 命中区大): 齿轮按住缓转, 其它 key 无消费者=零影响。
    val tracker = motion?.pressTrackerFor(tab.ordinal)
    NavigationRailItem(
        colors = NavigationRailItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = if (tracker != null) Modifier.observePressTracker(tracker) else Modifier,
        selected = selected,
        onClick = onClick,
        icon = { GlassNavigationIcon(tab, selected = selected, showUpdateDot = showUpdateDot, motion = motion) },
        label = { Text(stringResource(tab.labelRes)) },
    )
}

/**
 * 右半边内容 — 切换时只组合目标页, 避免两个重页面同时参与绘制。
 * 子页面跳转回调全部接到 navigator (避免空 lambda 让按钮"点不动")。
 */
@Composable
private fun RightHalfContent(
    currentTab: Tab,
    mainVm: ScheduleViewModel,
    navigator: SleepyNavigator,
    onTabletEditCourse: (CourseEntity) -> Unit,
    onTabletManualAdd: () -> Unit,
) {
    RightHalfTabContent(currentTab) { tab ->
        when (tab) {
            Tab.Today -> CompactTodayPane(
                onEditCourse = onTabletEditCourse,
                viewModel = mainVm,
            )
            Tab.Manage -> ManagementPage(
                onAddTable = { navigator.openAddTable() },
                onManualAdd = { navigator.openAddCourseEntry(mainVm.state.value.selectedTableId ?: 0L) },
                onEditCurrentTable = { navigator.openEditTable() },
                onOpenPeriodTables = { navigator.openPeriodTables() },
                onExportRequested = { navigator.openExport() },
                onOpenAllTables = { navigator.openAllTables() },
                viewModel = mainVm,
            )
            Tab.Mine -> MineScreen(
                viewModel = mainVm,
                onOpenAllTables = { navigator.openAllTables() },
                onOpenCourseList = { navigator.openCourseList() },
                onOpenPeriodTables = { navigator.openPeriodTables() },
                onOpenAppearance = { navigator.openAppearance() },
                onOpenScheduleDisplay = { navigator.openScheduleDisplay() },
                onOpenHoliday = { navigator.openHoliday() },
                onOpenBackup = { navigator.openBackup() },
                onOpenGeneral = { navigator.openGeneral() },
                onOpenWidgetSettings = { navigator.openWidgetSettings() },
                onOpenReminder = { navigator.openReminder() },
                onOpenAbout = { navigator.openAbout() },
            )
            else -> CompactTodayPane(
                onEditCourse = onTabletEditCourse,
                viewModel = mainVm,
            )
        }
    }
}

/** The right pane owns its background throughout the tab animation. */
@Composable
internal fun RightHalfTabContent(currentTab: Tab, content: @Composable (Tab) -> Unit) {
    SinglePageTabContent(targetState = currentTab) { tab ->
        content(tab)
    }
}
