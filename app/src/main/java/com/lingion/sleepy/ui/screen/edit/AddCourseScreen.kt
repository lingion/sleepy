package com.lingion.sleepy.ui.screen.edit

import com.lingion.sleepy.ui.theme.noRippleGlassClickable
import com.lingion.sleepy.util.AppPrefs

import com.lingion.sleepy.R
import com.lingion.sleepy.ui.component.ColorPickerDialog
import com.lingion.sleepy.ui.component.IntRangeSlider
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Close
import com.lingion.sleepy.ui.component.liquidglass.GlassAlertDialog as AlertDialog
import com.lingion.sleepy.ui.component.liquidglass.GlassButton as Button
import com.lingion.sleepy.ui.component.liquidglass.glassButtonShape
import com.lingion.sleepy.ui.component.liquidglass.GlassTonalButton as FilledTonalButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import com.lingion.sleepy.ui.component.liquidglass.GlassIconButton as IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextField
import androidx.compose.material3.Scaffold
import com.lingion.sleepy.ui.component.liquidglass.GlassSwitch as Switch
import androidx.compose.material3.Text
import com.lingion.sleepy.ui.component.liquidglass.GlassTextButton as TextButton
import com.lingion.sleepy.ui.component.liquidglass.GlassTopAppBar as TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.encodeSelectedWeeks
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.data.repository.importNameKey
import com.lingion.sleepy.ui.screen.schedule.ScheduleViewModel
import com.lingion.sleepy.ui.component.SegmentedSwitcher
import com.lingion.sleepy.ui.component.TimePickerField
import com.lingion.sleepy.ui.component.AccordionHeader
import com.lingion.sleepy.ui.component.AccordionContent
import com.lingion.sleepy.ui.component.liquidglass.LocalGlassHost
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.SleepyTheme
import com.lingion.sleepy.ui.theme.UiStyle
import com.lingion.sleepy.util.CourseColorUtil
import com.lingion.sleepy.util.DateUtils
import com.lingion.sleepy.util.TimeTableUtils
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.time.LocalTime
import com.lingion.sleepy.ui.component.liquidglass.GlasmioIsolatedIconButton
import com.lingion.sleepy.ui.component.liquidglass.SleepyGlassActionButton
import com.lingion.sleepy.ui.component.liquidglass.glasmioChromeEnabled
import com.lingion.sleepy.ui.component.liquidglass.FlClashGlassShape
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit

/** issue#23 逐卡: UI 工作副本 — 卡片勾「非常规节次」新建槽位时暂存,
 *  落库前不污染 timeJson, 保存时串接 [TimeTableUtils.insertEdgeNode] 一次性写回。
 *  ownerBlockId = 创建它的卡片 id, 卡片取消勾选且无他卡引用时回收暂存项。 */
internal data class PendingEdgeInsert(
    val edgeClass: TimeTableUtils.EdgeClass,
    /** 用户所点的候选编号 — 暂存期编号簿记, 落库仍由 insertEdgeNode 按序分配 */
    val node: Int = 0,
    val start: String,
    val end: String,
    val ownerBlockId: Int = 0
)

/** issue#23 逐卡: 已有槽位默认时间编辑 — 保存时串接 [TimeTableUtils.updateEdgeNodeTimes]
 *  写回课表, 全局生效于所有引用该槽位的课程。 */
internal data class EdgeSlotEdit(
    val node: Int,
    val start: String,
    val end: String
)

/** issue#23 逐卡: 「新建槽位」确认弹层的目标 — 哪张卡片选择了哪个候选 */
private data class NewSlotTarget(
    val block: MeetingBlockDraft,
    val candidate: TimeTableUtils.EdgeCandidate
)

/** issue#23 逐卡: 已有槽位默认时间编辑弹层的目标 */
internal data class SlotEditTarget(
    val node: Int,
    val start: String,
    val end: String
)

internal class MeetingBlockDraft(
    val id: Int,
    /** 源 CourseEntity id 列表 — groupSlotsForEdit 切出的同组所有行, 用于按 PK 唯一匹配
     *  editingCourse.id (单凭 day+startNode 模糊, 跨组 step/ownTime/week/room 歧义)。 */
    val sourceIds: List<Long> = emptyList(),
    val days: androidx.compose.runtime.snapshots.SnapshotStateList<Int>,
    startNode: Int,
    step: Int,
    startTime: String,
    endTime: String,
    isIrregularNode: Boolean = false,
    selectedEdgeNode: Int = 0,
    isIrregularTime: Boolean = false,
    startWeek: Int = 1,
    endWeek: Int = 16,
    weekType: Int = 0,
    /** 按周次模式 (weekType=3) 的显式周集合, 取值 1..maxWeek; 其余模式忽略。 */
    selectedWeeks: Set<Int> = emptySet(),
    room: String = "",
    teacher: String = "",
    note: String = "",
    color: String = "",
    colorMode: Int = com.lingion.sleepy.data.entity.CourseColorMode.GROUP,
    val fixedDate: String? = null,
    /** 滑杆原位置幽灵占位 (需求 2026-10-28): 打开页面时的原值快照, val 不可变、
     *  不随拖动更新 — 与上面被 mutableStateOf 遮蔽的可变参数区分。新卡/新建不传
     *  (null = 无原值 = 永不画幽灵); 构造默认值 (step=2、1..16 周) 属"新默认",
     *  不是原值, 所以这里必须保持 null 而不是镜像那些默认。 */
    val initialStartNode: Int? = null,
    val initialStep: Int? = null,
    val initialStartWeek: Int? = null,
    val initialEndWeek: Int? = null,
    /** 整卡折叠态 (用户定令 2026-11-09): 编辑页所有时段卡默认全收起, 一次只展开
     *  命中/新建的那张。收起态保留 标题+摘要+星期+标准节次滑杆, 其余进 AnimatedVisibility。 */
    expanded: Boolean = false,
) {
    var startNode by mutableStateOf(startNode)
    var step by mutableStateOf(step)
    var startTime by mutableStateOf(startTime)
    var endTime by mutableStateOf(endTime)
    /** issue#23 §2.4 B 规则: 持续时长(分钟)文本 — 改起止重算, 改时长反推结束 */
    var durationText by mutableStateOf("")
    var startWeek by mutableStateOf(startWeek)
    var endWeek by mutableStateOf(endWeek)
    var weekType by mutableStateOf(weekType)
    /** 按周次显式选中的周; 为空且处于按周次时从起止周派生, 旧数据打开即有选中。 */
    var selectedWeeks by mutableStateOf(
        if (selectedWeeks.isEmpty() && weekType == 3) (startWeek..endWeek).toSet() else selectedWeeks
    )
    var roomState by mutableStateOf(room)
    var teacherState by mutableStateOf(teacher)
    var noteState by mutableStateOf(note)
    var colorState by mutableStateOf(color)
    var colorModeState by mutableStateOf(colorMode)
    /** issue#23 逐卡: 绑定边缘槽位 (0/-1/N+1…); true 时位置=selectedEdgeNode, step 锁 1 */
    var isIrregularNode by mutableStateOf(isIrregularNode)
    var selectedEdgeNode by mutableIntStateOf(selectedEdgeNode)
    /** issue#23 逐卡: 本卡覆盖起止时间 (与落库 ownTime 同值, §5 契约) */
    var isIrregularTime by mutableStateOf(isIrregularTime)
    /** 非常规选项折叠栏: 编辑已启用任一非常规项的卡时自动展开, 否则默认收起 (普通课程主路径不被"非常规"字样干扰) */
    var irregularOptionsExpanded by mutableStateOf(isIrregularNode || isIrregularTime)
    /** 整卡折叠态 (用户定令 2026-11-09): 默认值由构造参数决定 — 编辑页回填卡=false (全收起),
     *  新建首卡/「新增时段」新卡=true (用户进来就是要填这张)。跳转 effect 命中后置 true。 */
    var expanded by mutableStateOf(expanded)

    /** 新建出来的卡刚建好时保存会写出的行。null 表示这张卡一建出来就算用户填的内容 (回填出来的卡、
     *  从空格子点进来的卡)。「在同名课程基础上修改」靠它认出没动过的空白卡, 这样的卡不带进已有的课。 */
    var blankRows: List<CourseEntity>? = null

    /** §3.3 契约: 本卡生效起止 = 覆盖值 / 槽位默认 / 标准节次时间, 单一出口 */
    fun effectiveRange(timeJson: String): Pair<String, String>? =
        TimeTableUtils.effectiveCourseTime(
            isIrregularTime = isIrregularTime,
            startTime = startTime,
            endTime = endTime,
            startNode = if (isIrregularNode) selectedEdgeNode else startNode,
            step = if (isIrregularNode) 1 else step,
            timeJson = timeJson
        )
}

private data class ValidationIssue(
    val blockId: Int?,
    val message: String
)

data class InitialCourseSlot(val tableId: Long, val week: Int, val day: Int, val node: Int, val step: Int = 1)

/** 新建页还没有转成任何一门已有课程的编辑页时, 编辑器用的 key (真实课程 id 从 1 起, 不会撞) */
private const val NEW_COURSE_KEY = -1L

/** 「在同名课程基础上修改」从新建页带进编辑页的草稿: 填过的时段卡 (没动过的空白卡不带)、组色草稿、
 *  待落库的槽位新建与默认时间修改 (前者按发起的卡片编号记归属, 所以卡片原样带过去, 编号不变)。 */
internal class CarriedDraft(
    val blocks: List<MeetingBlockDraft>,
    val groupColorHex: String?,
    val edgeInserts: List<PendingEdgeInsert>,
    val edgeEdits: List<EdgeSlotEdit>
)

private class AdoptedCourse(val course: CourseEntity, val draft: CarriedDraft)

