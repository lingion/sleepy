package com.lingion.sleepy.ui.screen.schedule

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** 有表无课时顶栏(切表/撤回/加课)必须仍在: 无课分支只能替换主体区, 排在顶栏之后。 */
class ScheduleEmptyTableTopBarContractTest {
    @Test fun noCourseBranchComesAfterTheTopBar() {
        val source = File("src/main/java/com/lingion/sleepy/ui/screen/schedule/ScheduleScreen.kt").readText()
        val screen = source.substringAfter("fun ScheduleScreen(")
        val topBar = screen.indexOf("TopBar(")
        val noCourses = screen.indexOf("if (!hasCourses)")
        assertTrue(topBar >= 0 && noCourses >= 0)
        assertTrue(topBar < noCourses)
    }
}
