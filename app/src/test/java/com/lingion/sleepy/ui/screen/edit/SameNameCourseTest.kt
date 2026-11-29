package com.lingion.sleepy.ui.screen.edit

import androidx.arch.core.executor.ArchTaskExecutor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.R
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.data.AppDatabase
import com.lingion.sleepy.data.entity.CourseColorMode
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.data.repository.ScheduleRepository
import com.lingion.sleepy.data.undo.UndoManager
import com.lingion.sleepy.ui.component.liquidglass.LocalDockInputTimeNanos
import com.lingion.sleepy.ui.screen.schedule.ScheduleViewModel
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import com.lingion.sleepy.util.AppPrefs
import com.lingion.sleepy.util.DateUtils
import com.lingion.sleepy.util.TimeTableUtils
import com.lingion.sleepy.widget.notification.ReminderRescheduler
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLog
import java.io.Closeable
import java.lang.management.ManagementFactory
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

/**
 * 同名课程新模式 (用户定令 2026-11-29)。
 * 新建课程时课名与当前课表里已有的课同名: 课名输入框正下方出红字「已存在同名课程」, 只给两条路:
 * 改名, 或者「在同名课程基础上修改」。后者把本页就地转成那门课的编辑页, 填过的时段和组色草稿一起带过去;
 * 没动过的空白卡不算填过 (这一条和回填后的落地由 GroupColorSavePipelineTest 锁)。
 *
 * 锁定契约:
 * 1. 提示永远紧跟课名输入框下方 (排在别名输入框之前), 字是红色, 「改名」在前,
 *    「在同名课程基础上修改」在后;
 * 2. 同名口径与归组一致: 忽略大小写和首尾空格; 只看当前课表;
 * 3. 课名仍然同名时「创建课程」不可点, 改名后提示消失、按钮恢复;
 * 4. 「改名」把输入光标放回课名输入框;
 * 5. 「在同名课程基础上修改」: 页面变成那门课的编辑页, 带过来的时段排在已有时段之后, 先后不变;
 *    页面落在带过来的第一张卡上并把它展开, 别的卡保持原样;
 *    转换本身不写库; 保存后已有的行逐字节不变, 带过来的时段并进这门课并跟随组色;
 * 6. 带过来的时段填得不完整时, 提示只挂在它自己那张卡上 (带过来的卡和本课的时段编号不重复);
 * 7. 新页上新建的槽位跟着用它的那张卡一起带过去, 保存时和课程一起落库;
 * 8. 转换后不保存直接返回: 库里一行不动, 也不留撤回快照;
 * 9. 新页上选过的组色带进编辑页, 保存时写进整门课;
 * 10. 从空格子进来的简版表单同样有这条提示,「改名」同样把光标放回课名框, 带过去的就是点中的那一格;
 * 11. 编辑已有课程时不出这条提示。
 *
 * 全程走真实界面 (AddCourseScreen) + 真实 ScheduleViewModel + 内存库 + 真实仓库。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "zh-rUS-w360dp-h640dp-port-xhdpi", application = SleepyApp::class)
class SameNameCourseTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var app: SleepyApp
    private lateinit var db: AppDatabase
    private lateinit var repo: ScheduleRepository
    private lateinit var model: ScheduleViewModel
    @Volatile private var saved = false
    @Volatile private var backed = false

    private val table = TimeTableEntity(id = 1, name = "Table", startDate = "2026-09-07",
        maxWeek = 16, createdAt = 0, isDefault = true)

    companion object {
        private const val GROUP_COLOR = "#FF3399DD"
        private const val OWN_COLOR = "#FFAA0000"
        private const val MB = 1024 * 1024
        private val HEX = Regex("^#[0-9A-F]{8}$")

        /** 一次等待拖过这么久还不成立, 才开始看主线程停在哪 (正常等待远短于此, 不去打扰)。 */
        private const val SAMPLE_STACKS_AFTER_NS = 2_000_000_000L

        /** 等待期间多久记一次页面的样子。 */
        private const val SAMPLE_PAGE_EVERY_NS = 150_000_000L

        /** 临时 (查清后删): 一次等待拖过这么久才成立, 就带着现场报失败。 */
        private const val SLOW_WAIT_MS = 3_000L
    }

    private fun row(id: Long, day: Int, node: Int, color: String, mode: Int) = CourseEntity(
        id = id, tableId = 1, groupId = "math", courseName = "Math", day = day,
        startNode = node, step = 2, startWeek = 1, endWeek = 16, color = color, colorMode = mode)

    /** 当前课表里已有的「Math」: 两行跟随组色 (自定义色), 一行自己的颜色。都不在周一 1-2 节。 */
    private val existing = listOf(
        row(1, day = 3, node = 3, color = GROUP_COLOR, mode = CourseColorMode.GROUP),
        row(2, day = 5, node = 1, color = GROUP_COLOR, mode = CourseColorMode.GROUP),
        row(3, day = 2, node = 7, color = OWN_COLOR, mode = CourseColorMode.CUSTOM),
    )

    @Before fun setup() {
        testStart = System.nanoTime()
        pageShown = false
        waits = 0
        quietWaits = false
        lastWait = null
        pageChanges.clear()
        roomLog.clear()
        app = ApplicationProvider.getApplicationContext()
        SleepyApp::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, app)
        // 每件活排进线程池、每条查询真正开跑、每件活跑完, 三个时刻各记一笔 (第几纳秒、哪个线程、哪条语句)。
        // 线程池还是 Room 默认的那一池: 整个测试进程共用, 别的测试留下的活也占着它, 要看的就是它忙不忙。
        // (协程跑在线程池线程上时线程名会被改成 @COROUTINE#N, 所以记线程编号)
        db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor(loggedRoomExecutor())
            .setQueryCallback(
                RoomDatabase.QueryCallback { sql, args ->
                    roomLog.add("${System.nanoTime()} t${Thread.currentThread().id} ${oneLine(sql)} [${args.joinToString(",")}]")
                },
                Executor { it.run() },
            )
            .build()
        repo = ScheduleRepository(db)
        SleepyApp::class.java.getDeclaredField("repository\$delegate").apply { isAccessible = true }.set(app, lazyOf(repo))
        ReminderRescheduler.resetForTest()
        AppPrefs.setHolidayTransfers(app, table.id, emptyList())
        runBlocking {
            db.timeTableDao().insert(table)
            db.courseDao().insertAll(existing)
        }
        compose.runOnIdle { model = ScheduleViewModel() }
        UndoManager.clear()
    }

    @After fun cleanup() {
        val job = model.viewModelScope.coroutineContext[Job]!!
        compose.runOnIdle { model.viewModelScope.cancel() }
        // 取消是异步的, 等 Room 的观察协程收尾后再关连接池
        compose.waitUntil(10_000) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            job.isCompleted
        }
        ReminderRescheduler.resetForTest()
        db.close()
        UndoManager.clear()
    }

    /**
     * 等条件成立, 最多 10 秒 (真实时间)。超时不是只报一句「没等到」: 把这几秒里检查了多少次、
     * 时间花在哪、页面停在哪、数据库收到了哪些查询、数据库线程在干什么一起写进报错。
     * CI 只留日志的最后几百行, 也不上传测试报告, 所以这些信息跟着失败信息走。
     */
    private fun waitFor(predicate: () -> Boolean) {
        val start = System.nanoTime()
        var checks = 0
        var longestPauseMs = 0L
        var lastCheck = start
        var lastSample = start
        val gcAtStart = gcSnapshot()
        val clockAtStart = compose.mainClock.currentTime
        val queriesBefore = roomLog.size
        val logsBefore = runCatching { ShadowLog.getLogs().size }.getOrDefault(-1)
        waits++
        lastPageState = null
        MainThreadSampler(start + SAMPLE_STACKS_AFTER_NS).use { sampler ->
            try {
                compose.waitUntil(10_000) {
                    val now = System.nanoTime()
                    if (checks > 0) longestPauseMs = maxOf(longestPauseMs, (now - lastCheck) / 1_000_000)
                    lastCheck = now
                    checks++
                    shadowOf(android.os.Looper.getMainLooper()).idle()
                    val met = predicate()
                    // 页面挂上去之前不查语义树: 没有页面根时查一次先空等两秒
                    if (pageShown && (met || now - lastSample >= SAMPLE_PAGE_EVERY_NS)) {
                        lastSample = now
                        notePageState("$waits, +${(now - start) / 1_000_000} ms${if (met) ", condition met" else ""}")
                    }
                    met
                }
            } catch (e: ComposeTimeoutException) {
                throw AssertionError(
                    "Condition still not satisfied after 10 s: $checks checks over " +
                        "${(System.nanoTime() - start) / 1_000_000} ms, longest pause between two checks " +
                        "$longestPauseMs ms, main clock advanced ${compose.mainClock.currentTime - clockAtStart} ms. " +
                        "Garbage collection during the wait: " + gcSince(gcAtStart) + ".\n" +
                        "Main thread during the wait:\n  " + sampler.report() + "\n" +
                        "Page changes over the recent waits (the first two and the last twelve):\n  " +
                        recentPageChanges().joinToString("\n  ").ifEmpty { "none recorded" } + "\n" +
                        "Queries (queued to the database's thread pool, started, finished; from two seconds before " +
                        "the wait until now):\n  " + guarded { queryTimeline(start) } + "\n" +
                        "Backfill query (the existing course's slots):\n  " + guarded { backfillQueryState(start) } + "\n" +
                        "Warnings and errors logged during the wait:\n  " +
                        guarded { warningsSince(logsBefore) } + "\n" +
                        waitReport(), e)
            }
        }
        val runtime = Runtime.getRuntime()
        val pool = runCatching { roomPool() }.getOrNull()
        lastWaitStart = start
        val tookMs = (System.nanoTime() - start) / 1_000_000
        lastWait =
            "met after $tookMs ms: $checks checks, longest pause $longestPauseMs ms, " +
                "main clock advanced ${compose.mainClock.currentTime - clockAtStart} ms, gc " + gcSince(gcAtStart) +
                ", heap used ${(runtime.totalMemory() - runtime.freeMemory()) / MB} of ${runtime.maxMemory() / MB} MB" +
                (pool?.let { ", pool ${it.poolSize} threads, ${it.activeCount} busy, ${it.queue.size} queued" } ?: "") +
                ", queries ${roomLog.size - queriesBefore}"
        // 临时 (查清后删): 成功的等待也打一行, 量 CI 上每次等待的真实耗时、堆和线程池占用, 带上页面此刻的样子
        if (!quietWaits) {
            println("WAIT $waits (+${(System.nanoTime() - testStart) / 1_000_000} ms since setup) $lastWait, page " +
                (if (pageShown) lastPageState ?: "unreadable" else "not shown yet"))
        }
        // 临时 (查清后删): 拖过 3 秒才成立的等待, 带着现场直接报失败 (CI 只在测试失败时才打印它的输出)
        if (tookMs > SLOW_WAIT_MS) {
            throw AssertionError("Condition met, but only after $tookMs ms (normally well below one second). $lastWait.\n" +
                "Backfill query (the existing course's slots):\n  " + guarded { backfillQueryState(start) } + "\n" +
                waitReport())
        }
    }

    private val pageChanges = ArrayDeque<String>()
    private val roomLog = ConcurrentLinkedQueue<String>()
    private var lastPageState: String? = null
    private var lastWait: String? = null
    private var lastWaitStart = 0L
    private var waits = 0
    private var pageShown = false
    private var testStart = System.nanoTime()
    private var quietWaits = false

    private fun oneLine(sql: String) = sql.replace(Regex("\\s+"), " ").take(120)
    private fun nanoOf(entry: String) = entry.substringBefore(' ').toLong()
    private fun threadOf(entry: String) = entry.split(' ')[1]

    /**
     * Room 默认那池线程原样用, 只是在每件活排进池时和跑完时各记一笔。跑完那一笔带着它在池里等了多久、跑了多久。
     * (保存事务里的查询在事务自己的线程上直接执行, 不经过这里, 只有开跑的那一笔)
     */
    private fun loggedRoomExecutor(): Executor {
        val shared = ArchTaskExecutor.getIOThreadExecutor()
        return Executor { work ->
            val queued = System.nanoTime()
            roomLog.add("$queued queued")
            shared.execute {
                val started = System.nanoTime()
                try {
                    work.run()
                } finally {
                    val finished = System.nanoTime()
                    val waited = (started - queued) / 1_000_000
                    val ran = (finished - started) / 1_000_000
                    roomLog.add("$finished t${Thread.currentThread().id} finished (queued $waited ms, ran $ran ms)")
                }
            }
        }
    }

    /** 等待开始前两秒到此刻的查询记录, 最后 [limit] 笔: 相对等待开始的毫秒数 (负数是等待开始前的)。 */
    private fun queryTimeline(start: Long, limit: Int = 24): String {
        val entries = roomLog.toList().dropWhile { nanoOf(it) < start - 2_000_000_000L }
        if (entries.isEmpty()) return "none (not even in the two seconds before the wait)"
        val head = "${entries.size} since two seconds before the wait" + (if (entries.size > limit) ", last $limit:" else ":")
        return head + "\n  " + entries.takeLast(limit).joinToString("\n  ") {
            val ms = (nanoOf(it) - start) / 1_000_000
            (if (ms < 0) "$ms ms " else "+$ms ms ") + it.substringAfter(' ')
        }
    }

    /** 回填同名课靠的那条查询 (按课程组查课程) 的下落: 等待开始前还是开始后开跑的, 跑完没有。 */
    private fun backfillQueryState(start: Long): String {
        val entries = roomLog.toList()
        val index = entries.indexOfLast { it.contains("FROM courses") && it.contains("groupId") }
        if (index < 0) return "never started in this test (neither before nor during the wait)"
        val query = entries[index]
        val ms = (nanoOf(query) - start) / 1_000_000
        val whenText = if (ms < 0) "${-ms} ms before the wait began" else "+$ms ms into the wait"
        val end = entries.drop(index + 1).firstOrNull { threadOf(it) == threadOf(query) }
        val after = (if (end == null) System.nanoTime() else nanoOf(end)) - nanoOf(query)
        return when {
            end == null -> "started $whenText, still running after ${after / 1_000_000} ms"
            end.contains(" finished (") -> "started $whenText, finished after ${after / 1_000_000} ms"
            else -> "started $whenText, the thread moved on to another query after ${after / 1_000_000} ms " +
                "(inside a save transaction the end of a query leaves no mark)"
        }
    }

    /** 等待开始以来系统日志里的警告和错误, 最后 12 条。别的测试可能关掉了 Robolectric 的日志记录, 那就照实说。 */
    private fun warningsSince(from: Int): String {
        if (from < 0) return "not counted (log capture is off in this process)"
        return ShadowLog.getLogs().drop(from).filter { it.type >= android.util.Log.WARN }
            .takeLast(12)
            .joinToString("\n  ") { item ->
                val error = item.throwable?.let { " (${it.javaClass.name}: ${it.message?.take(160)})" } ?: ""
                "[${item.tag}] ${item.msg?.take(220)}$error"
            }
            .ifEmpty { "none" }
    }

    /** 一节读不出来不影响其余的。 */
    private fun guarded(body: () -> String): String =
        try { body() } catch (e: Throwable) { "not available (${e.javaClass.simpleName}: ${e.message?.take(160)})" }

    /** 每次等待里页面每变一次样子就记一笔, 只留最近 40 笔, 超时时随失败信息报出来。 */
    private fun notePageState(tag: String) {
        val state = try {
            pageState()
        } catch (e: IllegalStateException) {
            if (e.message?.contains("compose hierarchies") == true) "no page yet" else "unreadable (${e.javaClass.simpleName})"
        } catch (e: Throwable) {
            "unreadable (${e.javaClass.simpleName})"
        }
        if (state == lastPageState) return
        lastPageState = state
        pageChanges.addLast("wait $tag: $state")
        if (pageChanges.size > 40) pageChanges.removeFirst()
    }

    /** 最近记下的页面变化: 最早的两笔和最近的十二笔。CI 日志只留最后几百行, 报错不能太长。 */
    private fun recentPageChanges(): List<String> {
        val all = pageChanges.toList()
        return (all.take(2) + all.takeLast(12)).distinct()
    }

    /** 此刻是哪一页, 每张时段卡的标题和它在页面里的纵向位置 (px), 以及列表的滚动位置和可滚动高度 (px)。整棵语义树只取一次。 */
    private fun pageState(): String {
        val prefix = slotTitle(0).substringBefore('0')
        val nodes = semanticsTree()
        fun texts(node: SemanticsNode) = node.config.getOrNull(SemanticsProperties.Text)?.map { it.text }.orEmpty()
        val titles = nodes.mapNotNull { node ->
            val title = texts(node).firstOrNull { it.startsWith(prefix) } ?: return@mapNotNull null
            val top = node.positionInRoot.y.toInt()
            "$title[y $top, height ${node.size.height}]"
        }.distinct()
        val list = nodes.firstOrNull { it.config.contains(SemanticsActions.ScrollToIndex) }
        val range = list?.config?.getOrNull(SemanticsProperties.VerticalScrollAxisRange)
        val scroll = range?.let { "${it.value.invoke().toInt()}/${it.maxValue.invoke().toInt()}" } ?: "no list"
        val page = when {
            nodes.any { app.getString(R.string.edit_course) in texts(it) } -> "edit page"
            nodes.any { app.getString(R.string.create_course) in texts(it) } -> "new page"
            else -> "no page title"
        }
        return "$page: titles {" + titles.joinToString(", ").ifEmpty { "no card" } + "}, scroll $scroll"
    }

    private fun semanticsTree(): List<SemanticsNode> {
        fun collect(node: SemanticsNode, out: MutableList<SemanticsNode>) {
            out += node
            node.children.forEach { collect(it, out) }
        }
        val out = mutableListOf<SemanticsNode>()
        compose.onAllNodes(SemanticsMatcher("any") { true }).fetchSemanticsNodes().forEach { collect(it, out) }
        return out
    }

    private fun gcSnapshot(): Map<String, Pair<Long, Long>> =
        ManagementFactory.getGarbageCollectorMXBeans().associate { it.name to (it.collectionCount to it.collectionTime) }

    /** 这段时间里各路垃圾回收各收了几次、一共停了多久; 一次没收就直说。 */
    private fun gcSince(before: Map<String, Pair<Long, Long>>): String =
        ManagementFactory.getGarbageCollectorMXBeans().mapNotNull { bean ->
            val old = before[bean.name] ?: (0L to 0L)
            val count = bean.collectionCount - old.first
            if (count <= 0L) null
            else "${bean.name}: $count collection${if (count == 1L) "" else "s"}, ${bean.collectionTime - old.second} ms"
        }.joinToString("; ").ifEmpty { "no collections" }

    /**
     * 等待超时时页面停在哪、数据库线程在干什么。CI 日志只留最后几百行, 也不上传测试报告,
     * 所以这些信息跟着失败信息一起出来。每一节单独保护, 一节读不出来不影响其余的。
     * 线程池的情况先看, 最后才向数据库发探测查询 (它自己也要排进这个池)。
     */
    private fun waitReport(): String {
        val memory = Runtime.getRuntime()
        return listOf(
            "Page now: " + guarded { pageState() },
            "Compose: " + guarded { if (compose.hasPendingWork()) "still has pending work" else "no pending work" },
            "ViewModel: " + guarded {
                "selected table ${model.state.value.selectedTableId}, current table ${model.state.value.effectiveCurrentTable?.id}, " +
                    "${model.state.value.courses.size} courses"
            },
            "Heap: " + guarded { "max ${memory.maxMemory() / MB} MB, used ${(memory.totalMemory() - memory.freeMemory()) / MB} MB" },
            "Room thread pool (shared by the whole test process; this database's queries are queued there):\n  " + guarded {
                val pool = roomPool()
                "${pool.poolSize} threads, ${pool.activeCount} busy, ${pool.queue.size} queued, largest so far ${pool.largestPoolSize}"
            },
            "Room threads:\n  " + guarded { roomThreads() },
            "Database: " + guarded { databaseProbe() },
        ).joinToString("\n")
    }

    /**
     * 问一次数据库多久能回话。线程池被占满时这条查询自己也回不来, 带超时也一样
     * (取消要等排到它才生效), 所以放到另一条线程上等, 最多等两秒。
     */
    private fun databaseProbe(): String {
        val probe = java.util.concurrent.FutureTask { runBlocking { repo.getGroupCourses(table.id, "math").size } }
        Thread(probe, "report-database-probe").apply { isDaemon = true }.start()
        val started = System.nanoTime()
        return try {
            val rows = probe.get(2, java.util.concurrent.TimeUnit.SECONDS)
            "group query returned $rows rows in ${(System.nanoTime() - started) / 1_000_000} ms"
        } catch (e: java.util.concurrent.TimeoutException) {
            "no answer within 2 s"
        }
    }

    /** Room 默认把查询交给整个测试进程共用的一池线程 (名字从 arch_disk_io_0 起), 别的测试留下的活会占着它。 */
    private fun roomPool(): java.util.concurrent.ThreadPoolExecutor {
        val shared = ArchTaskExecutor.getInstance()
        val owners = listOf(shared) + shared.javaClass.declaredFields
            .filter { androidx.arch.core.executor.TaskExecutor::class.java.isAssignableFrom(it.type) }
            .map { it.apply { isAccessible = true }.get(shared) }
        for (owner in owners) {
            val field = owner.javaClass.declaredFields
                .firstOrNull { java.util.concurrent.ExecutorService::class.java.isAssignableFrom(it.type) } ?: continue
            return field.apply { isAccessible = true }.get(owner) as java.util.concurrent.ThreadPoolExecutor
        }
        error("no thread pool inside ${shared.javaClass.name}")
    }

    private fun roomThreads(): String {
        val me = Thread.currentThread()
        return Thread.getAllStackTraces().filter { (thread, frames) ->
            thread !== me && (thread.name.startsWith("arch_") || frames.any {
                it.className.startsWith("androidx.room") || it.className.contains("sqlite", ignoreCase = true) ||
                    it.className.startsWith("com.lingion.sleepy")
            })
        }.entries.sortedBy { it.key.name }.take(14)
            .joinToString("\n  ") { (thread, frames) -> "${thread.name} [${thread.state}]: " + brief(frames) }
            .ifEmpty { "none" }
    }

    /** 一条线程栈只留应用和数据库这几帧, 虚拟机和线程池自己的帧不报。 */
    private fun brief(frames: Array<StackTraceElement>): String =
        frames.filterNot {
            it.className.startsWith("java.util.concurrent") || it.className == "java.lang.Thread" ||
                it.className.startsWith("jdk.internal") || it.className.startsWith("java.lang.ref.")
        }.take(6)
            .joinToString(" <- ") { "${it.className.substringAfterLast('.')}.${it.methodName}(${it.fileName}:${it.lineNumber})" }
            .ifEmpty { "waiting for work" }

    /** 让可能还在飞行中的写库协程跑完, 之后的「什么都没发生」断言才作数。 */
    private fun settle() {
        repeat(20) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            rows()
            Thread.sleep(25)
        }
        compose.waitForIdle()
    }

    private fun rows() = runBlocking { repo.getCourses(table.id) }

    private fun rowById(id: Long) = rows().single { it.id == id }

    private val hexMatcher = SemanticsMatcher("hex color text") { node ->
        node.config.contains(SemanticsProperties.Text) &&
            node.config[SemanticsProperties.Text].any { HEX.matches(it.text) }
    }

    /** 界面上所有八位十六进制颜色值文字。 */
    private fun hexTexts(): List<String> = compose.onAllNodes(hexMatcher)
        .fetchSemanticsNodes().flatMap { node -> node.config[SemanticsProperties.Text].map { it.text } }

    private val warning get() = app.getString(R.string.course_name_exists)
    private val renameText get() = app.getString(R.string.course_name_rename)
    private val modifyText get() = app.getString(R.string.course_name_modify_existing)

    private fun warningNode() = compose.onNodeWithText(warning)
    private fun renameNode() = compose.onNodeWithText(renameText)
    private fun modifyNode() = compose.onNodeWithText(modifyText)
    private fun nameField() = compose.onNode(hasSetTextAction() and hasText(app.getString(R.string.course_name_required)))
    private fun aliasField() = compose.onNode(hasSetTextAction() and hasText(app.getString(R.string.course_alias)))

    private fun waitForPrompt() = waitFor { compose.onAllNodesWithText(warning).fetchSemanticsNodes().isNotEmpty() }

    /** 进页面: 先等 ViewModel 选好课表、把当前课表的课程装进来, 同名提示靠的就是这份课程列表。 */
    private fun show(editingCourse: CourseEntity? = null, initialSlot: InitialCourseSlot? = null) {
        val expectedIds = runBlocking { db.courseDao().getByTable(table.id) }.map { it.id }.toSet()
        waitFor {
            model.state.value.effectiveCurrentTable?.id == table.id &&
                model.state.value.courses.map { it.id }.toSet() == expectedIds
        }
        saved = false
        backed = false
        compose.setContent {
            CompositionLocalProvider(LocalDockInputTimeNanos provides { compose.mainClock.currentTime * 1_000_000L }) {
                SleepyThemeProvider(darkTheme = false, themeKey = "default") {
                    AddCourseScreen(
                        onBack = { backed = true },
                        onSaved = { saved = true },
                        editingCourse = editingCourse,
                        initialSlot = initialSlot,
                        viewModel = model,
                    )
                }
            }
        }
        pageShown = true
        if (initialSlot == null) {
            compose.onNodeWithText(app.getString(if (editingCourse != null) R.string.edit_course else R.string.create_course))
                .assertExists()
        }
    }

    private fun typeName(name: String) = nameField().performTextReplacement(name)

    /** 滚到某个控件: 能按项滚动的列表先滚到那一项 (保证它已组合), 再把它滚进屏幕。 */
    private fun scrollTo(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        val paged = compose.onAllNodes(hasScrollToNodeAction())
        if (paged.fetchSemanticsNodes().isNotEmpty()) paged[0].performScrollToNode(matcher)
        return compose.onNode(matcher).performScrollTo()
    }

    private fun slotTitle(n: Int) = app.getString(R.string.slot_n, n)

    /** 点保存按钮 ([button], 新建页上叫「创建课程」), 等保存完成的回调到达。 */
    private fun save(button: Int = R.string.save_course) {
        scrollTo(hasText(app.getString(button))).performClick()
        waitFor { saved }
    }

    private fun back() {
        compose.onNodeWithContentDescription(app.getString(R.string.back)).performClick()
        assertTrue(backed)
    }

    /**
     * 点「在同名课程基础上修改」, 等页面变成那门课的编辑页、本课已有的时段回填完成; 返回带过来的第一张卡的标题。
     * 带过来的第一张卡永远排在本课已有的时段之后 (标题是「时段 N」, N = 已有时段数 + 1);
     * 页面自动落在它上面并把它展开: 它露在屏幕最上面, 紧挨着它上面那张卡 (本课最后一个时段) 在屏幕外。
     */
    private fun switchToTheExistingCourse(): String {
        scrollTo(hasText(modifyText)).performClick()
        compose.onNodeWithText(app.getString(R.string.edit_course)).assertIsDisplayed()
        warningNode().assertDoesNotExist()
        val carriedTitle = slotTitle(existing.size + 1)
        waitFor { compose.onAllNodesWithText(carriedTitle).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(carriedTitle).assertIsDisplayed()
        assertExpanded(carriedTitle)
        compose.onAllNodesWithText(slotTitle(existing.size)).assertCountEquals(0)
        return carriedTitle
    }

    /** 标题为 [title] 的那张卡, 摘要里写着星期几 (1 = 周一 ... 7 = 周日)。卡收起时摘要照样显示。 */
    private fun cardDays(title: String): Set<Int> {
        val texts = compose.onNodeWithText(title).fetchSemanticsNode()
            .config[SemanticsProperties.Text].map { it.text }
        return (1..7).filterTo(mutableSetOf()) { day -> texts.any { it.contains(DateUtils.localizedDay(day, app)) } }
    }

    /**
     * 打开第一张卡里「非常规节次」的开关, 停在选节次的对话框上。这一行只有开关本身能点, 文字不能点:
     * 取竖直中点离这行文字最近的那个开关 (页面上还有别的开关, 其中一个不占位置, 中点在左上角)。
     */
    private fun turnOnIrregularNodes() {
        val label = app.getString(R.string.irregular_node_switch)
        scrollTo(hasText(label))
        fun middle(bounds: androidx.compose.ui.unit.DpRect) = (bounds.top.value + bounds.bottom.value) / 2
        val labelMiddle = middle(compose.onNodeWithText(label).getBoundsInRoot())
        val switches = compose.onAllNodes(isToggleable())
        val nearest = (0 until switches.fetchSemanticsNodes().size)
            .minByOrNull { i -> abs(middle(switches[i].getBoundsInRoot()) - labelMiddle) }!!
        switches[nearest].performClick()
        compose.onNodeWithText(app.getString(R.string.irregular_node_pick)).assertExists()
    }

    /** 这张卡现在是展开还是收起的: 看卡标题上的状态, 不去数卡里的控件 (卡里滚出屏幕的控件照样在语义树里)。 */
    private fun assertExpanded(title: String) = assertAccordionState(title, R.string.accordion_expanded)
    private fun assertCollapsed(title: String) = assertAccordionState(title, R.string.accordion_collapsed)
    private fun assertAccordionState(title: String, state: Int) = compose.onNodeWithText(title)
        .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, app.getString(state)))

    /** 点一个时间输入框, 时间选择盘不动直接点确定 (选择盘默认停在 08:00)。 */
    private fun pickTimeWithTheDefault(label: String) {
        compose.onNodeWithText(label).performClick()
        compose.onNodeWithText(app.getString(R.string.select_time)).assertExists()
        compose.onNodeWithText(app.getString(R.string.ok)).performClick()
        compose.onNodeWithText(app.getString(R.string.select_time)).assertDoesNotExist()
    }

    /** 组色一栏 (基础信息卡里) 当前显示的颜色值: 先滚回基础信息卡再读。 */
    private fun shownGroupColors(): List<String> {
        scrollTo(hasText(app.getString(R.string.change_group_color)))
        return hexTexts()
    }

    /** 点「改组色」, 在取色盘点一下色相滑条正中, 依次点「确定」和确认框里的确认; 返回选中色。 */
    private fun pickAndConfirmAnotherGroupColor(): String {
        scrollTo(hasText(app.getString(R.string.change_group_color))).performClick()
        compose.onNodeWithTag("color-hue-slider").performTouchInput { click() }
        compose.waitForIdle()
        val picked = hexTexts().single { it != GROUP_COLOR }
        compose.onNodeWithText(app.getString(R.string.ok)).performClick()
        compose.onNodeWithText(app.getString(R.string.group_color_confirm_title)).assertExists()
        compose.onNodeWithText(picked).assertExists()
        compose.onNodeWithText(app.getString(R.string.action_confirm)).performClick()
        compose.onNodeWithText(app.getString(R.string.group_color_confirm_title)).assertDoesNotExist()
        waitFor { picked in hexTexts() }
        return picked
    }
    // ── 1. 位置与顺序 (提示是不是红色另见 SameNameCoursePromptTest) ──

    @Test fun thePromptSitsRightUnderTheNameFieldAndOffersRenamingFirst() {
        show()
        typeName("Math")
        waitForPrompt()

        val name = nameField().getBoundsInRoot()
        val warningBounds = warningNode().getBoundsInRoot()
        val rename = renameNode().getBoundsInRoot()
        val modify = modifyNode().getBoundsInRoot()
        val alias = aliasField().getBoundsInRoot()
        // 提示是课名输入框和别名输入框之间的那一段, 与课名框的间距就是表单的行距
        assertEquals(12f, (warningBounds.top - name.bottom).value, 0.5f)
        // 提示在前, 两个选项在后。只锁提示的第一行, 不去数它一共几行 (那是 SameNameCoursePromptTest 的事)
        assertTrue(warningBounds.bottom <= rename.top)
        assertTrue(modify.bottom <= alias.top)
        // 「改名」在前: 同一行时在左边, 放不下换行时在上边
        val renameFirst = rename.top < modify.top || (rename.top == modify.top && rename.left < modify.left)
        assertTrue("「改名」应排在「在同名课程基础上修改」之前", renameFirst)
    }
    // ── 2. 同名口径与范围 ──

    @Test fun thePromptIgnoresCaseAndSurroundingSpaces() {
        show()
        typeName(" math ")
        waitForPrompt()
        typeName("MATH")
        warningNode().assertExists()
        typeName("Math II")
        compose.waitForIdle()
        warningNode().assertDoesNotExist()
    }

    @Test fun aSameNameCourseInAnotherTimetableDoesNotTriggerThePrompt() {
        runBlocking {
            db.courseDao().replaceAll(table.id, emptyList())
            db.timeTableDao().insert(table.copy(id = 2, name = "Other", isDefault = false))
            db.courseDao().insert(row(11, day = 1, node = 1, color = GROUP_COLOR, mode = CourseColorMode.GROUP)
                .copy(tableId = 2, groupId = "other"))
        }
        show()
        typeName("Math")
        compose.waitForIdle()
        warningNode().assertDoesNotExist()

        save(R.string.create_course_btn)

        assertEquals("Math", rows().single().courseName)
    }
    // ── 3. 同名时不能创建 ──

    @Test fun creatingStaysDisabledWhileTheNameMatchesAndComesBackAfterRenaming() {
        show()
        typeName("Math")
        waitForPrompt()
        scrollTo(hasText(app.getString(R.string.create_course_btn))).assertIsNotEnabled()

        typeName("Physics")
        compose.waitForIdle()
        warningNode().assertDoesNotExist()
        renameNode().assertDoesNotExist()
        modifyNode().assertDoesNotExist()
        scrollTo(hasText(app.getString(R.string.create_course_btn))).assertIsEnabled()
    }
    // ── 4. 改名 ──

    @Test fun tappingRenamePutsTheCursorBackInTheNameField() {
        show()
        typeName("Math")
        waitForPrompt()
        aliasField().performClick() // 先把焦点挪开, 否则下面的断言空转
        aliasField().assertIsFocused()
        scrollTo(hasText(renameText)).performClick()

        nameField().assertIsFocused()
        // 只是把光标放回去: 课名原样不动, 提示也还在
        nameField().assertTextContains("Math")
        warningNode().assertExists()
    }
    // ── 5. 在同名课程基础上修改 ──

    @Test fun modifyingTheExistingCourseTurnsThePageIntoItsEditorAndCarriesTheTypedSlot() {
        show()
        typeName("Math")
        waitForPrompt()
        // 新页第一张卡默认是周一 1-2 节; 再勾上周日, 这张卡才算填过, 才会被带过去
        scrollTo(hasText(DateUtils.localizedDay(7, app))).performClick()
        val carriedTitle = switchToTheExistingCourse()
        // 只有带过来的这张卡展开着: 它下面的星期按钮是页面上唯一的一组
        val sunday = DateUtils.localizedDay(7, app)
        compose.onAllNodesWithText(sunday).assertCountEquals(1)
        assertTrue("星期按钮应在带过来的那张卡里",
            compose.onNodeWithText(sunday).getBoundsInRoot().top > compose.onNodeWithText(carriedTitle).getBoundsInRoot().top)
        // 组色一栏显示的是这门课已落库的组色
        assertTrue(GROUP_COLOR in shownGroupColors())

        // 转换本身不写库
        settle()
        assertEquals(existing.toSet(), rows().toSet())
        assertFalse("转换页面不得留下撤回快照", repo.canUndo)

        save()

        assertEquals(existing.toSet(), rows().filter { it.id in existing.map { it.id } }.toSet())
        val carried = rows().single { it.day == 7 }
        assertEquals("math", carried.groupId)
        assertEquals("Math", carried.courseName)
        assertEquals(1, carried.startNode)
        assertEquals(2, carried.step)
        assertEquals(CourseColorMode.GROUP, carried.colorMode)
        // 跟随组色的时段就是这门课的颜色, 不另起一种色
        assertEquals(GROUP_COLOR, carried.color)
    }

    @Test fun everyTypedSlotIsCarriedAfterTheExistingSlotsInItsOriginalOrder() {
        show()
        typeName("Math")
        waitForPrompt()
        // 新页上两张卡: 第一张周一 1-2 节, 再加一张 (默认周二 3-4 节)。各勾上另一个星期 (周日、周六),
        // 两张卡才算填过; 转走之前把两张都收起来
        scrollTo(hasText(DateUtils.localizedDay(7, app))).performClick()
        scrollTo(hasText(slotTitle(1))).performClick()
        scrollTo(hasText(app.getString(R.string.add_slot))).performClick()
        scrollTo(hasText(DateUtils.localizedDay(6, app))).performClick()
        scrollTo(hasText(slotTitle(2))).performClick()
        compose.waitForIdle()

        val first = switchToTheExistingCourse()

        // 页面落在带过来的第一张卡上并把它展开: 它下面的星期按钮是页面上唯一的一组
        assertExpanded(first)
        val monday = DateUtils.localizedDay(1, app)
        compose.onAllNodesWithText(monday).assertCountEquals(1)
        assertTrue(compose.onNodeWithText(monday).getBoundsInRoot().top >
            compose.onNodeWithText(first).getBoundsInRoot().top)
        assertEquals(setOf(1, 7), cardDays(first))
        // 本课已有的三个时段排在它前面
        scrollTo(hasText(slotTitle(1)))
        assertEquals(setOf(2, 3, 5),
            (1..existing.size).flatMapTo(mutableSetOf()) { cardDays(slotTitle(it)) })
        // 带过来的第二张卡排在最后; 转走之前是收起的, 现在也还是收起的
        val second = slotTitle(existing.size + 2)
        scrollTo(hasText(second))
        compose.onNodeWithText(second).assertIsDisplayed()
        assertEquals(setOf(2, 6), cardDays(second))
        assertCollapsed(second)

        save()

        assertEquals(existing.toSet(), rows().filter { it.id in existing.map { it.id } }.toSet())
        assertEquals("math", rows().single { it.day == 1 && it.startNode == 1 }.groupId)
        assertEquals("math", rows().single { it.day == 2 && it.startNode == 3 }.groupId)
    }
    // ── 6. 带过来的卡的编号 ──

    @Test fun aCarriedSlotShowsItsValidationMessageOnItsOwnCardOnly() {
        show()
        typeName("Math")
        waitForPrompt()
        // 新页第一张卡默认是周一 1-2 节; 再勾上周日, 这张卡才算填过, 才会被带过去
        scrollTo(hasText(DateUtils.localizedDay(7, app))).performClick()
        val carriedTitle = switchToTheExistingCourse()
        // 带过来的卡展开在屏幕最上面: 取消它的两个星期 (周日、周一), 再点标题把卡收起来, 然后点保存
        scrollTo(hasText(DateUtils.localizedDay(7, app))).performClick()
        scrollTo(hasText(DateUtils.localizedDay(1, app))).performClick()
        scrollTo(hasText(carriedTitle)).performClick()
        scrollTo(hasText(app.getString(R.string.save_course))).performClick()
        compose.waitForIdle()

        // 滚到本课第一个时段: 本课的三张卡和带过来的那张卡都在屏幕上
        scrollTo(hasText(slotTitle(1)))
        val message = app.getString(R.string.slot_at_least_one_day, existing.size + 1)
        // 这条提示只出现一次 (提示原文不带顶部的圆点)
        compose.onAllNodesWithText(message).assertCountEquals(1)
        // 它挂在带过来的那张卡上, 卡收着也看得见
        compose.onNodeWithText(message).assertIsDisplayed()
        assertTrue(compose.onNodeWithText(message).getBoundsInRoot().top >
            compose.onNodeWithText(carriedTitle).getBoundsInRoot().top)
        // 时段没填完整, 保存被拦下: 库里一行不动
        assertFalse(saved)
        assertEquals(existing.toSet(), rows().toSet())
    }
    // ── 7. 新建的槽位跟着带过去 ──

    // 「新建槽位」对话框里是文本输入框。屏幕宽度不是 Robolectric 默认的 320dp 时, 带文本输入框的对话框
    // 布局停不下来, 测试永远等不到空闲 (Robolectric #8460; 处理办法同 HolidayGroupInteractionTest)。
    // 所以这一条在 320dp 下跑。
    @Config(qualifiers = "zh-rUS-w320dp-h800dp-mdpi")
    @Test fun aSlotCreatedOnTheNewPageTravelsWithItsCard() {
        show()
        // 新页第一张卡: 打开「非常规选项」和「非常规节次」, 新建一个课前槽位 (第 0 节)
        scrollTo(hasText(app.getString(R.string.irregular_options_section))).performClick()
        turnOnIrregularNodes()
        compose.onNodeWithText(app.getString(R.string.irregular_node_new, 0)).performClick()
        pickTimeWithTheDefault(app.getString(R.string.edge_insert_start_label))
        pickTimeWithTheDefault(app.getString(R.string.edge_insert_end_label))
        compose.onNodeWithText(app.getString(R.string.edge_insert_ok)).performClick()
        compose.onNodeWithText(app.getString(R.string.irregular_node_new_title, 0)).assertDoesNotExist()

        scrollTo(hasSetTextAction() and hasText(app.getString(R.string.course_name_required)))
            .performTextReplacement("Math")
        waitForPrompt()
        switchToTheExistingCourse()
        save()

        // 新建的槽位写进了课表, 带过来的那一行落在它上面
        val slot = TimeTableUtils.parseTimeSlotRows(runBlocking { repo.getTable(table.id) }!!.timeJson)
            .single { it.node == 0 }
        assertEquals("08:00", slot.start)
        assertEquals("08:00", slot.end)
        val carried = rows().single { it.day == 1 }
        assertEquals(0, carried.startNode)
        assertEquals(1, carried.step)
        assertEquals("math", carried.groupId)
    }
    // ── 8. 转换后不保存 ──

    @Test fun leavingTheSwitchedEditorWithoutSavingWritesNothing() {
        show()
        typeName("Math")
        waitForPrompt()
        // 转过去立刻返回, 不等回填
        scrollTo(hasText(modifyText)).performClick()
        compose.onNodeWithText(app.getString(R.string.edit_course)).assertExists()
        back()
        settle()
        assertEquals(existing.toSet(), rows().toSet())
        assertFalse("不保存就退出, 不得留下撤回快照", repo.canUndo)
    }
    // ── 9. 组色草稿带过去 ──

    @Test fun aGroupColorPickedOnTheNewPageReachesTheWholeCourseAfterSwitching() {
        show()
        typeName("Math")
        scrollTo(hasText(DateUtils.localizedDay(7, app))).performClick() // 这张卡勾了周日才算填过
        val picked = pickAndConfirmAnotherGroupColor()
        switchToTheExistingCourse()
        assertTrue("新页上选的组色应带进编辑页", picked in shownGroupColors())
        settle()
        assertEquals(existing.toSet(), rows().toSet())
        save()

        assertEquals(picked, rowById(1).color)
        assertEquals(picked, rowById(2).color)
        assertEquals(OWN_COLOR, rowById(3).color)
        assertEquals(picked, rows().single { it.day == 7 }.color)
    }
    // ── 10. 简版表单 ──

    @Test fun theCompactFormShowsThePromptTooAndCarriesTheTappedCell() {
        show(initialSlot = InitialCourseSlot(tableId = 1, week = 5, day = 2, node = 3, step = 3))
        compose.onNodeWithTag("single-occurrence-name").performScrollTo().performTextReplacement("Math")
        waitForPrompt()
        compose.onNodeWithTag("single-occurrence-save").assertIsNotEnabled()
        val name = compose.onNodeWithTag("single-occurrence-name").getBoundsInRoot()
        assertEquals(12f, (warningNode().getBoundsInRoot().top - name.bottom).value, 0.5f)
        val alias = compose.onNodeWithTag("single-occurrence-alias") // 先把焦点挪开, 否则下面的断言空转
        alias.performScrollTo().performClick()
        alias.assertIsFocused()
        renameNode().performScrollTo().performClick()
        compose.onNodeWithTag("single-occurrence-name").assertIsFocused()
        switchToTheExistingCourse()
        save()
        assertEquals(existing.toSet(), rows().filter { it.id in existing.map { it.id } }.toSet())
        val carried = rows().single { it.day == 2 && it.startNode == 3 }
        assertEquals("math", carried.groupId)
        assertEquals(5, carried.startWeek)
        assertEquals(5, carried.endWeek)
        assertEquals(3, carried.step)
    }
    // ── 11. 编辑已有课程 ──

    @Test fun editingAnExistingCourseNeverShowsThePrompt() {
        show(editingCourse = existing.first())
        compose.waitForIdle()
        warningNode().assertDoesNotExist()
        scrollTo(hasText(app.getString(R.string.save_course))).assertIsEnabled()
    }

    // ── 临时 (查清后删): CI 上量这一步切换的真实耗时。320dp 下把 CI 上超时的那一条的步骤原样走 40 轮。
    //    CI 只在测试失败时才打印测试的输出, 所以只要有一轮拖过 1 秒, 就带着每一轮的数据报失败 ──

    @Config(qualifiers = "zh-rUS-w320dp-h800dp-mdpi")
    @Test fun tmpRepeatedSwitchAt320dp() {
        val round = androidx.compose.runtime.mutableIntStateOf(0)
        waitFor {
            model.state.value.effectiveCurrentTable?.id == table.id &&
                model.state.value.courses.map { it.id }.toSet() == existing.map { it.id }.toSet()
        }
        compose.setContent {
            CompositionLocalProvider(LocalDockInputTimeNanos provides { compose.mainClock.currentTime * 1_000_000L }) {
                SleepyThemeProvider(darkTheme = false, themeKey = "default") {
                    androidx.compose.runtime.key(round.intValue) {
                        AddCourseScreen(
                            onBack = {},
                            onSaved = {},
                            editingCourse = null,
                            initialSlot = null,
                            viewModel = model,
                        )
                    }
                }
            }
        }
        pageShown = true
        quietWaits = true
        val rounds = mutableListOf<String>()
        var slowRounds = 0
        repeat(40) { i ->
            if (i > 0) compose.runOnIdle { round.intValue++ }
            compose.onNodeWithText(app.getString(R.string.create_course)).assertExists()
            scrollTo(hasText(app.getString(R.string.irregular_options_section))).performClick()
            turnOnIrregularNodes()
            compose.onNodeWithText(app.getString(R.string.irregular_node_new, 0)).performClick()
            pickTimeWithTheDefault(app.getString(R.string.edge_insert_start_label))
            pickTimeWithTheDefault(app.getString(R.string.edge_insert_end_label))
            compose.onNodeWithText(app.getString(R.string.edge_insert_ok)).performClick()
            compose.onNodeWithText(app.getString(R.string.irregular_node_new_title, 0)).assertDoesNotExist()
            scrollTo(hasSetTextAction() and hasText(app.getString(R.string.course_name_required)))
                .performTextReplacement("Math")
            waitForPrompt()
            lastWait = null
            val began = System.nanoTime()
            try {
                switchToTheExistingCourse()
            } catch (e: AssertionError) {
                throw AssertionError(e.message + "\nRounds before this one:\n  " + rounds.joinToString("\n  "), e)
            }
            val tookMs = (System.nanoTime() - began) / 1_000_000
            if (tookMs > 1_000) slowRounds++
            rounds += "round $i: switch $tookMs ms; its wait $lastWait; backfill query ${backfillQueryState(lastWaitStart)}"
        }
        assertTrue("$slowRounds of ${rounds.size} switches took longer than 1 s.\n  " + rounds.joinToString("\n  "), slowRounds == 0)
    }
}