@Composable
fun AddCourseScreen(
    onBack: () -> Unit,
    onSaved: () -> Unit,
    editingCourse: CourseEntity? = null,
    initialSlot: InitialCourseSlot? = null,
    viewModel: ScheduleViewModel = viewModel()
) {
    // 同名课程 (用户定令 2026-11-29): 新建页上点「在同名课程基础上修改」, 本页就地转成那门课的编辑页。
    // 换 key 等于把编辑器整个重建: 页面状态从零开始 (课名、别名取那门课的), 只带回带过去的草稿。
    var adopted by remember { mutableStateOf<AdoptedCourse?>(null) }
    val editing = editingCourse ?: adopted?.course
    key(editing?.id ?: NEW_COURSE_KEY) {
        CourseEditor(
            onBack = onBack,
            onSaved = onSaved,
            editingCourse = editing,
            carried = adopted?.draft,
            initialSlot = initialSlot,
            viewModel = viewModel,
            onAdoptExisting = { course, draft -> adopted = AdoptedCourse(course, draft) }
        )
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun CourseEditor(
    onBack: () -> Unit,
    onSaved: () -> Unit,
    editingCourse: CourseEntity?,
    carried: CarriedDraft?,
    initialSlot: InitialCourseSlot?,
    viewModel: ScheduleViewModel,
    onAdoptExisting: (CourseEntity, CarriedDraft) -> Unit
) {
    val state by viewModel.state.collectAsState()
    val carriedBlocks = carried?.blocks.orEmpty()
    val colors = MaterialTheme.colorScheme
    val nativeActions = LocalUiStyle.current == UiStyle.LiquidGlass && LocalGlassHost.current != null
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // 节次时间域必须读取水合表; 绑定独立作息表时兼容列可能已过期。
    val currentTable = state.effectiveCurrentTable
    val fieldShape = SleepyTheme.fieldShape
    val fieldColors = SleepyTheme.fieldColors()
    var showFullEditor by remember(initialSlot, editingCourse?.id) {
        mutableStateOf(initialSlot == null || editingCourse != null)
    }

    // issue#23 逐卡: 待落库的新建槽位 / 已有槽位默认时间编辑 — UI 工作副本,
    // 落库前不污染 timeJson; 保存时串接 insertEdgeNode / updateEdgeNodeTimes 后一次性 updateTable。
    // 从新建页转过来时, 那边暂存的槽位一起带过来
    val pendingEdgeInserts = remember(editingCourse?.id) {
        mutableStateListOf<PendingEdgeInsert>().apply { addAll(carried?.edgeInserts.orEmpty()) }
    }
    val pendingEdgeEdits = remember(editingCourse?.id) {
        mutableStateListOf<EdgeSlotEdit>().apply { addAll(carried?.edgeEdits.orEmpty()) }
    }

    // issue#9/issue#23: 生效时间表 = 课表 timeJson + 本次会话暂存的新建槽位 + 槽位时间编辑。
    // 候选集合/槽位时间展示/校验/落库全部以它为唯一依据。
    val effectiveTimeJson = run {
        val base = currentTable?.timeJson ?: TimeTableUtils.DEFAULT_TIME_JSON
        val withInserts = pendingEdgeInserts.fold(base) { json, insert ->
            TimeTableUtils.insertEdgeNode(json, insert.edgeClass, insert.start, insert.end)
        }
        pendingEdgeEdits.fold(withInserts) { json, edit ->
            TimeTableUtils.updateEdgeNodeTimes(json, edit.node, edit.start, edit.end)
        }
    }
    // 标准 1..N 连续节次上界 — 标准卡片 startNode/step 的取值范围
    val maxStd = remember(effectiveTimeJson) { TimeTableUtils.maxStandardNode(effectiveTimeJson) }
    // 周次上界 — 与课表网格同源 (table.maxWeek, EditTableScreen「总周数」可调 1..999);
    // 无表回退 30 (app 全局周数不变式: Xiaoai/JW 导入均封顶 1..30)
    val maxWeek = currentTable?.maxWeek?.coerceIn(1, 30) ?: 30

    var courseName by remember(editingCourse?.id) { mutableStateOf(editingCourse?.courseName ?: "") }
    // issue#26: 课程别名(可选) — 空串 = 处处显示原名; 组级属性, 编辑页保存时整组覆盖
    var courseAlias by remember(editingCourse?.id) { mutableStateOf(editingCourse?.alias ?: "") }
    // issue#22: teacher/room/note/color/colorMode 已下沉到 MeetingBlockDraft(每个时段独立编辑)
    var startWeek by remember(editingCourse?.id) { mutableIntStateOf(editingCourse?.startWeek ?: initialSlot?.week ?: 1) }
    var endWeek by remember(editingCourse?.id) { mutableIntStateOf(editingCourse?.endWeek ?: initialSlot?.week ?: 16) }
    var validationIssues by remember { mutableStateOf<List<ValidationIssue>>(emptyList()) }
    // issue#23 逐卡: 三个弹层目标 — 顶层持状态, 内容按卡片渲染
    var edgePickTarget by remember { mutableStateOf<MeetingBlockDraft?>(null) }
    var newSlotTarget by remember { mutableStateOf<NewSlotTarget?>(null) }
    var slotEditTarget by remember { mutableStateOf<SlotEditTarget?>(null) }
    // 颜色选择器改为按 block 持有状态(每节次独立弹窗) — 删除顶层 showColorPicker
    // v7.10.16u: 保存时冲突明细(非阻塞) — 弹窗完整列出撞车细节, 用户「仍然保存」放行
    val saveDialogs = remember(context) { OccurrenceSaveDialogs(context) }
    var saving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }
    // 改组色弹层状态(issue#22 spec §6.2 恢复): 编辑模式才有组色源, 新建模式无组
    var showGroupColorPicker by remember { mutableStateOf(false) }
    // 已落库的组色源色值: 同组 colorMode=GROUP 中 id 最小行的 color。
    // 编辑回填 LaunchedEffect 里更新;新建模式恒空串(显示"自动(黄金角)")
    var savedGroupColorHex by remember { mutableStateOf("") }
    // 改组色草稿(用户报障 2026-11-28: 改了组色点保存不生效, 不保存直接退出反而生效)。
    // 组色和课程名、地点一样是编辑页的草稿: 确认后只进内存, 点保存时随整组草稿一起落库,
    // 不保存直接退出就丢弃。此前是确认即写库, 保存时各时段卡还带着旧色, 又把旧色写了回去。
    // 新建课程页同理: 确认后进草稿, 创建课程时写入。
    // 从新建页转进来时, 初值是那边选过的组色草稿。
    var draftGroupColorHex by remember(editingCourse?.id) { mutableStateOf(carried?.groupColorHex) }
    // 组色源色值 — UI 显示 + 改组色弹层初值: 有草稿显示草稿, 否则显示已落库的组色。
    val groupSourceColorHex = draftGroupColorHex ?: savedGroupColorHex
    // 改组色两段式: 先在调色盘选色并暂存, 再弹确认对话框(spec §6.3"组色会影响本组所有跟随组色的节次"),
    // 确认后进草稿
    var pendingGroupColorHex by remember { mutableStateOf<String?>(null) }

    // 带着草稿转进来时, 带过来的时段卡先排在占位卡后面; 本课的时段回填完成后,
    // 它们跟着排回已有时段的后面 (见下面的回填 effect)
    val meetingBlocks = remember(editingCourse?.id) {
        mutableStateListOf(initialMeetingBlock(editingCourse, freshBlockId(carriedBlocks)).apply {
            if (editingCourse == null && initialSlot != null) {
                days.clear(); days.add(initialSlot.day)
                this.startWeek = initialSlot.week; this.endWeek = initialSlot.week
                startNode = initialSlot.node; step = initialSlot.step
                isIrregularNode = initialSlot.node < 1 || initialSlot.node > maxStd
                selectedEdgeNode = initialSlot.node
            } else if (editingCourse == null) {
                // 从「添加课程」进来的空白卡: 记下它刚建出来的样子
                blankRows = savedRowsOf(this)
            }
        }).apply { addAll(carriedBlocks) }
    }

    // 用户从周/网格/今日视图点开某门课 → 编辑页要自动落到那颗胶囊所在时段卡。
    // 同一门课可能挂 N 个时段(groupSlotsForEdit 切块), 默认顺序是 HashMap 迭代序 —
    // 没有这一跳, 用户在 100+ 块里要手翻很久。
    val listState = rememberLazyListState()

    // 落地守卫 (见下方 effect): 记「已经落到过的那张卡」的对象身份, 同一张卡不重复展开和滚动
    var autoExpandedBlock by remember(editingCourse?.id) { mutableStateOf<MeetingBlockDraft?>(null) }
    // 回填完成的次数。本课只有一个时段时回填前后卡数不变, 落地 effect 不能只靠卡数知道回填结束了
    var backfills by remember(editingCourse?.id) { mutableIntStateOf(0) }

    // 编辑模式：查同 groupId 全部课程，按时段分组回填多个 block (issue#22 分组规则不变)
    LaunchedEffect(editingCourse?.groupId) {
        val eg = editingCourse
        if (eg != null && eg.groupId.isNotBlank()) {
            val tid = state.selectedTableId ?: return@LaunchedEffect
            val groupCourses = SleepyApp.get().repository.getGroupCourses(tid, eg.groupId)
            if (groupCourses.isNotEmpty()) {
                // 组色源: 同组 colorMode=GROUP 中 id 最小行的 color (CourseColorUtil 单点)
                savedGroupColorHex = CourseColorUtil.groupSourceColorHex(groupCourses)
                val slots = groupSlotsForEdit(groupCourses)
                meetingBlocks.clear()
                // 带过来的卡保留原来的编号, 本课回填出来的卡接着它们往下编, 编号不重复
                var bid = freshBlockId(carriedBlocks)
                // issue#23 §4.3: startNode 落在边缘槽位 → 点亮该卡「非常规节次」;
                // ownTime=true → 点亮「非常规时间」并预填课程起止 (旧 ByClock 并入此开关)
                val edgeNodes = TimeTableUtils.parseTimeSlotRows(
                    currentTable?.timeJson ?: TimeTableUtils.DEFAULT_TIME_JSON
                ).filter { it.edgeClass != null }.map { it.node }.toSet()
                for (courses in slots) {
                    val first = courses.first()
                    val isEdge = first.startNode in edgeNodes
                    meetingBlocks.add(MeetingBlockDraft(
                        id = bid++,
                        sourceIds = courses.map { it.id },
                        days = androidx.compose.runtime.mutableStateListOf<Int>().apply {
                            addAll(courses.map { it.day }.distinct().sorted())
                        },
                        startNode = first.startNode,
                        step = first.step,
                        startTime = first.startTime.ifBlank { "08:00" },
                        endTime = first.endTime.ifBlank { "09:40" },
                        isIrregularNode = isEdge,
                        selectedEdgeNode = if (isEdge) first.startNode else 0,
                        isIrregularTime = first.ownTime,
                        startWeek = first.startWeek,
                        endWeek = first.endWeek,
                        weekType = first.type,
                        selectedWeeks = first.explicitWeeks() ?: emptySet(),
                        room = first.room,
                        teacher = first.teacher,
                        note = first.note,
                        color = first.color,
                        fixedDate = first.fixedDate,
                        colorMode = first.colorMode,
                        initialStartNode = first.startNode,
                        initialStep = first.step,
                        initialStartWeek = first.startWeek,
                        initialEndWeek = first.endWeek,
                    ))
                    // §2.4: 覆盖时间的卡补派生时长文本
                    val b = meetingBlocks.last()
                    if (b.isIrregularTime) {
                        b.durationText = minutesBetween(b.startTime, b.endTime)?.toString() ?: ""
                    }
                }
                // 带过来的时段卡刚才跟着 clear 一起没了: 排回本课已有的时段之后。
                // 落地守卫清一下, 下面的 effect 会按它的新位置重新落到这张卡上
                if (carriedBlocks.isNotEmpty()) {
                    autoExpandedBlock = null
                    meetingBlocks.addAll(carriedBlocks)
                }
                // 回填出来的卡是新对象, 落地 effect 要重新落到它上面。
                // 本课只有一个时段时回填前后卡数不变, 所以不靠卡数, 单独记一笔
                backfills++
            }
        }
    }

    // 用户点开课程胶囊 → editingCourse 即那颗胶囊, PK 唯一确定一个时段卡。
    // meetingBlocks 异步填充(group 加载完成时 size 跳变), 用 size 当 key 等待一次即可;
    // v2(用户报障 2026-10-08): 单靠 day+startNode 模糊 — 跨组 (step / ownTime /
    // weekRange / room / teacher) 任意一维不同的两组可共享 (day, startNode),
    // indexOfFirst 命中错组。改用 editingCourse.id in block.sourceIds (CourseEntity
    // 主键唯一, 块里记下 groupSlotsForEdit 切出的同组所有行 id)。
    // v3(用户报障 2026-10-08): targetIdx>=0 才滚 — 即使 idx=0, "基础信息"header
    // 也占用屏幕空间, 第一个时段块在 header 下方不可见, 必须滚。
    // v4(用户定令 2026-11-09): 命中卡默认展开, 其余保持折叠。守卫记"块对象身份"
    // 而非 course id — group 回填会 clear+重建块(对象换了, 必须再展开再滚),
    // 而用户手动收起后新增时段触发的 size 跳变块对象不变, 不得把收起的卡强行撑开。
    // 带着草稿从新建页转进来时, 落的是带过来的第一张卡, 不是点进来的那一行 (见 landingBlockIndex)。
    // v5: 回填完成的次数也当 key。本课只有一个时段时回填前后卡数不变 (占位卡换成回填出来的那张),
    // 只看卡数不会重新落地: 打开的课是收起的, 守卫还指着换掉的占位卡, 用户新增时段时它被撑开。
    LaunchedEffect(editingCourse?.id, meetingBlocks.size, backfills) {
        val targetIdx = landingBlockIndex(meetingBlocks, carried, editingCourse)
        if (targetIdx >= 0) {
            if (autoExpandedBlock !== meetingBlocks[targetIdx]) {
                autoExpandedBlock = meetingBlocks[targetIdx]
                meetingBlocks[targetIdx].expanded = true
                // LazyColumn 前面有 Spacer、基础信息、周次范围、时段标题 4 个 item；
                // targetIdx 是 meetingBlocks 下标，不能直接当 LazyColumn 下标。
                val headerItemCount = 4 + if (validationIssues.isNotEmpty()) 1 else 0
                listState.animateScrollToItem(headerItemCount + targetIdx)
            }
        }
    }

    // 同名课程 (用户定令 2026-11-29): 新建课程时课名与当前课表里已有的课同名, 不再直接创建
    // 另一门同名课。课名下面出红字提示, 只给「改名」和「在同名课程基础上修改」两条路。
    // 同名时「创建课程」不可点 (见 canSave, 两个保存按钮都受它管); 编辑已有课程时不查 (editingCourse 非空)。
    val sameNameCourse = remember(courseName, state.courses) {
        if (editingCourse == null) findSameNameCourse(state.courses, courseName) else null
    }
    val nameFocus = remember(editingCourse?.id) { FocusRequester() }
    val canSave = courseName.isNotBlank() && meetingBlocks.isNotEmpty() && sameNameCourse == null

    /** 「在同名课程基础上修改」: 本页填过的时段、组色草稿、暂存的槽位一起带过去, 页面转成那门课的编辑页。 */
    fun adoptExisting(existing: CourseEntity) {
        onAdoptExisting(
            existing,
            CarriedDraft(
                // 没动过的空白卡不算填过的时段, 不带过去
                blocks = meetingBlocks.filterNot(::isUntouchedBlankCard),
                groupColorHex = draftGroupColorHex,
                edgeInserts = pendingEdgeInserts.toList(),
                edgeEdits = pendingEdgeEdits.toList()
            )
        )
    }

    // 星期名(1=周一..7=周日), 冲突明细文案取用;模板在此取(stringResource 不能进协程)
    val dayNames = context.resources.getStringArray(R.array.day_names)
    val conflictTemplate = stringResource(R.string.conflict_detail_line)

    fun performSave() {
        if (saving) return
        validationIssues = validateCourseDraft(courseName, meetingBlocks, startWeek, endWeek, effectiveTimeJson, context)
        if (validationIssues.isNotEmpty()) return
        val tid = state.selectedTableId
        if (initialSlot != null && tid != initialSlot.tableId) {
            saveError = context.getString(R.string.occurrence_table_changed)
            return
        }
        val groupId = editingCourse?.groupId ?: java.util.UUID.randomUUID().toString()
        val draftTimeJson = effectiveTimeJson
        // 编辑已有课程时, 「跟随组色却没有颜色值」的行 (这次新增的时段) 补上已落库的组色,
        // 与页面上给这张卡预览的颜色一致; 若本次草稿显式改了组色(含重置为自动 ""), 则不回填旧落库组色。
        val savedFollowColorHex = if (editingCourse != null && draftGroupColorHex == null) {
            savedGroupColorHex.takeIf { CourseColorUtil.hasCustomColorHex(it) }
        } else null
        val drafts = applySavedGroupColorToUncoloredRows(applyGroupColorDraft(meetingBlocks.flatMap { block ->
            block.days.sorted().map { day ->
                val row = buildCourseEntity(tid ?: 0, groupId, courseName.trim(), block, day, courseAlias.trim(), draftTimeJson)
                // Existing fixed-date blocks remain fixed after ordinary group editing.
                if (block.fixedDate != null && currentTable != null) {
                    if (block.startWeek != block.endWeek || block.days.size != 1) {
                        saveError = context.getString(R.string.occurrence_fixed_single_day)
                        return
                    }
                    row.copy(fixedDate = DateUtils.dateOfWeek(currentTable.startDate, block.startWeek, day).toString())
                } else row
            }
        }, draftGroupColorHex), savedFollowColorHex)
        saving = true
        saveError = null
        scope.launch {
            try {
                val repo = SleepyApp.get().repository
                val tableId = tid ?: viewModel.createEmptyTable()
                val base = currentTable ?: repo.getTable(tableId) ?: return@launch
                val table = base.copy(timeJson = draftTimeJson)
                val transfers = AppPrefs.getHolidayTransfers(context, tableId)
                val snapshot = repo.getCourses(tableId)
                val fixedDrafts = drafts.map { it.copy(tableId = tableId) }
                // Group edits preserve existing transfer semantics. New schedules ask about each affected date.
                val resolved = if (editingCourse == null) saveDialogs.destinations(fixedDrafts, table, transfers) ?: return@launch
                    else fixedDrafts
                val existing = snapshot.filter { it.groupId != editingCourse?.groupId }
                val details = com.lingion.sleepy.util.CourseOccurrences.conflictDetails(
                    resolved, existing, table, transfers, dayNames, conflictTemplate
                )
                if (!saveDialogs.confirmConflicts(details)) return@launch
                if (repo.saveCourseDraft(resolved, editingCourse?.groupId, snapshot, base, draftTimeJson, transfers)) onSaved()
                else saveError = context.getString(R.string.occurrence_draft_stale)
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled
            } catch (e: Exception) { saveError = e.message ?: context.getString(R.string.occurrence_save_failed)
            } finally { saving = false }
        }
    }
    OccurrenceSaveDialogHost(saveDialogs)
    saveError?.let { message ->
        AlertDialog(onDismissRequest = { saveError = null }, title = { Text(context.getString(R.string.occurrence_save_error_title)) },
            text = { Text(message) }, confirmButton = {
                com.lingion.sleepy.ui.component.DialogActionButtons(
                    confirmText = stringResource(R.string.ok), onConfirm = { saveError = null }
                )
            })
    }

    // ── 改组色弹层(issue#22 spec §6.2/§6.3 恢复): 调色盘 + 全组影响确认 ──
    // 编辑模式和新建模式都会弹(基础信息卡的「改组色」按钮两种模式下都在),
    // 确认后都进草稿, 保存或创建课程时写入跟随组色的行。
    if (showGroupColorPicker) {
        ColorPickerDialog(
            initialHex = groupSourceColorHex.ifBlank { "#FF6750A4" },
            onConfirm = { hex ->
                showGroupColorPicker = false
                pendingGroupColorHex = hex
            },
            onDismiss = { showGroupColorPicker = false }
        )
    }
    pendingGroupColorHex?.let { hex ->
        val groupColorActions: @Composable () -> Unit = {
            com.lingion.sleepy.ui.component.DialogActionButtons(
                confirmText = stringResource(R.string.action_confirm),
                onConfirm = {
                    pendingGroupColorHex = null
                    // 只进草稿, 不写库: 点保存课程时随整组草稿一起落库(见 applyGroupColorDraft),
                    // 不保存直接退出就丢弃。编辑已有课程和新建课程一样处理。
                    draftGroupColorHex = hex
                },
                dismissText = stringResource(R.string.cancel),
                onDismiss = { pendingGroupColorHex = null }
            )
        }
        AlertDialog(
            onDismissRequest = { pendingGroupColorHex = null },
            title = { Text(stringResource(R.string.group_color_confirm_title)) },
            confirmButton = { if (nativeActions) groupColorActions() },
            dismissButton = {},
            // 2026-09-16 用户: 裸 TextButton 无边界无色块 — 统一色块按钮行
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GroupColorSwatch(hex = hex)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (CourseColorUtil.hasCustomColorHex(hex)) hex else stringResource(R.string.color_group_auto),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Text(stringResource(R.string.group_color_confirm_msg), style = MaterialTheme.typography.bodySmall)
                    if (!nativeActions) {
                        Spacer(modifier = Modifier.height(12.dp))
                        groupColorActions()
                    }
                }
            }
        )
    }

    // ── issue#23 逐卡: 候选弹层 / 新建槽位弹窗 / 槽位默认时间编辑弹窗 ──
    edgePickTarget?.let { target ->
        EdgeCandidatePickerDialog(
            candidates = TimeTableUtils.edgeCandidates(effectiveTimeJson),
            onPickExisting = { node ->
                target.isIrregularNode = true
                target.selectedEdgeNode = node
                edgePickTarget = null
            },
            onPickNew = { candidate ->
                edgePickTarget = null
                newSlotTarget = NewSlotTarget(target, candidate)
            },
            onDismiss = { edgePickTarget = null }
        )
    }
    newSlotTarget?.let { target ->
        NewEdgeSlotDialog(
            candidate = target.candidate,
            onConfirm = { start, end ->
                val c = target.candidate
                pendingEdgeInserts.add(
                    PendingEdgeInsert(c.edgeClass, c.node, start, end, ownerBlockId = target.block.id)
                )
                target.block.isIrregularNode = true
                target.block.selectedEdgeNode = c.node
                newSlotTarget = null
            },
            onDismiss = { newSlotTarget = null }
        )
    }
    slotEditTarget?.let { target ->
        SlotEditDialog(
            node = target.node,
            initialStart = target.start,
            initialEnd = target.end,
            onConfirm = { s, e ->
                // 同节点旧编辑项覆盖 (最新一次编辑为准)
                pendingEdgeEdits.removeAll { it.node == target.node }
                pendingEdgeEdits.add(EdgeSlotEdit(target.node, s, e))
                slotEditTarget = null
            },
            onDismiss = { slotEditTarget = null }
        )
    }

    if (!showFullEditor) {
        val block = meetingBlocks.first()
        val summary = currentTable?.let { table ->
            runCatching {
                val date = DateUtils.dateOfWeek(table.startDate, block.startWeek, block.days.single())
                val nodes = if (block.step == 1) block.startNode.toString() else "${block.startNode}-${block.startNode + block.step - 1}"
                val nodeLabel = context.getString(R.string.course_node_format, nodes)
                "$date · ${DateUtils.localizedDay(block.days.single(), context)} · $nodeLabel"
            }.getOrDefault("")
        }.orEmpty()
        SingleOccurrenceCourseForm(
            courseName = courseName, onCourseNameChange = { courseName = it },
            alias = courseAlias, onAliasChange = { courseAlias = it }, block = block,
            groupSourceColorHex = groupSourceColorHex,
            scheduleSummary = summary, validationMessages = validationIssues.map { it.message },
            saving = saving, canSave = canSave && currentTable != null,
            onBack = onBack, onSave = { performSave() },
            onMore = { showFullEditor = true },
            sameNameCourse = sameNameCourse, onModifyExisting = { adoptExisting(it) }
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (editingCourse != null) R.string.edit_course else R.string.create_course)) },
                navigationIcon = {
                    if (glasmioChromeEnabled()) {
                        GlasmioIsolatedIconButton(icon = Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back), onClick = onBack, modifier = Modifier)
                    } else {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.background,
                    titleContentColor = colors.onBackground,
                    navigationIconContentColor = colors.onBackground,
                    actionIconContentColor = colors.onBackground
                )
            )
        },
        containerColor = colors.background
    ) { padding ->
        val glassScrollBehind = glasmioChromeEnabled()
        LazyColumn(
            state = listState,
            modifier = if (glassScrollBehind) {
                Modifier.fillMaxSize()
            } else {
                Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)
            },
            contentPadding = if (glassScrollBehind) {
                androidx.compose.foundation.layout.PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = padding.calculateTopPadding(),
                    bottom = padding.calculateBottomPadding(),
                )
            } else {
                androidx.compose.foundation.layout.PaddingValues(0.dp)
            },
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item { Spacer(modifier = Modifier.height(2.dp)) }

            if (validationIssues.isNotEmpty()) {
                item {
                    ValidationCard(issues = validationIssues)
                }
            }

            item {
                CardSection(
                    title = stringResource(R.string.course_basic_info),
                    subtitle = stringResource(R.string.course_basic_info_sub)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        TextField(
                            value = courseName,
                            onValueChange = { courseName = it },
                            label = { Text(stringResource(R.string.course_name_required)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().focusRequester(nameFocus),
                            shape = fieldShape,
                            colors = fieldColors
                        )
                        // 同名课程提示: 永远紧跟课名输入框下方, 排在别名输入框之前
                        sameNameCourse?.let { existing ->
                            SameNameCoursePrompt(
                                onRename = { nameFocus.requestFocus() },
                                onModifyExisting = { adoptExisting(existing) }
                            )
                        }
                        // issue#26: 别名输入(可选) — 空 = 原名; 语义是"展示名", 不参与身份/匹配
                        TextField(
                            value = courseAlias,
                            onValueChange = { courseAlias = it },
                            label = { Text(stringResource(R.string.course_alias)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = fieldShape,
                            colors = fieldColors
                        )
                        // 组色 — 前置课程级色源 (2026-09-15 用户令二次修正): 基础信息卡
                        // 只放整组组色编辑; 各时段卡保留自己的颜色行(见 ColorSection)
                        if (meetingBlocks.isNotEmpty()) {
                            GroupColorSection(
                                groupSourceColorHex = groupSourceColorHex,
                                onChangeGroupColor = { showGroupColorPicker = true },
                                onResetGroupColor = { pendingGroupColorHex = "" },
                            )
                        }
                        // issue#22: teacher/room/note 仍下沉到每个 MeetingBlockDraft(同名多地点独立编辑)
                    }
                }
            }

            item {
                CardSection(
                    title = stringResource(R.string.week_range),
                    subtitle = stringResource(R.string.week_range_sub)
                ) {
                    // 显示口径夹进 1..maxWeek: 导入脏数据(越界周次)时摘要与滑杆读数一致,
                    // 与节次滑杆同构; 落库仍按原值, 域外周次在课表网格本来就不渲染。
                    val weekShownStart = startWeek.coerceIn(1, maxWeek)
                    val weekShownEnd = endWeek.coerceIn(weekShownStart, maxWeek)
                    IntRangeSlider(
                        summary = if (weekShownStart == weekShownEnd) {
                            stringResource(R.string.slot_summary_week_single, weekShownStart)
                        } else {
                            stringResource(R.string.slot_summary_week_range, weekShownStart, weekShownEnd)
                        },
                        minValue = 1,
                        maxValue = maxWeek,
                        startValue = weekShownStart,
                        endValue = weekShownEnd,
                        onValueChange = { s, e -> startWeek = s; endWeek = e },
                        // 幽灵基线: 编辑既有课 = 打开页面时的课程周次; 新建 (editingCourse
                        // null) 无原值, initial 保持 null → 永不画幽灵
                        initialStart = editingCourse?.startWeek,
                        initialEnd = editingCourse?.endWeek,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    // 显式应用 — 不再隐式下发，由用户一键覆盖所有时段
                    FilledTonalButton(
                        onClick = {
                            meetingBlocks.forEach { b ->
                                b.startWeek = startWeek
                                b.endWeek = endWeek
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(SleepyTheme.Buttons.regularHeight),
                        shape = glassButtonShape(SleepyTheme.Buttons.shape),
                    ) {
                        Text(stringResource(R.string.apply_to_all_slots))
                    }
                }
            }

            // 上课时段 — 标题（blocks 懒加载以支持大量时段）
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.meeting_slots),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.onSurface
                    )
                    Text(
                        text = stringResource(R.string.meeting_slots_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
            }

            // 每个 block 独立懒加载，不再一次性全渲染
            itemsIndexed(meetingBlocks) { index, block ->
                val blockIssues = validationIssues.filter { it.blockId == block.id }.map { it.message }
                MeetingBlockEditor(
                    title = stringResource(R.string.slot_n, index + 1),
                    block = block,
                    groupSourceColorHex = groupSourceColorHex,
                    canRemove = meetingBlocks.size > 1,
                    issues = blockIssues,
                    fieldShape = fieldShape,
                    fieldColors = fieldColors,
                    maxStd = maxStd,
                    maxWeek = maxWeek,
                    timeJson = effectiveTimeJson,
                    candidates = TimeTableUtils.edgeCandidates(effectiveTimeJson),
                    onRemove = { meetingBlocks.remove(block) },
                    onPickEdge = { edgePickTarget = block },
                    onEditSlot = { node, s, e -> slotEditTarget = SlotEditTarget(node, s, e) },
                    onDeselectEdge = { released ->
                        // 无他卡引用的 owned 暂存槽位回收 (§2.3 槽位复用)
                        pendingEdgeInserts.removeAll { ins ->
                            ins.ownerBlockId == block.id && ins.node == released &&
                                meetingBlocks.none { o ->
                                    o.id != block.id && o.isIrregularNode && o.selectedEdgeNode == released
                                }
                        }
                    }
                )
            }

            // 新增时段按钮
            item {
                SleepyGlassActionButton(
                    onClick = {
                        // 新时段沿用上一张卡的老师/地点,减少重复输入;
                        // 时间、星期、周次仍采用新卡默认值,避免误复制上一卡的时段。
                        val previous = meetingBlocks.lastOrNull()
                        meetingBlocks.add(
                            MeetingBlockDraft(
                                // 接着当前最后一张卡往下编: 校验提示和新建的槽位都按这个编号认卡,
                                // 与已有的卡同号会挂到别的卡上
                                id = freshBlockId(meetingBlocks),
                                days = mutableStateListOf(2),
                                startNode = 3,
                                step = 2,
                                startTime = "10:00",
                                endTime = "11:40",
                                startWeek = 1,
                                endWeek = 16,
                                weekType = 0,
                                room = previous?.roomState.orEmpty(),
                                teacher = previous?.teacherState.orEmpty(),
                                // 新卡立刻要填 — 展开, 不等用户再点一次
                                expanded = true
                            ).apply { blankRows = savedRowsOf(this) }
                        )
                    },
                    tonal = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = glassButtonShape(SleepyTheme.Buttons.shape),
                ) {
                    Icon(if (glasmioChromeEnabled()) Icons.Rounded.Add else Icons.Outlined.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.add_slot))
                }
            }

            item {
                SleepyGlassActionButton(
                    onClick = { performSave() },
                    enabled = canSave && !saving,
                    modifier = Modifier
                        .fillMaxWidth()
                        ,
                    shape = glassButtonShape(SleepyTheme.Buttons.shape)
                ) {
                    Icon(if (glasmioChromeEnabled()) Icons.Rounded.Check else Icons.Outlined.Check, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(if (editingCourse != null) R.string.save_course else R.string.create_course_btn))
                }
            }

            if (editingCourse != null) {
                item {
                    var showDeleteConfirm by remember { mutableStateOf(false) }

                    // [intentional custom] 官方 Button 无 error 语义变体(MD3 规范删除动作用
                    // TextButton+error 文字色); 此处沿用 errorContainer 色块 = Sleepy 视觉语言。
                    SleepyGlassActionButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.fillMaxWidth(),
                        tintColor = colors.error,
                        shape = glassButtonShape(SleepyTheme.Buttons.shape),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.errorContainer)
                    ) {
                        val deleteTint = if (glasmioChromeEnabled()) Color.Unspecified else colors.onErrorContainer
                        Icon(if (glasmioChromeEnabled()) Icons.Rounded.Delete else Icons.Outlined.Delete, contentDescription = null, tint = deleteTint)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.delete_course), color = deleteTint)
                    }

                    if (showDeleteConfirm) {
                        val deleteActions: @Composable () -> Unit = {
                            com.lingion.sleepy.ui.component.DialogActionButtons(
                                confirmText = stringResource(R.string.delete),
                                onConfirm = {
                                    showDeleteConfirm = false
                                    scope.launch {
                                        val repo = SleepyApp.get().repository
                                        val tid = state.selectedTableId
                                        if (tid != null) {
                                            repo.deleteCourseGroup(tid, editingCourse.groupId)
                                        }
                                        onSaved()
                                    }
                                },
                                dismissText = stringResource(R.string.cancel),
                                onDismiss = { showDeleteConfirm = false },
                                destructive = true
                            )
                        }
                        AlertDialog(
                            onDismissRequest = { showDeleteConfirm = false },
                            title = { Text(stringResource(R.string.confirm_delete), color = colors.onSurface) },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(stringResource(R.string.delete_course_confirm, editingCourse.courseName), color = colors.onSurfaceVariant)
                                    if (!nativeActions) {
                                        Spacer(modifier = Modifier.height(12.dp))
                                        deleteActions()
                                    }
                                }
                            },
                            confirmButton = { if (nativeActions) deleteActions() },
                            dismissButton = {}
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(32.dp)) }
        }

        // issue#22: 顶层 ColorPickerDialog 已删 — 颜色按 block 独立弹窗(见 MeetingBlockEditor 内的 ColorSection)
    }
}



