package com.lingion.sleepy.ui.screen.mine

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Class
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import com.lingion.sleepy.ui.component.liquidglass.GlassIconButton as IconButton
import com.lingion.sleepy.ui.component.liquidglass.GlasmioIsolatedIconButton
import com.lingion.sleepy.ui.component.liquidglass.glasmioChromeEnabled
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import com.lingion.sleepy.ui.component.liquidglass.GlassTopAppBar as TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lingion.sleepy.R
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.ui.screen.schedule.ScheduleViewModel
import com.lingion.sleepy.ui.theme.SleepyTheme
import com.lingion.sleepy.ui.component.liquidglass.FlClashGlassShape
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle

/**
 * 2026-09-21 用户令: 我的页「课程数」卡 → 新页, 列出当前课表所有课程(按课程名聚合)。
 * 与管理页不同: 这里以「课程组」为单位, 一个名字出现多次(同一课程多次上课安排)聚合为
 * 一张卡显示, 副标题注明「X 个上课安排」; 字段: 课程名 / 老师 / 教室 / 全部周次段。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourseListScreen(
    onBack: () -> Unit,
    viewModel: ScheduleViewModel = viewModel()
) {
    val state by viewModel.state.collectAsState()
    val colors = MaterialTheme.colorScheme

    val grouped = remember(state.courses) { groupCoursesForList(state.courses) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.course_list_title)) },
                navigationIcon = {
                    if (glasmioChromeEnabled()) {
                        GlasmioIsolatedIconButton(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), onBack)
                    } else {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.background,
                    titleContentColor = colors.onBackground,
                    navigationIconContentColor = colors.onBackground
                )
            )
        },
        containerColor = colors.background
    ) { padding ->
        if (grouped.isEmpty()) {
            // 空态: 当前课表无任何课程
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.course_list_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = padding.calculateTopPadding() + 8.dp,
                    bottom = padding.calculateBottomPadding() + 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 2026-10-26 用户定令: 删除「当前课表的全部课程」副标题行。
                // course_list_subtitle 键保留(六 locale 契约锁), 仅 UI 不再渲染。
                items(grouped) { group -> CourseGroupCard(group) }
            }
        }
    }
}

@Composable
private fun CourseGroupCard(group: CourseGroup) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(if (LocalUiStyle.current == UiStyle.LiquidGlass) FlClashGlassShape(26f) else SleepyTheme.shapes.large)
            .background(colors.surfaceContainer)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = group.name.ifBlank { stringResource(R.string.course_detail_title) },
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = colors.onSurface
        )
        if (group.hasSharedTeacherAndRoom) {
            TeacherAndRoom(group.rows.first())
        }
        Text(
            text = stringResource(R.string.course_list_arrangements, group.rows.size),
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant
        )
        Column(verticalArrangement = Arrangement.spacedBy(if (group.hasSharedTeacherAndRoom) 2.dp else 8.dp)) {
            group.rows.forEach { row ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    ArrangementRow(row)
                    if (!group.hasSharedTeacherAndRoom) {
                        Column(modifier = Modifier.padding(start = 16.dp)) { TeacherAndRoom(row) }
                    }
                }
            }
        }
    }
}

@Composable
private fun TeacherAndRoom(row: CourseEntity) {
    if (row.teacher.isNotBlank()) {
        MetaRow(icon = Icons.Outlined.Person, text = row.teacher.trim())
    }
    if (row.room.isNotBlank()) {
        MetaRow(icon = Icons.Outlined.LocationOn, text = row.room.trim())
    }
}

@Composable
private fun MetaRow(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            icon,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(14.dp)
        )
        Spacer(modifier = Modifier.size(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurface
        )
    }
}

@Composable
private fun ArrangementRow(row: CourseEntity) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val dayLabel = stringResource(
        when (row.day) {
            1 -> R.string.day_short_1
            2 -> R.string.day_short_2
            3 -> R.string.day_short_3
            4 -> R.string.day_short_4
            5 -> R.string.day_short_5
            6 -> R.string.day_short_6
            7 -> R.string.day_short_7
            else -> R.string.day_short_1
        }
    )
    val nodeLabel = row.shortNodeString(context)
    val weekRangeLabel = stringResource(R.string.course_week_range, nodeLabel, row.startWeek, row.endWeek)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Outlined.Class,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(12.dp)
        )
        Spacer(modifier = Modifier.size(4.dp))
        Text(
            text = "${dayLabel} · $weekRangeLabel",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant
        )
    }
}

internal data class CourseGroup(
    val name: String,
    val rows: List<CourseEntity>
) {
    val hasSharedTeacherAndRoom = rows.all { row ->
        row.teacher.trim() == rows.first().teacher.trim() && row.room.trim() == rows.first().room.trim()
    }
}

internal fun groupCoursesForList(courses: List<CourseEntity>): List<CourseGroup> =
    courses.groupBy { it.courseName.ifBlank { it.groupId } }
        .map { (name, rows) -> CourseGroup(name, rows) }
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
