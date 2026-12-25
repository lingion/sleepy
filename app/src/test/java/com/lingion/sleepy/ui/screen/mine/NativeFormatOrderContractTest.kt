package com.lingion.sleepy.ui.screen.mine

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.R
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.data.entity.PeriodTableEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.ui.component.PeriodTableShareSheet
import com.lingion.sleepy.ui.component.ShareScheduleSheet
import com.lingion.sleepy.ui.screen.imports.AddTableScreen
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowToast
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w400dp-h1600dp-port-mdpi", application = SleepyApp::class)
class NativeFormatOrderContractTest {
    @get:Rule val compose = createComposeRule()
    private val app: SleepyApp get() = ApplicationProvider.getApplicationContext()
    private val table = TimeTableEntity(name = "Test timetable", startDate = "2026-09-07", isDefault = true)
    private val period = PeriodTableEntity(name = "Test bell schedule")

    private fun show(content: @Composable () -> Unit) {
        compose.setContent { SleepyThemeProvider(content = content) }
    }

    @Test fun importIdentifiesNativeFormatAboveCompatibleFormats() {
        show { AddTableScreen(onBack = {}, onCreateNewTable = {}, onJwImportRequested = {}, onImported = {}) }
        fun title(id: Int) = compose.onNodeWithText(app.getString(id), useUnmergedTree = true)
        val native = title(R.string.format_plain)
        native.performScrollTo().assertIsDisplayed()
        val description = app.getString(R.string.format_plain_desc)
        compose.onNodeWithText(description, useUnmergedTree = true).assertIsDisplayed()
        assertTrue(description.contains("Sleepy 原生格式"))
        val nativeBottom = native.getUnclippedBoundsInRoot().bottom
        for (id in listOf(R.string.format_wakeup_share, R.string.format_wakeup_json,
            R.string.format_ics, R.string.format_csv, R.string.format_html)) {
            assertTrue(app.getString(id), nativeBottom <= title(id).getUnclippedBoundsInRoot().top)
        }
    }

    // Each format action exposes its title and summary together on the clickable row.
    private fun actionTitles(): List<String> = compose.onAllNodes(hasClickAction())
        .fetchSemanticsNodes()
        .sortedBy { it.boundsInRoot.top }
        .mapNotNull { node ->
            node.config.getOrElse(SemanticsProperties.Text) { emptyList() }
                .takeIf { it.size >= 2 }?.first()?.text
        }

    private fun titles(vararg ids: Int) = ids.map { app.getString(it) }

    @Test fun selectingExportTargetShowsItsFormatsInOrder() {
        runBlocking {
            app.database.timeTableDao().insert(table)
            app.database.periodTableDao().insert(period)
        }
        show { ExportScreen(onBack = {}) }
        compose.waitUntil(10_000) { compose.onAllNodesWithText(table.name).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(listOf(table.name) + titles(
            R.string.export_web_link_title, R.string.settings_export_native_file_title, R.string.export_share_title,
            R.string.export_json_title, R.string.calendar_import_title, R.string.export_ics_title, R.string.export_xiaoai_title,
        ), actionTitles())
        compose.onNodeWithText(table.name).performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText(period.name).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(period.name).performClick()
        assertEquals(listOf(period.name) + titles(R.string.period_table_share_native_title, R.string.period_table_share_json_title), actionTitles())
    }

    @Test fun shareSheetsListNativeFormatsBeforeCompatibleOnes() {
        var sharingPeriod by mutableStateOf(false)
        show {
            if (sharingPeriod) PeriodTableShareSheet(period, onDismiss = {}) else ShareScheduleSheet(table, emptyList(), onDismiss = {})
        }
        assertEquals(titles(R.string.export_web_link_title, R.string.settings_export_native_file_title, R.string.export_share_title,
            R.string.export_json_title, R.string.export_ics_title), actionTitles())
        sharingPeriod = true
        assertEquals(titles(R.string.period_table_share_native_title, R.string.period_table_share_json_title), actionTitles())
    }

    /** 系统没有可接收分享的应用时, 弹层里要有提示而不是没有反应。 */
    @Test fun shareSheetReportsFailureWhenNothingCanReceiveTheShare() {
        show { ShareScheduleSheet(table, emptyList(), onDismiss = {}) }
        shadowOf(app).checkActivities(true)
        compose.onNodeWithText(app.getString(R.string.export_share_title)).performClick()
        compose.waitUntil(10_000) { ShadowToast.getTextOfLatestToast() == app.getString(R.string.export_failed) }
    }
}
