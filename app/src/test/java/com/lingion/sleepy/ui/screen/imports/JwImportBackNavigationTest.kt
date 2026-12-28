package com.lingion.sleepy.ui.screen.imports

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.room.Room
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.data.AppDatabase
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.data.jw.JwImportDraftCodec
import com.lingion.sleepy.data.jw.JwImportViewModel
import com.lingion.sleepy.data.jw.JwProtocol
import com.lingion.sleepy.data.jw.JwSchoolInfo
import com.lingion.sleepy.data.repository.ImportDraftRepository
import com.lingion.sleepy.data.repository.ScheduleRepository
import com.lingion.sleepy.data.undo.UndoManager
import com.lingion.sleepy.ui.theme.UiStyle
import com.lingion.sleepy.util.AppPrefs
import com.lingion.sleepy.widget.notification.ReminderRescheduler
import java.lang.reflect.Field
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode

/** Exercise the real school picker, login screen and Activity back dispatcher. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h800dp-port-xhdpi", application = Application::class)
@OptIn(ExperimentalTestApi::class)
class JwImportBackNavigationTest {
    @get:Rule val compose = createEmptyComposeRule()

    private lateinit var context: Application
    private lateinit var database: AppDatabase
    private lateinit var previousUiStyle: UiStyle
    private var activity: ActivityScenario<JwImportActivity>? = null
    private val replacedFields = mutableListOf<RestoredField>()

    @Before fun setup() {
        context = ApplicationProvider.getApplicationContext()
        previousUiStyle = AppPrefs.getUiStyle(context)
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repository = ScheduleRepository(database)
        val drafts = ImportDraftRepository(database)

        // Match the existing real-Activity fixture without starting unrelated app workers.
        val app = SleepyApp()
        ContextWrapper::class.java.getDeclaredMethod("attachBaseContext", Context::class.java)
            .apply { isAccessible = true }
            .invoke(app, context)
        replaceField(SleepyApp::class.java, app, "database\$delegate", lazyOf(database))
        replaceField(SleepyApp::class.java, app, "repository\$delegate", lazyOf(repository))
        replaceField(SleepyApp::class.java, app, "importDraftRepository\$delegate", lazyOf(drafts))
        replaceField(AppDatabase::class.java, null, "instance", database)
        replaceField(SleepyApp::class.java, null, "instance", app)
        ReminderRescheduler.resetForTest()
        UndoManager.clear()
    }

    @After fun cleanup() {
        try {
            activity?.close()
        } finally {
            try {
                if (::context.isInitialized && ::previousUiStyle.isInitialized) {
                    AppPrefs.setUiStyle(context, previousUiStyle)
                }
                ReminderRescheduler.resetForTest()
                shadowOf(Looper.getMainLooper()).idle()
                if (::database.isInitialized) database.close()
            } finally {
                replacedFields.asReversed().forEach { it.field.set(it.owner, it.originalValue) }
                replacedFields.clear()
                UndoManager.clear()
            }
        }
    }

    @Test fun materialToolbarBackReturnsToTheFilteredSchoolList() {
        verifyReturnToSchoolList(UiStyle.Classic, systemBack = false)
    }

    @Test fun glassToolbarBackReturnsToTheFilteredSchoolList() {
        verifyReturnToSchoolList(UiStyle.LiquidGlass, systemBack = false)
    }

    @Test fun glassSecondSystemBackAfterWebViewReturnsExitsTheSchoolPicker() {
        verifyReturnToSchoolList(
            style = UiStyle.LiquidGlass,
            systemBack = true,
            exitListWithSystemBack = true,
        )
    }

    @Test fun verifiedTableUpdateStartsAtLoginAndReturnsToSchoolPicker() {
        val school = supportedSchool()
        val tableId = runBlocking {
            database.timeTableDao().insert(
                TimeTableEntity(
                    name = "已验证来源的课表",
                    startDate = "2026-09-07",
                    createdAt = 0,
                    jwSchoolSourceVerified = true,
                    jwSchoolSourceJson = JwImportDraftCodec.toSchoolSourceJson(school),
                )
            )
        }
        activity = ActivityScenario.launch<JwImportActivity>(
            Intent(context, JwImportActivity::class.java)
                .putExtra(JwImportActivity.EXTRA_UPDATE_TABLE, true)
                .putExtra(JwImportActivity.EXTRA_TARGET_TABLE_ID, tableId)
        )
        awaitState { compose.onAllNodesWithTag("jw_back").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("school_search").assertDoesNotExist()
        activity!!.onActivity {
            val webView = requireNotNull(findWebView(it.window.decorView))
            assertEquals(school.url, webView.url)
        }
        compose.onNodeWithTag("jw_back").performClick()
        awaitState { compose.onAllNodesWithTag("school_search").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("jw_back").assertDoesNotExist()
    }

    @Test fun materialLoginPageStaysBelowTheStatusBar() = verifyBelowStatusBar(UiStyle.Classic)

    @Test fun glassLoginPageStaysBelowTheStatusBar() = verifyBelowStatusBar(UiStyle.LiquidGlass)

    /** 状态栏区域的触摸归系统, 应用控件和网页自己的顶部菜单都不能落在里面。 */
    private fun verifyBelowStatusBar(style: UiStyle) {
        openLogin(style)
        // 边距可能晚于首帧到达, 也会在旋转后改变; 两次取值都要跟上。
        for (statusBar in listOf(96, 60)) {
            activity!!.onActivity {
                val content = it.findViewById<ViewGroup>(android.R.id.content)
                ViewCompat.dispatchApplyWindowInsets(
                    content.getChildAt(0),
                    WindowInsetsCompat.Builder()
                        .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, statusBar, 0, 0))
                        .build(),
                )
            }
            compose.waitForIdle()
            fun top(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.top
            assertTrue("$style 返回按钮避开 $statusBar px 状态栏, 实际 ${top("jw_back")}", top("jw_back") >= statusBar)
            val pageTop = top("jw_webview")
            if (style == UiStyle.LiquidGlass) {
                assertEquals("玻璃主题的网页紧贴状态栏下沿", statusBar.toFloat(), pageTop, .5f)
                assertTrue("玻璃工具栏仍悬浮在网页之上", top("jw_toolbar_collapse_toggle") >= pageTop)
            } else {
                assertTrue("经典主题的网页在顶栏之下, 实际 $pageTop", pageTop > statusBar)
            }
        }
    }

    private fun verifyReturnToSchoolList(
        style: UiStyle,
        systemBack: Boolean,
        exitListWithSystemBack: Boolean = false,
    ) {
        val school = openLogin(style)
        val scenario = activity!!
        val schoolRow = hasTestTag("school_item") and hasText(school.name)

        // Robolectric's WebView shadow records loadUrl without fetching the school's network.
        // Assert the actual live View has no history, rather than forcing a production back hook.
        scenario.onActivity {
            val webView = findWebView(it.window.decorView)
            assertNotNull("The actual school login WebView must be mounted", webView)
            assertFalse("The newly opened school page must have no backward history", webView!!.canGoBack())
        }
        if (systemBack) {
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        } else {
            compose.onNodeWithTag("jw_back").performClick()
        }
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals("Leaving the login page must keep the import Activity resumed", Lifecycle.State.RESUMED, scenario.state)
        scenario.onActivity { assertFalse("Login back must not finish the import Activity", it.isFinishing) }
        awaitState { compose.onAllNodesWithTag("school_search").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("school_search").assertTextContains(school.name)
        awaitState { compose.onAllNodes(schoolRow).fetchSemanticsNodes().size == 1 }
        compose.onNode(schoolRow).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("jw_back").assertDoesNotExist()

        // Only the second back, from the school list itself, exits to the caller.
        if (exitListWithSystemBack) {
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            shadowOf(Looper.getMainLooper()).idle()
        } else {
            compose.onNodeWithTag("school_back").performClick()
        }
        scenario.onActivity {
            assertTrue("School-list back must finish the import Activity", it.isFinishing)
        }
    }

    /** 从选校列表搜索并进入一所学校的登录页。 */
    private fun openLogin(style: UiStyle): JwSchoolInfo {
        AppPrefs.setUiStyle(context, style)
        val school = supportedSchool()
        val scenario = ActivityScenario.launch<JwImportActivity>(Intent(context, JwImportActivity::class.java))
        activity = scenario
        awaitState { compose.onAllNodesWithTag("school_search").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("school_search").performTextInput(school.name)
        val schoolRow = hasTestTag("school_item") and hasText(school.name)
        // The search field can be composed before loadSchools finishes on Dispatchers.IO.
        // Compose idleness alone does not wait for that external work or its filtered result.
        awaitState { compose.onAllNodes(schoolRow).fetchSemanticsNodes().size == 1 }
        compose.onNode(schoolRow).performScrollTo().performClick()
        awaitState { compose.onAllNodesWithTag("jw_back").fetchSemanticsNodes().isNotEmpty() }
        return school
    }

    private fun supportedSchool(): JwSchoolInfo {
        val schools = context.assets.open("schools.json").bufferedReader().use {
            JwImportViewModel.parseSchoolsJson(it.readText())
        }
        val nameCounts = schools.groupingBy { it.name }.eachCount()
        return schools.first {
            it.canImport && it.isSupported && !it.isGrad &&
                it.type == JwProtocol.TYPE_ZF_NEW && nameCounts[it.name] == 1
        }
    }

    private fun findWebView(view: View): WebView? {
        if (view is WebView) return view
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                findWebView(view.getChildAt(index))?.let { return it }
            }
        }
        return null
    }

    private fun awaitState(predicate: () -> Boolean) {
        compose.waitUntil(timeoutMillis = 10_000) {
            shadowOf(Looper.getMainLooper()).idle()
            predicate()
        }
        compose.waitForIdle()
    }

    private fun replaceField(type: Class<*>, owner: Any?, name: String, value: Any?) {
        val field = type.getDeclaredField(name).apply { isAccessible = true }
        replacedFields += RestoredField(field, owner, field.get(owner))
        field.set(owner, value)
    }

    private data class RestoredField(val field: Field, val owner: Any?, val originalValue: Any?)
}
