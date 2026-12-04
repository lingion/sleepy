package com.lingion.sleepy.ui.screen.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.*
import com.lingion.sleepy.ui.component.liquidglass.GlassTopAppBar as TopAppBar
import com.lingion.sleepy.ui.component.liquidglass.GlassIconButton as IconButton
import com.lingion.sleepy.ui.component.liquidglass.GlassButton as Button
import com.lingion.sleepy.ui.component.liquidglass.glassButtonShape
import com.lingion.sleepy.ui.component.liquidglass.GlassTonalButton as FilledTonalButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.R
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.ui.theme.SleepyTheme
import com.lingion.sleepy.ui.component.liquidglass.GlasmioIsolatedIconButton
import com.lingion.sleepy.ui.component.liquidglass.SleepyGlassActionButton
import com.lingion.sleepy.ui.component.liquidglass.glasmioChromeEnabled

/** A compact entry form sharing the full editor's draft and save/confirmation pipeline. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SingleOccurrenceCourseForm(
    courseName: String,
    onCourseNameChange: (String) -> Unit,
    alias: String,
    onAliasChange: (String) -> Unit,
    block: MeetingBlockDraft,
    groupSourceColorHex: String,
    scheduleSummary: String,
    validationMessages: List<String>,
    saving: Boolean,
    canSave: Boolean,
    onBack: () -> Unit,
    onSave: () -> Unit,
    onMore: () -> Unit,
    // 同名课程 (用户定令 2026-11-29): 课名与当前课表里已有的课同名时, 课名输入框下方出提示
    sameNameCourse: CourseEntity? = null,
    onModifyExisting: (CourseEntity) -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val keyboard = LocalSoftwareKeyboardController.current
    val nameFocus = remember { FocusRequester() }
    Scaffold(
        modifier = Modifier.imePadding().testTag("single-occurrence-form"),
        containerColor = colors.background,
        topBar = {
            TopAppBar(title = { Text(stringResource(R.string.occurrence_add_title)) },
                navigationIcon = {
                    if (glasmioChromeEnabled() && (!saving)) {
                        GlasmioIsolatedIconButton(icon = Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back), onClick = onBack, modifier = Modifier)
                    } else {
                    IconButton(onClick = onBack, enabled = !saving) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back))
                    }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.background,
                    titleContentColor = colors.onBackground,
                    navigationIconContentColor = colors.onBackground
                ))
        },
        bottomBar = {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SleepyGlassActionButton(onClick = { keyboard?.hide(); onSave() }, enabled = canSave && !saving,
                    modifier = Modifier.fillMaxWidth().testTag("single-occurrence-save"),
                    shape = glassButtonShape(SleepyTheme.Buttons.shape)) {
                    Text(stringResource(if (saving) R.string.occurrence_busy else R.string.save_course))
                }
                SleepyGlassActionButton(onClick = { keyboard?.hide(); onMore() }, enabled = !saving, tonal = true,
                    modifier = Modifier.fillMaxWidth().testTag("single-occurrence-more"),
                    shape = glassButtonShape(SleepyTheme.Buttons.shape)) {
                    Text(stringResource(R.string.occurrence_add_more))
                }
            }
        }
    ) { padding ->
        val glassScrollBehind = glasmioChromeEnabled()
        Column(
            if (glassScrollBehind) {
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = padding.calculateTopPadding() + 16.dp,
                    bottom = padding.calculateBottomPadding() + 16.dp,
                )
            } else {
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)
            }
        ) {
            Column(
                modifier = Modifier.fillMaxWidth()
                    .clip(SleepyTheme.shapes.extraLarge)
                    .background(colors.surfaceContainer)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(scheduleSummary.ifBlank { " " }, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                if (validationMessages.isNotEmpty()) {
                    Text(validationMessages.joinToString("\n"), color = colors.error)
                }
                SingleOccurrenceField(courseName, onCourseNameChange, stringResource(R.string.course_name_required),
                    "single-occurrence-name", enabled = !saving, modifier = Modifier.focusRequester(nameFocus))
                // 同名课程提示: 与完整编辑页一样, 永远紧跟课名输入框下方
                sameNameCourse?.let {
                    SameNameCoursePrompt(
                        onRename = { nameFocus.requestFocus() },
                        onModifyExisting = { onModifyExisting(it) }
                    )
                }
                SingleOccurrenceField(alias, onAliasChange, stringResource(R.string.course_alias),
                    "single-occurrence-alias", enabled = !saving)
                SingleOccurrenceField(block.teacherState, { block.teacherState = it }, stringResource(R.string.course_teacher),
                    "single-occurrence-teacher", enabled = !saving)
                SingleOccurrenceField(block.roomState, { block.roomState = it }, stringResource(R.string.course_room),
                    "single-occurrence-room", enabled = !saving)
                SingleOccurrenceField(block.noteState, { block.noteState = it }, stringResource(R.string.course_note),
                    "single-occurrence-note", enabled = !saving, multiline = true)
                ColorSection(block, groupSourceColorHex, enabled = !saving)
            }
        }
    }
}

@Composable
private fun SingleOccurrenceField(
    value: String, onValueChange: (String) -> Unit, label: String, tag: String,
    enabled: Boolean, multiline: Boolean = false, modifier: Modifier = Modifier,
) {
    TextField(value, onValueChange, label = { Text(label) }, enabled = enabled,
        singleLine = !multiline, minLines = if (multiline) 2 else 1,
        modifier = modifier.fillMaxWidth().testTag(tag),
        shape = SleepyTheme.fieldShape, colors = SleepyTheme.fieldColors())
}