/** 一次慢等待里主线程的时间花在哪: 每 50 毫秒看一眼它的调用栈, 按最里面的几帧归并计数。 */
private class MainThreadSampler(private val sampleFrom: Long) : Closeable {
    private val main = Thread.currentThread()
    private val stacks = ConcurrentHashMap<String, Int>()
    private val closed = AtomicBoolean(false)
    private val thread = Thread({
        while (!closed.get()) {
            if (System.nanoTime() >= sampleFrom) stacks.merge(where(main.stackTrace), 1, Int::plus)
            Thread.sleep(50)
        }
    }, "wait-sampler").apply { isDaemon = true; start() }

    override fun close() {
        closed.set(true)
    }

    /** 出现最多的四种位置, 每种带次数。 */
    fun report(): String = stacks.entries.sortedByDescending { it.value }.take(4)
        .joinToString("\n  ") { "x${it.value} ${it.key}" }
        .ifEmpty { "no sample (the test thread was busy elsewhere)" }

    /** 虚拟机、线程池和测试框架自身的帧不算, 从第一帧应用或界面库的帧起留六帧。 */
    private fun where(frames: Array<StackTraceElement>) = frames
        .filterNot {
            val name = it.className
            name.startsWith("java.") || name.startsWith("jdk.") || name.startsWith("sun.") ||
                name.startsWith("kotlin.coroutines") || name.startsWith("kotlinx.coroutines.internal") ||
                name.startsWith("org.junit")
        }
        .take(6)
        .joinToString(" <- ") { "${it.className.substringAfterLast('.')}.${it.methodName}(${it.fileName}:${it.lineNumber})" }
}