/** 编辑回填：按完整时段特征分组。周次/单双周/地点/老师/星期 参与分组，
 *  保证「同节次不同周次」「同名多地点」「同名多老师」「同名不同星期」回填成多个 block 而不是被错误合并。
 *  issue#22: room/teacher 进分组 key — 同名同周次不同地点/老师 → 独立编辑块
 *  v4(用户报障 2026-10-08): day 进分组 key — 同节次不同星期被错误合并 → 必须分开 */
internal fun groupSlotsForEdit(courses: List<CourseEntity>): List<List<CourseEntity>> =
    courses.groupBy { c ->
        "${c.day}|${c.ownTime}|${c.startNode}|${c.step}|${c.startTime}|${c.endTime}|${c.startWeek}|${c.endWeek}|${c.type}|${c.selectedWeeks}|${c.room}|${c.teacher}|${c.fixedDate}"
    }.values.toList()

/** 用户点开课程胶囊 → editingCourse 即那颗胶囊, PK 唯一确定一个时段卡。
 *  纯函数供 JVM 直测: editingCourse?.id 命中 block.sourceIds 任意元素即该块。
 *  v1(day+startNode 模糊) 在跨组歧义下错: e.g. 周一 1-2节(step=2) 与
 *  周一 1节(step=1) 共享 (day=1, startNode=1), indexOfFirst 命中前者即滚错。
 *  v2 改用 CourseEntity 主键, sourceIds 由 groupSlotsForEdit 切组时填入。 */
