package com.lingion.sleepy.ui.screen.imports

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.R
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.data.AppDatabase
import com.lingion.sleepy.data.jw.JwImportViewModel
import com.lingion.sleepy.data.jw.JwProtocol
import com.lingion.sleepy.data.jw.JwSchoolInfo
import com.lingion.sleepy.data.repository.ImportDraftRepository
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import java.lang.reflect.Field
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 页面提示条在弹窗下层，弹窗里点导出后结果必须出现在弹窗内。这里只渲染弹窗，不渲染提示条。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h800dp-port-xhdpi", application = Application::class)
class JwImportDialogStatusTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var context: Application
    private lateinit var database: AppDatabase
    private val replacedFields = mutableListOf<Triple<Field, Any?, Any?>>()

    private val school = JwSchoolInfo("S", "某校", "http://jwgl.example.edu.cn", JwProtocol.TYPE_ZF_NEW, aliases = emptyList(), sortKeyFull = "s")

    @Before fun setup() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val app = SleepyApp()
        ContextWrapper::class.java.getDeclaredMethod("attachBaseContext", Context::class.java)
            .apply { isAccessible = true }
            .invoke(app, context)
        replaceField(app, "importDraftRepository\$delegate", lazyOf(ImportDraftRepository(database)))
        replaceField(null, "instance", app)
    }

    @After fun cleanup() {
        replacedFields.asReversed().forEach { (field, owner, value) -> field.set(owner, value) }
        database.close()
    }

    @Test fun errorDialogShowsTheExportResultInside() {
        val session = session()
        session.errorMsg = "解析失败"
        show(session)

        compose.onNodeWithTag("jw_err_third").performClick()

        compose.onNodeWithTag("jw_err_status").assertTextContains(exportFailure(session))
    }

    @Test fun reportDialogShowsTheExportResultInside() {
        val session = session()
        session.reportDialogSchool = school
        show(session)

        compose.onNodeWithTag("jw_report_diagnostics_toggle").performClick()
        compose.onNodeWithTag("jw_report_diagnostics_export").performClick()

        compose.onNodeWithTag("jw_report_status").assertTextContains(exportFailure(session))
    }

    private fun session(): JwImportSession = JwImportSession(
        activity = Robolectric.buildActivity(JwImportActivity::class.java).get(),
        scope = CoroutineScope(Dispatchers.Main),
        jwViewModel = JwImportViewModel(context),
        incomingDraftId = null,
        targetTableId = 0L,
        updateMode = false,
        initialSourceSchool = null,
    )

    private fun show(session: JwImportSession) {
        compose.setContent { SleepyThemeProvider { session.ImportDialogs() } }
    }

    private fun exportFailure(session: JwImportSession): String = session.activity.getString(
        R.string.jw_diag_export_failed,
        session.activity.getString(R.string.jw_no_capture_record),
    )

    private fun replaceField(owner: Any?, name: String, value: Any?) {
        val field = SleepyApp::class.java.getDeclaredField(name).apply { isAccessible = true }
        replacedFields += Triple(field, owner, field.get(owner))
        field.set(owner, value)
    }
}
