package com.lingion.sleepy.ui.screen.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lingion.sleepy.R
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.ui.component.CourseDetailSheet
import com.lingion.sleepy.ui.component.SectionHead
import com.lingion.sleepy.ui.screen.schedule.ScheduleViewModel
import com.lingion.sleepy.ui.theme.SleepyTheme
import com.lingion.sleepy.ui.theme.noRippleClickable
import com.lingion.sleepy.util.AppPrefs
import com.lingion.sleepy.util.CourseColorUtil
import com.lingion.sleepy.util.CourseHueStore
import com.lingion.sleepy.util.DateUtils
import com.lingion.sleepy.util.TimeTableUtils
import com.lingion.sleepy.util.WeekDisplayStatus
import java.time.LocalDate
import com.lingion.sleepy.util.AppClock

@Composable
fun TodayScreen(
    onEditCourse: (CourseEntity) -> Unit = {},
    viewModel: ScheduleViewModel = viewModel(),
    // JVM 像素 golden 需要钉死日期 (Robolectric 无法回拨 System.currentTimeMillis);
    // 生产调用点不传 = 取当前日期。同款先例: FullWeekView.todayDate。
    today: LocalDate? = null,
) {
    // 不写成参数默认值: 默认值在本函数自身重组时会被沿用, 虚拟时钟或跨日后不会刷新
    @Suppress("NAME_SHADOWING")
    val today = today ?: LocalDate.now(AppClock)
    val state by viewModel.state.collectAsState()
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.LaunchedEffect(viewModel) {
        viewModel.refreshWeekDisplay()
    }
    androidx.compose.runtime.DisposableEffect(lifecycleOwner, viewModel) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                viewModel.refreshWeekDisplay()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val nearestTarget = state.todayDisplayContext
        ?.takeIf { it.status == WeekDisplayStatus.NEAREST_BUSY_DAY && it.today == today }
        ?.targetDate
    var showTodayOverride by remember(today, nearestTarget) { mutableStateOf(false) }
    val showingNearestBusyDay = nearestTarget != null && !showTodayOverride
    val displayDate = if (showingNearestBusyDay) nearestTarget else today
    // issue#44: 取课走反向查(补班日=sourceDate 的课, 放假日=无课), 未映射走自然星期
    val courseDate = state.courseDateFor(displayDate)
    val dayOfWeek = courseDate?.dayOfWeek?.value
    val actualWeek = state.currentTable?.let { DateUtils.currentWeek(it.startDate, courseDate ?: displayDate) } ?: state.currentWeek
    // 学期外感知: BEFORE_START/AFTER_END 时今日课不按周过滤展示
    val semesterStatus = state.currentTable?.let {
        DateUtils.semesterStatus(it.startDate, it.maxWeek, courseDate ?: displayDate)
    } ?: DateUtils.SemesterStatus.IN_RANGE
    val isOutOfSemester = semesterStatus != DateUtils.SemesterStatus.IN_RANGE
    // 今日页可能被测试/预览钉死到非系统日期；作息必须按正在展示的日期解析。
    val renderTj = state.effectiveTableFor(displayDate)?.timeJson
        ?.let(TimeTableUtils::sanitizeTimeJsonForDisplay)
        ?: state.effectiveCurrentTable?.timeJson
    val presentation = viewModel.presentationCache.today(state, displayDate)
    val todayCourses = presentation.courses

    // v7.10.10 今日页冲突分栏 — 与周视图同一引擎同一分组(weekLaneRows):
    // 冲突区域一行内并排分栏(栏间浅细竖线), 无冲突课整宽单行。
    // 用户报障 2026-09-10: 分组走时间域(带 timeJson), 时间零交集的 ownTime 课对
    // 不再因节点占位值相同被并成假冲突行。
    val laneRows = presentation.rows

    var selectedCourse by remember { mutableStateOf<CourseEntity?>(null) }

    // Dock 悬浮底栏: 滚动尾部多留 Dock 总高, 最后一项能滚到 Dock 上方(FAB 语义)
    val navExtra = com.lingion.sleepy.ui.component.LocalNavExtraBottomPadding.current
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp + navExtra
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            TodayHeader(
                date = displayDate,
                week = actualWeek,
                count = todayCourses.size,
                semesterStatus = semesterStatus,
                isNearestBusyDay = showingNearestBusyDay,
                canJumpToNearestBusyDay = nearestTarget != null && showTodayOverride,
                onBackToToday = { showTodayOverride = true },
                onShowNearestBusyDay = { showTodayOverride = false },
            )
        }

        if (state.hasPeriodConflict) {
            item {
                val context = LocalContext.current
                val msg = state.periodValidation?.errorMessage(context).orEmpty()
                PeriodConflictBanner(message = msg)
            }
        }

        if (todayCourses.isEmpty()) {
            item { EmptyToday(semesterStatus = semesterStatus) }
        } else {
            item {
                SectionHead(
                    title = stringResource(if (showingNearestBusyDay) R.string.schedule_nearest_busy_day else R.string.widget_today_label),
                    action = stringResource(R.string.n_periods, todayCourses.size)
                )
            }
            // v7.10.10 今日页冲突分栏 — 分组已提至 LazyColumn 外
            laneRows.forEach { row ->
                if (row.laneCount == 1) {
                    row.courses.forEach { course ->
                        item(key = course.id) {
                            TodayCourseCard(
                                course = course,
                                timeJson = renderTj,
                                onClick = { selectedCourse = course },
                                groupRows = presentation.groups[course.groupId].orEmpty()
                            )
                        }
                    }
                } else {
                    item(key = "conflict-${row.courses.first().id}") {
                        val laneGap = 6.dp
                        Row(
                            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(laneGap)
                        ) {
                            repeat(row.laneCount) { li ->
                                if (li > 0) {
                                    // 栏间浅细竖线 — 与周视图分栏同款
                                    Box(
                                        modifier = Modifier
                                            .width(0.5.dp)
                                            .fillMaxHeight()
                                            .background(
                                                MaterialTheme.colorScheme.onSurface.copy(alpha = SleepyTheme.Alpha.hairline)
                                            )
                                    )
                                }
                                val laneCourses = row.courses.filter { row.laneOf[it.id] == li }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    laneCourses.forEach { laneCourse ->
                                        TodayCourseCard(
                                            course = laneCourse,
                                            timeJson = renderTj,
                                            onClick = { selectedCourse = laneCourse },
                                            groupRows = presentation.groups[laneCourse.groupId].orEmpty()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 详情 Bottom Sheet — 与课表页同一组件同一交互
    CourseDetailSheet(
        course = selectedCourse,
        timeString = selectedCourse?.let { it.nodeString(LocalContext.current) },
        allCourses = todayCourses,
        timeJson = renderTj,
        onDismiss = { selectedCourse = null },
        onEdit = { course ->
            selectedCourse = null
            onEditCourse(course)
        }
    )
}

/**
 * 平板宽屏右栏(今日): 顶栏头卡 + 今日课程卡, 顶部对齐紧凑排布, 不留多余底部空白。
 * 与手机今日页同一数据源(mainVm: ScheduleViewModel)同一卡片组件, 共享状态实时同步。
 * 独立于 LazyColumn: 面板高度有限, 直接 Column 顺序铺(卡片数量=当日节次数, 天然装得下),
 * 超出交给外层 verticalScroll(与周网格同款策略)。
 */
@Composable
fun CompactTodayPane(
    onEditCourse: (CourseEntity) -> Unit = {},
    viewModel: ScheduleViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsState()
    val paneLifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.LaunchedEffect(viewModel) {
        viewModel.refreshWeekDisplay()
    }
    androidx.compose.runtime.DisposableEffect(paneLifecycleOwner, viewModel) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                viewModel.refreshWeekDisplay()
            }
        }
        paneLifecycleOwner.lifecycle.addObserver(observer)
        onDispose { paneLifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val today = LocalDate.now(AppClock)
    val nearestTarget = state.todayDisplayContext
        ?.takeIf { it.status == WeekDisplayStatus.NEAREST_BUSY_DAY && it.today == today }
        ?.targetDate
    var showTodayOverride by remember(today, nearestTarget) { mutableStateOf(false) }
    val showingNearestBusyDay = nearestTarget != null && !showTodayOverride
    val displayDate = if (showingNearestBusyDay) nearestTarget else today
    val courseDate = state.courseDateFor(displayDate)
    val dayOfWeek = courseDate?.dayOfWeek?.value
    val actualWeek = state.currentTable?.let { DateUtils.currentWeek(it.startDate, courseDate ?: displayDate) } ?: state.currentWeek
    val semesterStatus = state.currentTable?.let {
        DateUtils.semesterStatus(it.startDate, it.maxWeek, courseDate ?: displayDate)
    } ?: DateUtils.SemesterStatus.IN_RANGE
    val isOutOfSemester = semesterStatus != DateUtils.SemesterStatus.IN_RANGE
    val renderTj = state.effectiveTableFor(displayDate)?.timeJson
        ?.let(TimeTableUtils::sanitizeTimeJsonForDisplay)
        ?: state.effectiveCurrentTable?.timeJson
    val presentation = viewModel.presentationCache.today(state, displayDate)
    val todayCourses = presentation.courses
    val laneRows = presentation.rows
    val hueMap by CourseHueStore.hueMapFlow.collectAsState()

    var selectedCourse by remember { mutableStateOf<CourseEntity?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TodayHeader(
            date = displayDate,
            week = actualWeek,
            count = todayCourses.size,
            semesterStatus = semesterStatus,
            isNearestBusyDay = showingNearestBusyDay,
            canJumpToNearestBusyDay = nearestTarget != null && showTodayOverride,
            onBackToToday = { showTodayOverride = true },
            onShowNearestBusyDay = { showTodayOverride = false },
        )

        if (state.hasPeriodConflict) {
            val context = LocalContext.current
            val msg = state.periodValidation?.errorMessage(context).orEmpty()
            PeriodConflictBanner(message = msg)
        }

        if (todayCourses.isEmpty()) {
            EmptyToday(semesterStatus = semesterStatus)
        } else {
            SectionHead(
                title = stringResource(if (showingNearestBusyDay) R.string.schedule_nearest_busy_day else R.string.widget_today_label),
                action = stringResource(R.string.n_periods, todayCourses.size)
            )
            laneRows.forEach { row ->
                if (row.laneCount == 1) {
                    row.courses.forEach { course ->
                        TodayCourseCard(
                            course = course,
                            timeJson = renderTj,
                            onClick = { selectedCourse = course },
                            groupRows = presentation.groups[course.groupId].orEmpty(),
                            hueMap = hueMap
                        )
                    }
                } else {
                    val laneGap = 6.dp
                    val laneCoursesByLane = remember(row.courses, row.laneOf) {
                        row.courses.groupBy { row.laneOf[it.id] }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(laneGap)
                    ) {
                        repeat(row.laneCount) { li ->
                            if (li > 0) {
                                Box(
                                    modifier = Modifier
                                        .width(0.5.dp)
                                        .fillMaxHeight()
                                        .background(
                                            MaterialTheme.colorScheme.onSurface.copy(alpha = SleepyTheme.Alpha.hairline)
                                        )
                                )
                            }
                            val laneCourses = laneCoursesByLane[li].orEmpty()
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                laneCourses.forEach { laneCourse ->
                                    TodayCourseCard(
                                        course = laneCourse,
                                        timeJson = renderTj,
                                        onClick = { selectedCourse = laneCourse },
                                        groupRows = presentation.groups[laneCourse.groupId].orEmpty(),
                                        hueMap = hueMap
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    CourseDetailSheet(
        course = selectedCourse,
        timeString = selectedCourse?.let { it.nodeString(LocalContext.current) },
        allCourses = todayCourses,
        timeJson = renderTj,
        onDismiss = { selectedCourse = null },
        onEdit = { course ->
            selectedCourse = null
            onEditCourse(course)
        }
    )
}

@Composable
private fun TodayHeader(
    date: LocalDate,
    week: Int,
    count: Int,
    semesterStatus: DateUtils.SemesterStatus = DateUtils.SemesterStatus.IN_RANGE,
    isNearestBusyDay: Boolean = false,
    canJumpToNearestBusyDay: Boolean = false,
    onBackToToday: () -> Unit = {},
    onShowNearestBusyDay: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SleepyTheme.shapes.large)
            .background(colors.surfaceContainer)
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (isNearestBusyDay) {
                    stringResource(R.string.today_nearest_busy_day_banner, date.monthValue, date.dayOfMonth)
                } else {
                    stringResource(R.string.today_today)
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (isNearestBusyDay) colors.primary else colors.onSurfaceVariant,
                fontWeight = if (isNearestBusyDay) FontWeight.Medium else FontWeight.Normal,
            )
            if (isNearestBusyDay) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(colors.primaryContainer)
                        .noRippleClickable { onBackToToday() }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.today_back_to_today),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onPrimaryContainer,
                        fontWeight = FontWeight.Medium,
                    )
                }
            } else if (canJumpToNearestBusyDay) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(colors.secondaryContainer)
                        .noRippleClickable { onShowNearestBusyDay() }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.schedule_nearest_busy_day),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSecondaryContainer,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(SleepyTheme.Spacing.xs))
        Row(
            horizontalArrangement = Arrangement.spacedBy(SleepyTheme.Spacing.xs)
        ) {
            Text(
                text = stringResource(R.string.date_long_format, date.monthValue, date.dayOfMonth),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.onSurface,
                modifier = Modifier.alignByBaseline(),
            )
            Text(
                text = DateUtils.localizedDay(date.dayOfWeek.value, context),
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.alignByBaseline(),
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 学期外: 周次 chip 换学期状态, 不再显示误导性的"第 1 周"
            when (semesterStatus) {
                DateUtils.SemesterStatus.BEFORE_START ->
                    Stat(label = stringResource(R.string.semester_not_started), bg = colors.secondaryContainer, fg = colors.onSecondaryContainer)
                DateUtils.SemesterStatus.AFTER_END ->
                    Stat(label = stringResource(R.string.semester_ended), bg = colors.secondaryContainer, fg = colors.onSecondaryContainer)
                else ->
                    Stat(label = stringResource(R.string.schedule_current_week, week), bg = colors.primaryContainer, fg = colors.onPrimaryContainer)
            }
            Stat(
                label = if (count == 0) stringResource(R.string.no_course) else stringResource(R.string.n_course_periods, count),
                bg = colors.tertiaryContainer,
                fg = colors.onTertiaryContainer
            )
        }
    }
}

@Composable
private fun Stat(label: String, bg: Color, fg: Color) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
        color = fg,
        modifier = Modifier
            .clip(SleepyTheme.shapes.medium)
            .background(bg)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    )
}

@Composable
private fun EmptyToday(semesterStatus: DateUtils.SemesterStatus = DateUtils.SemesterStatus.IN_RANGE) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SleepyTheme.shapes.large)
            .background(colors.surfaceContainer)
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.Schedule,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(48.dp)
        )
        when (semesterStatus) {
            DateUtils.SemesterStatus.BEFORE_START -> {
                Text(
                    text = stringResource(R.string.semester_not_started),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface
                )
                Text(
                    text = stringResource(R.string.today_semester_out_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
            }
            DateUtils.SemesterStatus.AFTER_END -> {
                Text(
                    text = stringResource(R.string.semester_ended),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface
                )
                Text(
                    text = stringResource(R.string.today_semester_out_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
            }
            else -> {
                Text(
                    text = stringResource(R.string.schedule_no_course_today),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface
                )
                Text(
                    text = stringResource(R.string.today_no_course),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TodayCourseCard(
    course: CourseEntity,
    timeJson: String? = null,
    onClick: (() -> Unit)? = null,
    groupRows: List<CourseEntity> = listOf(course),
    hueMap: Map<String, Float>? = null,
) {
    val colors = MaterialTheme.colorScheme
    val palette = SleepyTheme.palette
    val context = LocalContext.current
    // 统一取色入口 — hue 源自动对齐 groupId（修复原 course.id%360 导致同门课多节次异色+三屏三色）
    // colorless 读取 AppPrefs course_colorless 独立开关
    // issue#22: 同名课程多地点 — 用 groupRows 传同 groupId 全行,支持 AUTO/CUSTOM 模式取色
    // spec §2.1: 派生档持久 hue（外部统一收集传入优先，未传回退内部订阅）
    val effectiveHueMap = hueMap ?: CourseHueStore.hueMapFlow.collectAsState().value
    val bg = CourseColorUtil.pickCourseColorComposeWithGroupRows(
        row = course,
        groupRows = groupRows,
        isDark = CourseColorUtil.isPaletteDark(palette),
        neutralColor = colors.secondaryContainer,
        colorless = AppPrefs.isCourseColorless(context),
        persistedHue = effectiveHueMap[course.groupId]
    )
    // 文字色亮度自适应（决策 D5-13）— 深色自定义课色上切白字，浅色底仍 onSurface
    val fg = CourseColorUtil.textColorOn(bg, CourseColorUtil.isPaletteDark(palette), colors.onSurface)
    val time = if (course.ownTime && course.startTime.isNotBlank() && course.endTime.isNotBlank()) {
        "${course.startTime}-${course.endTime}"
    } else {
        timeJson?.let { TimeTableUtils.courseTimeString(course.startNode, course.step, it) }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SleepyTheme.shapes.large)
            .background(bg)
            .then(if (onClick != null) Modifier.noRippleClickable(onClick = onClick) else Modifier)
            .padding(12.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 时间槽 — 固定宽度避免 "10:20-12:45" 被截断
        Column(
            modifier = Modifier.width(76.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = course.shortNodeString(context),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = fg
            )
            if (time != null) {
                Text(
                    text = time,
                    style = MaterialTheme.typography.labelSmall,
                    color = fg.copy(alpha = SleepyTheme.Alpha.highContent),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = course.courseName,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = fg,
                maxLines = 2
            )
            if (course.teacher.isNotBlank() || course.room.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                val meta = buildString {
                    if (course.teacher.isNotBlank()) append(course.teacher)
                    if (course.room.isNotBlank()) {
                        if (isNotEmpty()) append(" · ")
                        append(course.room)
                    }
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = fg.copy(alpha = SleepyTheme.Alpha.highContent)
                )
            }
        }
    }
}

@Composable
private fun PeriodConflictBanner(message: String) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SleepyTheme.shapes.large)
            .background(colors.errorContainer)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.Notifications,
            contentDescription = null,
            tint = colors.onErrorContainer,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = stringResource(R.string.period_conflict_detected_banner, message),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onErrorContainer
        )
    }
}

// findCourseTime 空函数已删（死代码清理: 注释自述被 TimeTableUtils.courseTimeString 取代, 全库零调用）。
// pickCourseColor / isPaletteDark / hslToColor 三函数已收敛至 util/CourseColorUtil.kt（决策 D3 单一事实来源）