internal fun findTargetBlockIndex(
    blocks: List<MeetingBlockDraft>,
    editingCourse: CourseEntity?
): Int {
    val eg = editingCourse ?: return -1
    return blocks.indexOfFirst { block -> eg.id in block.sourceIds }
}

/** 进页面时自动展开并滚到的那张卡: 带着草稿转进来时是带过来的第一张卡 (按对象身份找),
 *  否则是点进来的那一行所在的卡。 */
private fun landingBlockIndex(
    blocks: List<MeetingBlockDraft>,
    carried: CarriedDraft?,
    editingCourse: CourseEntity?
): Int {
    val carriedFirst = carried?.blocks?.firstOrNull()
        ?: return findTargetBlockIndex(blocks, editingCourse)
    return blocks.indexOfFirst { it === carriedFirst }
}

/** 新卡的编号: 永远接着当前最后一张往下编。校验提示和新建的槽位都按编号认卡, 编号不能重复。 */
private fun freshBlockId(blocks: List<MeetingBlockDraft>): Int =
    (blocks.maxOfOrNull { it.id } ?: 0) + 1

/** 这张卡现在保存会写出的行。课表、课名、别名都取固定值: 只用来比较同一张卡前后是不是一样。 */
private fun savedRowsOf(block: MeetingBlockDraft): List<CourseEntity> =
    block.days.sorted().map { day -> buildCourseEntity(0L, "", "", block, day) }

