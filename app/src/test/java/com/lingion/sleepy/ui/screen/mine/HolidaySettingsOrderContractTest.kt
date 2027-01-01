package com.lingion.sleepy.ui.screen.mine

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/** 年份和课表决定下面所有内容, 永远在最上; 数据来源是辅助信息, 永远在最后。 */
class HolidaySettingsOrderContractTest {
    @Test fun sectionsKeepTheirOrder() {
        val source = File("src/main/java/com/lingion/sleepy/ui/screen/mine/HolidaySettingsScreen.kt").readText()
        val screen = source.substringAfter("fun HolidaySettingsScreen(").substringBefore("internal fun HolidayYearHeader(")
        val sections = Regex("""item\(key = (?:"(holiday_\w+)"|(groupKey))\)""").findAll(screen)
            .map { it.groupValues[1].ifEmpty { it.groupValues[2] } }
            .toList()
        assertEquals(
            listOf(
                "holiday_context",
                "holiday_makeup_header",
                "groupKey",
                "holiday_makeup_footnote",
                "holiday_dates_header",
                "holiday_maintenance_header",
                "holiday_data_source",
            ),
            sections,
        )
    }
}
