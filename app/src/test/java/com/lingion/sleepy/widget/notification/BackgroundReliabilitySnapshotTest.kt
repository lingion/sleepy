package com.lingion.sleepy.widget.notification

import org.junit.Assert.assertEquals
import org.junit.Test

class BackgroundReliabilitySnapshotTest {
    @Test
    fun `reminder transport depends only on notification permission and exact alarm`() {
        val expected = mapOf(
            (true to true) to ReminderTransportState.READY,
            (true to false) to ReminderTransportState.DEGRADED_INEXACT_ALARM,
            (false to true) to ReminderTransportState.BLOCKED_NOTIFICATION_PERMISSION,
            (false to false) to ReminderTransportState.BLOCKED_NOTIFICATION_PERMISSION,
        )
        for ((access, state) in expected) for (card in VendorCapabilityState.entries) {
            val snapshot = BackgroundReliabilitySnapshot(
                vendor = LiveCardVendor.GENERIC,
                notificationPermissionGranted = access.first,
                exactAlarmAllowed = access.second,
                batteryOptimizationIgnored = false,
                widgetBound = false,
                liveCardState = card,
                promotedOngoingAllowed = null,
            )
            assertEquals("notification/exact=$access card=$card", state, snapshot.reminderTransportState())
        }
    }
}