/** 用户新建课时没动过的空白卡: 刚建出来是什么样, 现在还是什么样。它不算填过的时段。 */
private fun isUntouchedBlankCard(block: MeetingBlockDraft): Boolean {
    val blank = block.blankRows ?: return false
    return savedRowsOf(block) == blank
}

/** 当前课表里与 [courseName] 同名的那门课 (取 id 最小的那一行); 没有同名课或课名为空时返回 null。
 *  同名的口径与导入归组一致 ([importNameKey]): 忽略大小写、首尾空格和连续空格的数量,
 *  中间有没有空格算不同名。 */
internal fun findSameNameCourse(existing: List<CourseEntity>, courseName: String): CourseEntity? {
    if (courseName.isBlank()) return null
    val wanted = importNameKey(courseName)
    return existing.filter { importNameKey(it.courseName) == wanted }.minByOrNull { it.id }
}

/** 同名课程提示 (用户定令 2026-11-29): 单段统一字号红字, 下面两个按钮; 「改名」永远在前,
 *  「在同名课程基础上修改」永远在后。放进页面时永远紧跟课名输入框下方。
 *  点「改名」时光标回到课名框 (由放进页面的一方做), 键盘也跟着回来。 */
@Composable
internal fun SameNameCoursePrompt(onRename: () -> Unit, onModifyExisting: () -> Unit) {
    val keyboard = LocalSoftwareKeyboardController.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 读屏软件: 提示是打字过程中冒出来的, 礼貌地读这一句。标记挂在提示文字自己身上, 不带上后面的按钮
        Text(
            text = stringResource(R.string.course_name_exists),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                onClick = {
                    onRename()
                    keyboard?.show()
                },
                modifier = Modifier.height(SleepyTheme.Buttons.regularHeight),
                shape = glassButtonShape(SleepyTheme.Buttons.shape)
            ) {
                Text(stringResource(R.string.course_name_rename))
            }
            FilledTonalButton(
                onClick = onModifyExisting,
                modifier = Modifier.height(SleepyTheme.Buttons.regularHeight),
                shape = glassButtonShape(SleepyTheme.Buttons.shape)
            ) {
                Text(stringResource(R.string.course_name_modify_existing))
            }
        }
    }
}

private fun initialMeetingBlock(course: CourseEntity?, id: Int = 1): MeetingBlockDraft {
    if (course == null) {
        return MeetingBlockDraft(
            id = id,
            days = androidx.compose.runtime.mutableStateListOf(1),
            startNode = 1,
            step = 2,
            startTime = "08:00",
            endTime = "09:40",
            // 新建课首卡 = 用户此刻要填的表单 — 展开 (编辑课走默认折叠, 由跳转 effect 命中再展开)
            expanded = true
        )
    }
    val days = androidx.compose.runtime.mutableStateListOf(course.day)
    return MeetingBlockDraft(
        id = id,
        sourceIds = listOf(course.id),
        days = days,
        startNode = course.startNode,
        step = course.step,
        startTime = course.startTime.ifBlank { "08:00" },
        endTime = course.endTime.ifBlank { "09:40" },
        isIrregularTime = course.ownTime,
        startWeek = course.startWeek,
        endWeek = course.endWeek,
        weekType = course.type,
        selectedWeeks = course.explicitWeeks() ?: emptySet(),
        room = course.room,
        teacher = course.teacher,
        note = course.note,
        color = course.color,
        fixedDate = course.fixedDate,
        colorMode = course.colorMode,
        initialStartNode = course.startNode,
        initialStep = course.step,
        initialStartWeek = course.startWeek,
        initialEndWeek = course.endWeek,
    )
}

/**
 * 把改组色草稿写进待保存的草稿行(用户报障 2026-11-28: 改组色后点保存不生效)。
 *
 * 只写跟随组色的行(colorMode=GROUP), 口径与原先「改组色」直接落库一致: AUTO 行的色相输入
 * 就是组色源, 组色变了自动跟随, 不需要写;CUSTOM 行是独立色, 不跟组。
 * groupColorHex 为 null 表示这次没有改组色, 原样返回, 保存行为与之前逐字节一致。
 */
internal fun applyGroupColorDraft(
    drafts: List<CourseEntity>,
    groupColorHex: String?,
): List<CourseEntity> {
    if (groupColorHex == null) return drafts
    return drafts.map { draft ->
        if (draft.colorMode == com.lingion.sleepy.data.entity.CourseColorMode.GROUP) draft.copy(color = groupColorHex)
        else draft
    }
}

/**
 * 编辑已有课程时, 给「跟随组色却没有颜色值」的待保存行补上已落库的组色。
 *
 * 编辑页点「新增一个上课时段」加的卡默认跟随组色, 卡上没有颜色值, 落库是「未设置」。
 * 本课组色是自定义色时, 课表上每一行只看自己带的颜色值, 这个新时段就显示成另一种颜色。
 * 保存课程时把组色写给这样的行, 新时段才和这门课的其它节次同一个颜色。
 * 自己带着颜色值的行、自动散色行、自定义色行原样返回; groupColorHex 为 null 时整份原样返回。
 */
internal fun applySavedGroupColorToUncoloredRows(
    drafts: List<CourseEntity>,
    groupColorHex: String?,
): List<CourseEntity> {
    if (groupColorHex == null) return drafts
    return drafts.map { draft ->
        val uncolored = draft.colorMode == com.lingion.sleepy.data.entity.CourseColorMode.GROUP &&
            !CourseColorUtil.hasCustomColor(draft)
        if (uncolored) draft.copy(color = groupColorHex) else draft
    }
}

/** issue#26: internal 以便 BuildCourseEntityAliasTest 同包直测保存路径 */
internal fun buildCourseEntity(
    tableId: Long,
    groupId: String,
    courseName: String,
    block: MeetingBlockDraft,
    day: Int,
    alias: String = "",
    // 用户报障 2026-09-10: 落库前把 ownTime 课的占位节点反算成真实节点
    // (timeToNode), 时间零交集的 ownTime 课对不再共享相同节点区间 —
    // 裸节点消费方(今日页/小组件/详情页/prune)从此拿到自洽坐标。
    timeJson: String = ""
): CourseEntity {
    val savedWeekBounds = weekBoundsForSave(block)
    // issue#22: color/colorMode 从 block 取;AUTO 模式 color 留空(渲染时按 hash 取)
    val finalColor = when (block.colorModeState) {
        com.lingion.sleepy.data.entity.CourseColorMode.CUSTOM ->
            block.colorState.ifBlank { "#FF6750A4" }
        com.lingion.sleepy.data.entity.CourseColorMode.AUTO -> ""
        else -> block.colorState.ifBlank { "#FF6750A4" }
    }
    // issue#23 逐卡: 边缘槽位卡 → startNode=槽位号, step 锁 1;
    // 覆盖时间卡 → ownTime=isIrregularTime 且起止为覆盖值 (§5 同值契约)
    val rawStartNode = if (block.isIrregularNode) block.selectedEdgeNode else block.startNode
    val rawStep = if (block.isIrregularNode) 1 else block.step
    // ownTime 反算: 时间可解析且非边缘槽位卡 → 真实节点; 失败/边缘卡保持原值
    val (finalNode, finalStep) = if (block.isIrregularTime && !block.isIrregularNode && timeJson.isNotBlank()) {
        TimeTableUtils.timeToNode(block.startTime.trim(), block.endTime.trim(), timeJson)
            ?: (rawStartNode to rawStep)
    } else {
        rawStartNode to rawStep
    }
    return CourseEntity(
        groupId = groupId,
        tableId = tableId,
        courseName = courseName,
        alias = alias.trim(),
        fixedDate = block.fixedDate,
        teacher = block.teacherState.trim(),
        room = block.roomState.trim(),
        note = block.noteState.trim(),
        day = day,
        startNode = finalNode,
        step = finalStep,
        startWeek = savedWeekBounds.first,
        endWeek = savedWeekBounds.second,
        type = block.weekType,
        selectedWeeks = if (block.weekType == 3) encodeSelectedWeeks(block.selectedWeeks) else "",
        color = finalColor,
        colorMode = block.colorModeState,
        isIrregularNode = block.isIrregularNode,
        isIrregularTime = block.isIrregularTime,
        ownTime = block.isIrregularTime,
        startTime = if (block.isIrregularTime) block.startTime.trim() else "",
        endTime = if (block.isIrregularTime) block.endTime.trim() else ""
    )
}

private fun validateCourseDraft(
    courseName: String,
    blocks: List<MeetingBlockDraft>,
    startWeek: Int,
    endWeek: Int,
    timeJson: String,
    context: android.content.Context
): List<ValidationIssue> {
    val issues = mutableListOf<ValidationIssue>()
    if (courseName.isBlank()) issues += ValidationIssue(null, context.getString(R.string.course_name_empty))
    if (startWeek <= 0 || endWeek <= 0) issues += ValidationIssue(null, context.getString(R.string.week_must_be_positive))
    // 生效时间表唯一依据: 候选/展示/校验/落库全走 effectiveTimeJson
    val rows = TimeTableUtils.parseTimeSlotRows(timeJson)
    val maxStd = TimeTableUtils.maxStandardNode(timeJson)

    blocks.forEachIndexed { index, block ->
        if (block.days.isEmpty()) {
            issues += ValidationIssue(block.id, context.getString(R.string.slot_at_least_one_day, index + 1))
        }
        if (block.startWeek > block.endWeek) issues += ValidationIssue(block.id, context.getString(R.string.slot_week_order, index + 1))
        if (block.weekType == 3 && block.selectedWeeks.isEmpty()) {
            issues += ValidationIssue(block.id, context.getString(R.string.slot_weeks_required, index + 1))
        }
        // issue#23 逐卡: 非常规节次卡 → 槽位必须真实存在于生效时间表;
        // 标准卡 → 1..maxStd 越界拒绝。时间格式/顺序只对勾了「非常规时间」的卡检查。
        if (block.isIrregularNode) {
            val row = rows.firstOrNull { it.node == block.selectedEdgeNode && it.edgeClass != null }
            if (row == null) {
                issues += ValidationIssue(block.id, context.getString(R.string.irregular_node_required, index + 1))
            }
        } else {
            if (block.startNode < 1) issues += ValidationIssue(
                block.id,
                context.getString(R.string.slot_start_node_positive, index + 1)
            )
            if (block.step <= 0) issues += ValidationIssue(block.id, context.getString(R.string.slot_step_positive, index + 1))
            // issue#9: startNode+step-1 越过标准 1..maxStd 段上界时拒绝保存(边缘槽位不受此限)
            val endNode = block.startNode + block.step - 1
            if (endNode > maxStd) {
                issues += ValidationIssue(
                    block.id,
                    context.getString(R.string.slot_step_exceeds_max, index + 1, block.startNode, endNode, maxStd)
                )
            }
        }
        if (block.isIrregularTime) {
            val start = parseHm(block.startTime)
            val end = parseHm(block.endTime)
            if (start == null || end == null) {
                issues += ValidationIssue(block.id, context.getString(R.string.irregular_time_format))
            } else if (!start.isBefore(end)) {
                issues += ValidationIssue(block.id, context.getString(R.string.irregular_time_order))
            }
        }
    }

    // Overlapping meetings are confirmed against actual dates in the save flow.
    return issues
}

private fun parseHm(value: String): LocalTime? = try {
    LocalTime.parse(value.trim())
} catch (_: Exception) {
    null
}

/** §2.4 B 规则: 起止时间差(分钟), 解析失败返回 null */
private fun minutesBetween(start: String, end: String): Int? {
    val s = parseHm(start) ?: return null
    val e = parseHm(end) ?: return null
    return (e.hour * 60 + e.minute) - (s.hour * 60 + s.minute)
}

/** 非常规选项折叠态摘要 — 收起但已启用选项时, 栏头露出启用了什么。
 *  纯函数便于 JVM 直测; 参数都是已解析的文案/值, 不触 Compose。 */
