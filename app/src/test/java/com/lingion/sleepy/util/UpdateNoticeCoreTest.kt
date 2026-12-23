package com.lingion.sleepy.util

import org.junit.Assert.assertEquals
import org.junit.Test

class UpdateNoticeCoreTest {
    @Test
    fun notice_showsUnlessUnavailableBlankOrDismissedForThatVersion() {
        fun update(version: String, available: Boolean = true) = UpdateInfo(version, "notes", "url", available)
        for ((case, expected) in listOf(
            (update("1.2.0") to null) to true,
            (update("1.2.0") to "1.2.0") to false,
            (update("1.3.0") to "1.2.0") to true,
            (update("1.2.0", available = false) to null) to false,
            (update("") to null) to false,
            (null to null) to false,
        )) {
            assertEquals("$case", expected, UpdateNoticeCore.isVisible(case.first, case.second))
        }
    }
}
