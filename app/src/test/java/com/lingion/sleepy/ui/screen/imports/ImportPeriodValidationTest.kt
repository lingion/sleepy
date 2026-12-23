package com.lingion.sleepy.ui.screen.imports

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.R
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.util.TimeTableUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class ImportPeriodValidationTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private fun course(node: Int = 1, step: Int = 1) = CourseEntity(
        tableId = 0, groupId = "", courseName = "实验", day = 2,
        startNode = node, step = step, startWeek = 13, endWeek = 16, color = "#123456",
    )
    private fun row(node: Int, start: String, end: String) = TimeTableUtils.TimeSlotRow(node, start, end)

    @Test fun `missing blank overlapping and out of range periods block saving`() {
        for ((message, rows) in listOf(
            "重叠" to listOf(row(1, "21:35", "22:20"), row(2, "21:45", "22:30")),
            "超出一天" to listOf(row(1, "24:00", "25:00")),
        )) assertEquals(
            message, requireNotNull(TimeTableUtils.validatePeriodRows(rows).errorMessage(context)),
            importPeriodValidationError(context, listOf(course()), rows),
        )
        val first = row(1, "08:30", "09:15")
        for ((message, rows) in listOf("缺少课程用到的第二节" to listOf(first), "第二节没有填写" to listOf(first, row(2, "", "")))) {
            assertEquals(message, context.getString(R.string.slot_time_required, 2L), importPeriodValidationError(context, listOf(course(1, 2)), rows))
        }
        // 课程没用到第二节时,空白的行仍要填。
        assertEquals(context.getString(R.string.slot_time_required, 2L), importPeriodValidationError(context, listOf(course()), listOf(first, row(2, "", ""))))
    }

    @Test fun `touching periods and courses with their own time can be saved`() {
        val rows = listOf(row(1, "08:30", "09:15"), row(2, "09:15", "10:00"))
        val actual = course(13).copy(ownTime = true, startTime = "18:00", endTime = "19:00")
        assertNull(importPeriodValidationError(context, listOf(course(1, 2), actual), rows))
    }
}