internal fun irregularOptionsSummary(
    isIrregularNode: Boolean,
    isIrregularTime: Boolean,
    startTime: String,
    endTime: String,
    nodeSwitchLabel: String,
    edgeNodeLabel: String,
    timeSwitchLabel: String
): String {
    val parts = mutableListOf<String>()
    if (isIrregularNode) {
        parts += listOf(nodeSwitchLabel, edgeNodeLabel).joinToString(" · ")
    }
    if (isIrregularTime) {
        // 起止齐全才拼区间; 缺一(如跨午夜回退清空)只显示开关名, 不露半截区间
        parts += if (startTime.isNotBlank() && endTime.isNotBlank()) {
            listOf(timeSwitchLabel, "$startTime–$endTime").joinToString(" · ")
        } else {
            timeSwitchLabel
        }
    }
    return parts.joinToString(" / ")
}

@Composable
private fun ValidationCard(issues: List<ValidationIssue>) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(if (LocalUiStyle.current == UiStyle.LiquidGlass) FlClashGlassShape(26f) else SleepyTheme.shapes.large)
            .background(colors.errorContainer)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = stringResource(R.string.fix_issues_first),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = colors.onErrorContainer
        )
        issues.take(4).forEach { issue ->
            Text(
                text = "• ${issue.message}",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onErrorContainer
            )
        }
        if (issues.size > 4) {
            Text(
                text = stringResource(R.string.more_unexpanded, issues.size - 4),
                style = MaterialTheme.typography.labelSmall,
                color = colors.onErrorContainer
            )
        }
    }
}

@Composable
private fun CardSection(
    title: String,
    subtitle: String,
    content: @Composable () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SleepyTheme.shapes.extraLarge)
            .background(colors.surfaceContainer)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }
        content()
    }
}

/** issue#23 逐卡: 标签 + 副标题 + Switch 的标准行 — 卡内两个非常规开关共用 */
@Composable
private fun SwitchRow(
    label: String,
    sub: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurface
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
internal fun MeetingBlockEditor(
    title: String,
    block: MeetingBlockDraft,
    groupSourceColorHex: String,
    canRemove: Boolean,
    issues: List<String>,
    fieldShape: CornerBasedShape,
    fieldColors: androidx.compose.material3.TextFieldColors,
    maxStd: Int,
    maxWeek: Int,
    timeJson: String,
    candidates: List<TimeTableUtils.EdgeCandidate>,
    onRemove: () -> Unit,
    onPickEdge: () -> Unit,
    onEditSlot: (node: Int, start: String, end: String) -> Unit,
    onDeselectEdge: (releasedNode: Int) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(if (LocalUiStyle.current == UiStyle.LiquidGlass) FlClashGlassShape(26f) else SleepyTheme.shapes.large)
            // 错误态: errorContainer 色块底替代 error 描边 (2026-08-25 色块统一)
            .background(if (issues.isNotEmpty()) colors.errorContainer else colors.surfaceContainerHigh)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 卡头 = 折叠开关 (用户定令 2026-11-09): 收起态只显示标题 + 两行摘要文字,
        // 星期/节次控件一律收进展开区; 顺序不变量: 标题和摘要 [删除叉] [折叠箭头].
        // 文案居左 (weight 1f 独占剩余行宽), 右侧动作簇为统一 48dp IconButton (8dp 间距).
        AccordionHeader(
            expanded = block.expanded,
            onToggle = { block.expanded = !block.expanded },
            contentPadding = PaddingValues(0.dp),
            actions = {
                if (canRemove) {
                    if (glasmioChromeEnabled()) {
                        GlasmioIsolatedIconButton(
                            icon = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.delete_slot),
                            onClick = onRemove,
                            modifier = Modifier,
                            size = 48.dp,
                            tint = colors.onSurfaceVariant
                        )
                    } else {
                        IconButton(onClick = onRemove) {
                            Icon(
                                Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.delete_slot),
                                tint = colors.onSurfaceVariant
                            )
                        }
                    }
                }
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onSurface
                )
                MeetingBlockSummary(block = block, timeJson = timeJson)
            }
        }

        AccordionContent(expanded = block.expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                MultiDayPicker(selectedDays = block.days.toSet(), onToggleDay = { day ->
                    if (day in block.days) block.days.remove(day) else block.days.add(day)
                })

                // 标准卡: 第 startNode..(startNode+step-1) 节, 1..maxStd — MD3 双头滑杆整数区间,
                // 一头拖开始节一头拖结束节; steps 吸附整数档位, 物理上拖不出交叉/越界 (issue#9
                // 的"输入超界"路径随数字框一起消失, clamped 提示机制作废删除)。
                // 普通课程主路径, 不被"非常规"折叠栏干扰; 非常规节次卡走槽位选择, 不渲染滑杆。
                if (!block.isIrregularNode) {
                    // 显示口径统一夹进 1..maxStd: 导入脏数据(越界/交叉)时滑杆与摘要读数一致,
                    // 落库前 validateCourseDraft 仍按原值报 issue#9 错误, 不会静默吞掉。
                    val nodeStart = block.startNode.coerceIn(1, maxStd)
                    val nodeEnd = (block.startNode + block.step - 1).coerceIn(nodeStart, maxStd)
                    val nodeCount = nodeEnd - nodeStart + 1
                    val nodeSummary = if (nodeCount <= 1) {
                        stringResource(R.string.slot_summary_period_single, nodeStart)
                    } else {
                        stringResource(R.string.slot_summary_period_range, nodeStart, nodeEnd, nodeCount)
                    }
                    IntRangeSlider(
                        summary = nodeSummary,
                        minValue = 1,
                        maxValue = maxStd,
                        startValue = nodeStart,
                        endValue = nodeEnd,
                        onValueChange = { s, e ->
                            block.startNode = s
                            block.step = e - s + 1
                        },
                        // 幽灵基线: 原节次区间按显示口径 startNode..startNode+step-1 换算;
                        // 两值皆非 null (编辑既有组/单卡) 才有基线, 新卡 null → 无幽灵
                        initialStart = block.initialStartNode,
                        initialEnd = if (block.initialStartNode != null && block.initialStep != null) {
                            block.initialStartNode + block.initialStep - 1
                        } else {
                            null
                        },
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }

                // issue#23 逐卡: 非常规节次 / 非常规时间 — 收进同一折叠栏 (用户反馈 2026-09-09:
                // 平铺的"非常规"字样让用户误以为表单不能添加正常课程)
                IrregularOptionsSection(
                    block = block,
                    fieldShape = fieldShape,
                    fieldColors = fieldColors,
                    timeJson = timeJson,
                    candidates = candidates,
                    onPickEdge = onPickEdge,
                    onEditSlot = onEditSlot,
                    onDeselectEdge = onDeselectEdge
                )

                // 周次 — 每时段独立, MD3 双头滑杆 (第 X–Y 周), 域 1..maxWeek 与课表网格同源。
                // 显示口径夹进域内 (导入脏数据/新卡默认 16 周越界时读数一致), 落库仍按原值。
                val blockWeekStart = block.startWeek.coerceIn(1, maxWeek)
                val blockWeekEnd = block.endWeek.coerceIn(blockWeekStart, maxWeek)
                // 按周次 (3) 时隐藏本滑杆, 改由下方按周多选 (selectedWeeks 为权威)。
                if (block.weekType != 3) IntRangeSlider(
                    summary = if (blockWeekStart == blockWeekEnd) {
                        stringResource(R.string.slot_summary_week_single, blockWeekStart)
                    } else {
                        stringResource(R.string.slot_summary_week_range, blockWeekStart, blockWeekEnd)
                    },
                    minValue = 1,
                    maxValue = maxWeek,
                    startValue = blockWeekStart,
                    endValue = blockWeekEnd,
                    onValueChange = { s, e -> block.startWeek = s; block.endWeek = e },
                    // 幽灵基线: 本卡打开页面时的周次 (新卡 null → 无幽灵)
                    initialStart = block.initialStartWeek,
                    initialEnd = block.initialEndWeek,
                    modifier = Modifier.padding(top = 4.dp),
                )
                // 单双周 + 按周次 — 4 态 SegmentedSwitcher
                // 0=每周 1=单周 2=双周 3=按周次列实际指定的周（导入 type=3 单次实验课时出现）
                SegmentedSwitcher(
                    options = listOf(
                        0 to stringResource(R.string.week_every),
                        1 to stringResource(R.string.week_odd),
                        2 to stringResource(R.string.week_even),
                        3 to stringResource(R.string.week_custom)
                    ),
                    selected = block.weekType,
                    onSelect = { type ->
                        // 首次切到按周次且尚无显式选择: 以当前起止周为初值, 列表不从空开始
                        if (type == 3 && block.selectedWeeks.isEmpty()) {
                            block.selectedWeeks = weeksFromRange(block.startWeek, block.endWeek, maxWeek)
                        }
                        block.weekType = type
                    },
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = colors.surfaceContainerHighest,
                )

                if (block.weekType == 3) {
                    MultiWeekPicker(
                        maxWeek = maxWeek,
                        selectedWeeks = block.selectedWeeks,
                        onToggleWeek = { week ->
                            block.selectedWeeks = toggleWeek(block.selectedWeeks, week)
                            weekSpanOf(block.selectedWeeks, maxWeek)?.let { (lo, hi) -> block.startWeek = lo; block.endWeek = hi }
                        }
                    )
                }

                // issue#22: 老师/地点/备注下沉到每时段独立编辑 — 同名同周次不同地点时不再相互覆盖
                TextField(
                    value = block.teacherState,
                    onValueChange = { block.teacherState = it },
                    label = { Text(stringResource(R.string.course_teacher)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = fieldShape,
                    colors = fieldColors
                )
                TextField(
                    value = block.roomState,
                    onValueChange = { block.roomState = it },
                    label = { Text(stringResource(R.string.course_room)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = fieldShape,
                    colors = fieldColors
                )
                TextField(
                    value = block.noteState,
                    onValueChange = { block.noteState = it },
                    label = { Text(stringResource(R.string.course_note)) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 4,
                    shape = fieldShape,
                    colors = fieldColors
                )

                // 颜色 — 三态(GROUP 跟组 / AUTO 自动 / CUSTOM 自定义); 改组色入口在
                // 基础信息卡组色节, 逐卡 OFF 态仅显示组色
                ColorSection(
                    block = block,
                    groupSourceColorHex = groupSourceColorHex
                )
            }
        }

        // 校验错误永远可见 — 卡收起也要看得见"这卡有问题", 否则保存被拦却找不到拦在哪
        if (issues.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                issues.forEach { issue ->
                    Text(
                        text = issue,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.error
                    )
                }
            }
        }
    }
}

/**
 * 卡头采用两行可扫读摘要：
 * 1. 上课日 + 周次范围 + 周次类型；
 * 2. 节次/自定时间 + 已填写的老师和地点。
 *
 * 摘要直接读取 [MeetingBlockDraft] 的 Compose 状态，因此用户修改下面任一字段时会立即更新。
 */
@Composable
private fun MeetingBlockSummary(block: MeetingBlockDraft, timeJson: String) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current

    val daysText = if (block.days.isEmpty()) {
        stringResource(R.string.select_at_least_one_day)
    } else {
        block.days.sorted().joinToString(" / ") { DateUtils.localizedDay(it, context) }
    }
    val weekRangeText = if (block.startWeek == block.endWeek) {
        stringResource(R.string.slot_summary_week_single, block.startWeek)
    } else {
        stringResource(R.string.slot_summary_week_range, block.startWeek, block.endWeek)
    }
    val weekTypeText = when (block.weekType) {
        1 -> stringResource(R.string.week_odd)
        2 -> stringResource(R.string.week_even)
        3 -> stringResource(R.string.week_custom)
        else -> stringResource(R.string.week_every)
    }
    val calendarSummary = listOf(daysText, weekRangeText, weekTypeText).joinToString(" · ")

    val effectiveRange = block.effectiveRange(timeJson)
    val timingSummary = when {
        block.isIrregularTime -> stringResource(
            R.string.slot_summary_time_range,
            block.startTime.ifBlank { "--:--" },
            block.endTime.ifBlank { "--:--" }
        )
        block.isIrregularNode -> {
            val nodeText = stringResource(R.string.edge_node_label, block.selectedEdgeNode)
            if (effectiveRange == null) {
                nodeText
            } else {
                "$nodeText · " + stringResource(
                    R.string.slot_summary_time_range,
                    effectiveRange.first,
                    effectiveRange.second
                )
            }
        }
        block.step <= 1 -> stringResource(R.string.slot_summary_period_single, block.startNode)
        else -> stringResource(
            R.string.slot_summary_period_range,
            block.startNode,
            block.startNode + block.step - 1,
            block.step
        )
    }
    val teacherSummary = if (block.teacherState.isBlank()) {
        null
    } else {
        stringResource(R.string.slot_summary_teacher, block.teacherState.trim())
    }
    val roomSummary = if (block.roomState.isBlank()) {
        null
    } else {
        stringResource(R.string.slot_summary_room, block.roomState.trim())
    }
    val detailSummary = listOfNotNull(timingSummary, teacherSummary, roomSummary).joinToString(" · ")

    Text(
        text = calendarSummary,
        style = MaterialTheme.typography.labelSmall,
        color = colors.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
    )
    Text(
        text = detailSummary,
        style = MaterialTheme.typography.bodySmall,
        color = colors.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
    )
}

/** 非常规选项折叠栏 (用户反馈 2026-09-09): 「非常规节次」「非常规时间」两个开关
 *  绑到一起收进可展开区块, 默认折叠 — 普通课程用户不再被平铺的"非常规"字样干扰。
 *  展开交互使用全应用 AccordionHeader / AccordionContent。
 *  编辑已启用任一非常规项的卡时自动展开 (irregularOptionsExpanded 由构造参数派生),
 *  收起但已启用选项时栏头露出摘要, 用户能看见"这里有东西开着"。 */
@Composable
private fun IrregularOptionsSection(
    block: MeetingBlockDraft,
    fieldShape: CornerBasedShape,
    fieldColors: androidx.compose.material3.TextFieldColors,
    timeJson: String,
    candidates: List<TimeTableUtils.EdgeCandidate>,
    onPickEdge: () -> Unit,
    onEditSlot: (node: Int, start: String, end: String) -> Unit,
    onDeselectEdge: (releasedNode: Int) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(if (LocalUiStyle.current == UiStyle.LiquidGlass) FlClashGlassShape(12f) else SleepyTheme.shapes.medium)
            .background(colors.surfaceContainerHighest)
    ) {
        // 栏头: 标题 + 摘要 + chevron, 整行可点
        AccordionHeader(
            expanded = block.irregularOptionsExpanded,
            onToggle = { block.irregularOptionsExpanded = !block.irregularOptionsExpanded },
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.irregular_options_section),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onSurface
                )
                Text(
                    text = if (block.irregularOptionsExpanded) {
                        stringResource(R.string.irregular_options_section_sub)
                    } else {
                        irregularOptionsSummary(
                            isIrregularNode = block.isIrregularNode,
                            isIrregularTime = block.isIrregularTime,
                            startTime = block.startTime,
                            endTime = block.endTime,
                            nodeSwitchLabel = stringResource(R.string.irregular_node_switch),
                            edgeNodeLabel = if (block.selectedEdgeNode != 0) {
                                stringResource(R.string.edge_node_label, block.selectedEdgeNode)
                            } else {
                                ""
                            },
                            timeSwitchLabel = stringResource(R.string.irregular_time_switch)
                        ).ifBlank { stringResource(R.string.irregular_options_section_sub) }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 2
                )
            }
        }
        AccordionContent(expanded = block.irregularOptionsExpanded) {
            Column(
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // issue#23 逐卡: 开关一 — 非常规节次 (§4 逐卡开关设计, 行为原样保留)
                SwitchRow(
                    label = stringResource(R.string.irregular_node_switch),
                    sub = stringResource(R.string.irregular_node_switch_sub),
                    checked = block.isIrregularNode,
                    onCheckedChange = { on ->
                        if (on) {
                            block.isIrregularNode = true
                            onPickEdge()
                        } else {
                            val released = block.selectedEdgeNode
                            block.isIrregularNode = false
                            block.selectedEdgeNode = 0
                            onDeselectEdge(released)
                        }
                    }
                )

                if (block.isIrregularNode) {
                    // 非常规节次卡: 槽位摘要 + 换一个节次 + 已有槽位默认时间编辑入口
                    val selected = candidates.firstOrNull { it.node == block.selectedEdgeNode }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = if (selected != null && selected.exists) {
                                stringResource(
                                    R.string.edge_node_range,
                                    selected.node,
                                    selected.start,
                                    selected.end
                                )
                            } else {
                                stringResource(R.string.edge_node_label, block.selectedEdgeNode)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        if (selected != null && selected.exists) {
                            if (glasmioChromeEnabled()) {
                                GlasmioIsolatedIconButton(
                                    icon = Icons.Rounded.Edit,
                                    contentDescription = stringResource(R.string.irregular_slot_edit_title),
                                    onClick = { onEditSlot(selected.node, selected.start, selected.end) },
                                    modifier = Modifier,
                                    tint = colors.onSurfaceVariant
                                )
                            } else {
                                IconButton(onClick = { onEditSlot(selected.node, selected.start, selected.end) }) {
                                    Icon(
                                        Icons.Outlined.Edit,
                                        contentDescription = stringResource(R.string.irregular_slot_edit_title),
                                        tint = colors.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // issue#23 逐卡: 开关二 — 非常规时间 (行为原样保留)
                SwitchRow(
                    label = stringResource(R.string.irregular_time_switch),
                    sub = stringResource(R.string.irregular_time_switch_sub),
                    checked = block.isIrregularTime,
                    onCheckedChange = { on ->
                        if (on) {
                            block.isIrregularTime = true
                            if (block.startTime.isBlank() || block.endTime.isBlank()) {
                                // 首次开启: 预填本卡生效时间 (槽位默认 / 标准节次时间), 见 §4 B 规则
                                val r = block.effectiveRange(timeJson)
                                if (r != null) {
                                    block.startTime = r.first
                                    block.endTime = r.second
                                }
                            }
                            if (block.durationText.isBlank()) {
                                block.durationText = minutesBetween(block.startTime, block.endTime)?.toString() ?: ""
                            }
                        } else {
                            // 关闭覆盖时间 → 回落槽位默认 / 标准节次时间
                            // 用户报障 2026-10-08: 此前漏置 isIrregularTime=false, 开关拨回后
                            // 状态仍为开 → UI 立即重绘回 ON, 表现为「无法关闭」
                            block.isIrregularTime = false
                            block.startTime = ""
                            block.endTime = ""
                            block.durationText = ""
                        }
                    }
                )
                if (block.isIrregularTime) {
                    // §2.4 B 规则: 起止/时长三输入, 最后编辑的输入对为权威 — 改起止重算时长,
                    // 改时长反推结束时间; 三者都允许填写
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TimePickerField(
                            value = block.startTime,
                            onValueChange = { v ->
                                block.startTime = v
                                block.durationText = minutesBetween(block.startTime, block.endTime)?.toString() ?: ""
                            },
                            label = stringResource(R.string.start_time),
                            modifier = Modifier.weight(1f)
                        )
                        TimePickerField(
                            value = block.endTime,
                            onValueChange = { v ->
                                block.endTime = v
                                block.durationText = minutesBetween(block.startTime, block.endTime)?.toString() ?: ""
                            },
                            label = stringResource(R.string.end_time),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    NumberField(
                        label = stringResource(R.string.irregular_duration_label),
                        value = block.durationText.toIntOrNull() ?: 0,
                        min = 1,
                        max = 24 * 60,
                        modifier = Modifier.fillMaxWidth(),
                        shape = fieldShape,
                        colors = fieldColors
                    ) { mins ->
                        if (mins > 0) {
                            block.durationText = mins.toString()
                            parseHm(block.startTime)?.let { s ->
                                val end = s.plusMinutes(mins.toLong())
                                block.endTime = end.toString()
                            }
                            val diff = minutesBetween(block.startTime, block.endTime)
                            if (diff != null && diff != mins) {
                                // plusMinutes 跨午夜会把 end 翻到次日, 回退清空交由校验报错
                                block.endTime = ""
                                block.durationText = ""
                            }
                        }
                    }
                }
            }
        }
    }
}

/** issue#23 §2.2 候选弹层: Before 组升序 + After 组升序, 已有槽位显示默认时间,
 *  「新建」候选点击后进入 NewEdgeSlotDialog 填时间 */
@Composable
private fun EdgeCandidatePickerDialog(
    candidates: List<TimeTableUtils.EdgeCandidate>,
    onPickExisting: (Int) -> Unit,
    onPickNew: (TimeTableUtils.EdgeCandidate) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val nativeActions = LocalUiStyle.current == UiStyle.LiquidGlass && LocalGlassHost.current != null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.irregular_node_pick)) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                candidates.forEach { c ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(if (LocalUiStyle.current == UiStyle.LiquidGlass) FlClashGlassShape(12f) else SleepyTheme.shapes.medium)
                            .background(
                                if (c.exists) MaterialTheme.colorScheme.secondaryContainer
                                else MaterialTheme.colorScheme.surfaceContainerHighest
                            )
                            .noRippleGlassClickable {
                                if (c.exists) onPickExisting(c.node) else onPickNew(c)
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (c.exists) {
                                stringResource(
                                    R.string.edge_node_range,
                                    c.node,
                                    c.start,
                                    c.end
                                )
                            } else {
                                stringResource(R.string.irregular_node_new, c.node)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (c.exists) colors.onSecondaryContainer else colors.onSurface
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                shape = if (nativeActions) null else SleepyTheme.Buttons.shape,
                colors = if (nativeActions) null else ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            ) { Text(stringResource(R.string.cancel), maxLines = if (nativeActions) Int.MAX_VALUE else 1) }
        }
    )
}

/** issue#23: 新建槽位 — 输入起止时间后加入 pendingEdgeInserts (保存时写回课表) */
@Composable
private fun NewEdgeSlotDialog(
    candidate: TimeTableUtils.EdgeCandidate,
    onConfirm: (start: String, end: String) -> Unit,
    onDismiss: () -> Unit
) {
    val nativeActions = LocalUiStyle.current == UiStyle.LiquidGlass && LocalGlassHost.current != null
    var start by remember { mutableStateOf("") }
    var end by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.irregular_node_new_title, candidate.node)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TimePickerField(
                    value = start,
                    onValueChange = { start = it },
                    label = stringResource(R.string.edge_insert_start_label),
                    modifier = Modifier.fillMaxWidth()
                )
                TimePickerField(
                    value = end,
                    onValueChange = { end = it },
                    label = stringResource(R.string.edge_insert_end_label),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = parseHm(start) != null && parseHm(end) != null,
                onClick = { onConfirm(start, end) },
                shape = if (nativeActions) null else SleepyTheme.Buttons.shape
            ) { Text(stringResource(R.string.edge_insert_ok), maxLines = if (nativeActions) Int.MAX_VALUE else 1) }
        },
        dismissButton = {
            Button(
                onClick = onDismiss,
                shape = if (nativeActions) null else SleepyTheme.Buttons.shape,
                colors = if (nativeActions) null else ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            ) { Text(stringResource(R.string.cancel), maxLines = if (nativeActions) Int.MAX_VALUE else 1) }
        }
    )
}

/** issue#23 §2.5: 已有槽位默认时间编辑 — 全局生效于所有引用该槽位的课程 */
@Composable
private fun SlotEditDialog(
    node: Int,
    initialStart: String,
    initialEnd: String,
    onConfirm: (start: String, end: String) -> Unit,
    onDismiss: () -> Unit
) {
    val nativeActions = LocalUiStyle.current == UiStyle.LiquidGlass && LocalGlassHost.current != null
    var start by remember(node) { mutableStateOf(initialStart) }
    var end by remember(node) { mutableStateOf(initialEnd) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.irregular_slot_edit_title, node)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TimePickerField(
                    value = start,
                    onValueChange = { start = it },
                    label = stringResource(R.string.edge_insert_start_label),
                    modifier = Modifier.fillMaxWidth()
                )
                TimePickerField(
                    value = end,
                    onValueChange = { end = it },
                    label = stringResource(R.string.edge_insert_end_label),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = parseHm(start) != null && parseHm(end) != null,
                onClick = { onConfirm(start, end) },
                shape = if (nativeActions) null else SleepyTheme.Buttons.shape
            ) { Text(stringResource(R.string.edge_insert_ok), maxLines = if (nativeActions) Int.MAX_VALUE else 1) }
        },
        dismissButton = {
            Button(
                onClick = onDismiss,
                shape = if (nativeActions) null else SleepyTheme.Buttons.shape,
                colors = if (nativeActions) null else ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            ) { Text(stringResource(R.string.cancel), maxLines = if (nativeActions) Int.MAX_VALUE else 1) }
        }
    )
}

/** 组色 — 课程级色源(基础信息卡): 整组统一色的唯一编辑入口
 *  (弹调色盘+全组确认; 选定的组色先进编辑页草稿, 点保存或创建课程时写进所有跟随组色的行,
 *  不保存直接退出不生效)。
 *  2026-09-15 用户令二次修正: 前面放组色一档, 各节次卡保留自己的颜色行。 */
@Composable
private fun GroupColorSection(
    groupSourceColorHex: String,
    onChangeGroupColor: () -> Unit,
    onResetGroupColor: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val hasCustom = CourseColorUtil.hasCustomColorHex(groupSourceColorHex)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.course_group_color),
            style = MaterialTheme.typography.labelLarge,
            color = colors.onSurfaceVariant
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(Modifier.padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                GroupColorSwatch(hex = groupSourceColorHex)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (hasCustom) groupSourceColorHex
                    else stringResource(R.string.color_group_auto),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (hasCustom) {
                    androidx.compose.material3.OutlinedButton(
                        onClick = onResetGroupColor,
                        shape = SleepyTheme.shapes.medium,
                    ) {
                        Text(stringResource(R.string.reset_group_color), style = MaterialTheme.typography.labelMedium)
                    }
                }
                Button(
                    onClick = onChangeGroupColor,
                    shape = SleepyTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                ) {
                    Text(stringResource(R.string.change_group_color), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

/** 颜色三态 — 开关 OFF = 跟组色(GROUP);开关 ON 后可切 AUTO/CUSTOM
 *  - GROUP(默认): colorState 留空,渲染按组色源取统一色
 *  - AUTO: 同 GROUP 但色相按块序号 + 黄金角(137.508°)发散,自动换色
 *  - CUSTOM: 用户在 ColorPickerDialog 里挑的固定 hex
 *  2026-09-15 用户令二次修正: 每张节次卡保留自己的颜色行; 改组色入口
 *  上移基础信息卡 GroupColorSection, OFF 态仅显示组色色块+hex。
 *  开关左侧文案固定「自定义颜色」(只描述开=什么, 不随开关态变)。 */
@Composable
internal fun ColorSection(
    block: MeetingBlockDraft,
    groupSourceColorHex: String,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val useDifferent = block.colorModeState != com.lingion.sleepy.data.entity.CourseColorMode.GROUP
    var showColorPicker by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.course_color),
                style = MaterialTheme.typography.labelLarge,
                color = colors.onSurfaceVariant,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 文案只描述开=什么 (2026-09-15 用户令): 静态「自定义颜色」, 不随开关态变
                Text(
                    text = stringResource(R.string.color_custom_switch),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant
                )
                Switch(
                    modifier = Modifier.testTag("course-color-custom-switch"),
                    enabled = enabled,
                    checked = useDifferent,
                    onCheckedChange = { on ->
                        block.colorModeState = if (on) {
                            // 第一次打开: 落 AUTO(自动散色), 用户可再切自定义
                            com.lingion.sleepy.data.entity.CourseColorMode.AUTO
                        } else {
                            com.lingion.sleepy.data.entity.CourseColorMode.GROUP
                        }
                    }
                )
            }
        }
        if (!useDifferent) {
            // OFF = 跟随组色: 仅显示组色 (改组色入口在基础信息卡组色节)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GroupColorSwatch(hex = groupSourceColorHex)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (CourseColorUtil.hasCustomColorHex(groupSourceColorHex)) groupSourceColorHex
                    else stringResource(R.string.color_group_auto),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant
                )
            }
        }
        if (useDifferent) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 自动 — 按块序号散色(渲染时由 hueForCourse 计算)
                AutoColorDot(
                    modifier = Modifier.testTag("course-color-auto"),
                    enabled = enabled,
                    selected = block.colorModeState == com.lingion.sleepy.data.entity.CourseColorMode.AUTO,
                    onClick = {
                        block.colorModeState = com.lingion.sleepy.data.entity.CourseColorMode.AUTO
                        block.colorState = ""
                    }
                )
                // 自定义 — 弹出调色盘选固定色
                CustomColorDot(
                    modifier = Modifier.testTag("course-color-custom"),
                    enabled = enabled,
                    hex = block.colorState.takeIf {
                        it.isNotBlank() && block.colorModeState == com.lingion.sleepy.data.entity.CourseColorMode.CUSTOM
                    },
                    onClick = { showColorPicker = true }
                )
                if (block.colorModeState == com.lingion.sleepy.data.entity.CourseColorMode.CUSTOM && block.colorState.isNotBlank()) {
                    Text(
                        text = block.colorState,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showColorPicker) {
        ColorPickerDialog(
            initialHex = block.colorState.ifBlank { "#FF6750A4" },
            onConfirm = { hex ->
                block.colorState = hex
                block.colorModeState = com.lingion.sleepy.data.entity.CourseColorMode.CUSTOM
                showColorPicker = false
            },
            onDismiss = { showColorPicker = false }
        )
    }
}

/** GROUP 模式组色色块 — 有自定义组色显示色块, 无则显示 AUTO 黄金角中性色 */
@Composable
private fun GroupColorSwatch(hex: String) {
    val hasCustom = CourseColorUtil.hasCustomColorHex(hex)
    val swatchColor: Color = if (hasCustom) {
        runCatching { Color(android.graphics.Color.parseColor(hex)) }
            .getOrDefault(MaterialTheme.colorScheme.surfaceVariant)
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    Box(
        modifier = Modifier
            .size(20.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(swatchColor)
    )
}

/** 按周次跨度: 选中周的最小/最大值 (只计 1..maxWeek 内的周), 无有效周时为 null。 */
internal fun weekSpanOf(weeks: Set<Int>, maxWeek: Int): Pair<Int, Int>? {
    val inRange = weeks.filter { it in 1..maxWeek }
    val lo = inRange.minOrNull() ?: return null
    val hi = inRange.maxOrNull() ?: return null
    return lo to hi
}

/** 切换一周的选中状态, 返回新集合 (不改入参)。 */
internal fun toggleWeek(selected: Set<Int>, week: Int): Set<Int> =
    if (week in selected) selected - week else selected + week

/** 首次切到按周次时的初值: 当前起止周区间夹进 1..maxWeek。 */
internal fun weeksFromRange(start: Int, end: Int, maxWeek: Int): Set<Int> =
    (maxOf(start, 1)..minOf(end, maxWeek)).toSet()

/** 保存写入的起止周: 按周次且有显式选择时取选中周的最小/最大值, 其余沿用起止周。 */
internal fun weekBoundsForSave(block: MeetingBlockDraft): Pair<Int, Int> {
    val picked = block.selectedWeeks
    if (block.weekType != 3 || picked.isEmpty()) return block.startWeek to block.endWeek
    return (picked.minOrNull() ?: block.startWeek) to (picked.maxOrNull() ?: block.endWeek)
}

/** 按周次多选: 1..maxWeek 每行 7 个, 不透明色块, 不叠加玻璃。 */
@Composable
private fun MultiWeekPicker(
    maxWeek: Int,
    selectedWeeks: Set<Int>,
    onToggleWeek: (Int) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val controlShape = if (LocalUiStyle.current == UiStyle.LiquidGlass) {
        FlClashGlassShape(12f)
    } else {
        SleepyTheme.shapes.medium
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.week_pick_summary, selectedWeeks.count { it in 1..maxWeek }),
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant
        )
        (1..maxWeek).toList().chunked(7).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                row.forEach { week ->
                    val selected = week in selectedWeeks
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(controlShape)
                            .background(if (selected) colors.primary else colors.surfaceContainerHighest)
                            .noRippleGlassClickable { onToggleWeek(week) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = week.toString(),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                            color = if (selected) colors.onPrimary else colors.onSurface
                        )
                    }
                }
                if (row.size < 7) repeat(7 - row.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun MultiDayPicker(
    selectedDays: Set<Int>,
    onToggleDay: (Int) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val controlShape = if (LocalUiStyle.current == UiStyle.LiquidGlass) {
        FlClashGlassShape(12f)
    } else {
        SleepyTheme.shapes.medium
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in listOf((1..4).toList(), (5..7).toList())) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEach { day ->
                    val selected = day in selectedDays
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(controlShape)
                            .background(if (selected) colors.primary else colors.surfaceContainerHighest)
                            .noRippleGlassClickable { onToggleDay(day) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = DateUtils.localizedDay(day, LocalContext.current),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                            color = if (selected) colors.onPrimary else colors.onSurface
                        )
                    }
                }
                if (row.size < 4) repeat(4 - row.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun NumberField(
    label: String,
    value: Int,
    min: Int,
    max: Int,
    modifier: Modifier = Modifier,
    shape: CornerBasedShape,
    colors: androidx.compose.material3.TextFieldColors,
    onChange: (Int) -> Unit
) {
    var text by remember { mutableStateOf(value.toString()) }

    // 仅在外部 value 变化且用户当前文本为空/不匹配时同步
    LaunchedEffect(value) {
        val parsed = text.toIntOrNull()
        if (parsed != value && text.isNotEmpty()) {
            text = value.toString()
        }
    }

    TextField(
        value = text,
        onValueChange = { txt ->
            text = txt
            if (txt.isEmpty()) {
                // 清空时回调最小值，保证 model 有合法值
                onChange(min)
            } else {
                val v = txt.toIntOrNull()
                if (v != null) {
                    onChange(v.coerceIn(min, max))
                }
                // 非数字字符不回调，但保留 text 让用户继续编辑
            }
        },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
        shape = shape,
        colors = colors
    )
}

// ── 课程颜色选择器 ──

@Composable
private fun AutoColorDot(selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    // IconButton 包裹 — 裸 32dp 圆点的涟漪半径过小且无 48dp 最小触达区
    IconButton(onClick = onClick, modifier = modifier, enabled = enabled) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(
                    if (selected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant
                )
        ) {
            Text(
                text = stringResource(R.string.label_from),
                fontSize = 11.sp,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}

@Composable
private fun CustomColorDot(hex: String?, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = if (hex != null) {
        runCatching { Color(android.graphics.Color.parseColor(hex)) }
            .getOrDefault(MaterialTheme.colorScheme.surfaceVariant)
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    // IconButton 包裹 — 裸 32dp 圆点的涟漪半径过小且无 48dp 最小触达区
    IconButton(onClick = onClick, modifier = modifier, enabled = enabled) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(c)
        ) {
            if (hex == null) {
                Text(
                    text = "＋",
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }
    }
}
