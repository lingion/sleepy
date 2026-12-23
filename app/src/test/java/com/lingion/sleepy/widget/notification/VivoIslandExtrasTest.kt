package com.lingion.sleepy.widget.notification

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import androidx.core.os.BundleCompat
import com.lingion.sleepy.MainActivity
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** vivo 与 iQOO 灵动岛的私有字段契约: 键名或类型写错, 系统会静默不显示。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VivoIslandExtrasTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private fun build(vendor: LiveCardVendor = LiveCardVendor.VIVO, sequence: Int = 1,
                      now: Long = 100L, registered: Boolean = true) = VendorLiveCardRenderer.build(
        context, CourseLiveCardState("Math", "A101", "Teacher", "09:00", 0L, 1000L, now, sequence),
        PendingIntent.getActivity(context, 164, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
        "vivo_protocol_test", vendor, object : VendorLiveCardRenderer.SupportProbes {
            override fun flymeLiveEnabled(ctx: Context) = false
            override fun flymeVersion() = 0
            override fun samsungNowBarFeature(ctx: Context) = false
            override fun vivoRegisterSceneList(ctx: Context, scenes: List<String>) = registered
        })

    @Test fun vivoAndIqooDeclareExpandedCardClickKeyAndCapsuleFallback() {
        for (vendor in listOf(LiveCardVendor.VIVO, LiveCardVendor.IQOO)) {
            val notification = build(vendor)
            val extras = notification.extras
            val island = extras.getBundle("notification.superx.island")!!
            assertEquals(4, island.getInt("island.superx.template", -1))
            assertEquals(0, island.getInt("island.superx.islandClick", -1))
            assertFalse(island.containsKey("island.superx.click"))
            assertNotNull(BundleCompat.getParcelable(island, "island.superx.clickResp", PendingIntent::class.java))
            assertEquals(1, island.getInt("island.superx.leftTemplate", -1))
            assertEquals(2, island.getInt("island.superx.rightTemplate", -1))
            // Expanded island uses its own basic template, independent of progress nodes.
            val islandBase = island.getBundle("island.superx.baseInfos")!!
            assertEquals("Math", islandBase.getCharSequence("notification.superx.baseInfos.title"))
            assertEquals("09:00  ·  A101  ·  Teacher", islandBase.getCharSequence("notification.superx.baseInfos.content"))
            assertNotNull(BundleCompat.getParcelable(islandBase, "notification.superx.baseInfos.icon", Icon::class.java))
            assertEquals(5, islandBase.getInt("notification.superx.baseInfos.subInfo", -1))
            assertEquals(10, islandBase.getInt("notification.superx.baseInfos.subProgress", -1))
            assertEquals(0, islandBase.getInt("notification.superx.baseInfos.progressState", -1))
            assertEquals(notification.color, islandBase.getInt("notification.superx.baseInfos.subProgressColor", notification.color.inv()))
            assertFalse(island.containsKey("island.superx.infos"))
            assertFalse(islandBase.containsKey("notification.superx.infos.nodeIcon"))
            // Notification center retains the existing progress visualization.
            assertEquals(2, extras.getInt("notification.superx.template", -1))
            val base = extras.getBundle("notification.superx.baseInfos")!!
            assertEquals("Math", base.getCharSequence("notification.superx.baseInfos.title"))
            val infos = extras.getBundle("notification.superx.infos")!!
            assertEquals(10, infos.getInt("notification.superx.infos.progress", -1))
            val icons = BundleCompat.getParcelableArrayList(infos, "notification.superx.infos.nodeIcon", Icon::class.java)!!
            assertEquals(2, icons.size)
            val right = island.getBundle("island.superx.rightInfo")!!
            assertEquals(10, right.getInt("island.superx.rightInfo.progressValue", -1))
            assertEquals(0, right.getInt("island.superx.rightInfo.progressState", -1))
            // 不支持灵动岛的老系统仍能显示胶囊
            val capsule = extras.getBundle("notification.superx.capsule")!!
            assertEquals(1, capsule.getInt("notification.superx.capsule.state", -1))
            assertNotNull(BundleCompat.getParcelable(capsule, "notification.superx.capsule.icon", Icon::class.java))
            assertNotNull(BundleCompat.getParcelable(capsule, "notification.superx.capsule.clickResp", PendingIntent::class.java))
        }
    }

    @Test fun sequenceAndClockDriveOperationAndProgress() {
        for ((name, now, sequence) in listOf(Triple("新建", 100L, 1), Triple("更新", 500L, 2), Triple("结束", 1000L, 3))) {
            val extras = build(sequence = sequence, now = now).extras
            val base = extras.getBundle("notification.superx.island")!!.getBundle("island.superx.baseInfos")!!
            assertEquals(name, sequence - 1, extras.getInt("notification.superx.operation", -1))
            assertEquals(name, (now / 10).toInt(), base.getInt("notification.superx.baseInfos.subProgress", -1))
            assertEquals(name, if (now == 1000L) 1 else 0, base.getInt("notification.superx.baseInfos.progressState", -1))
        }
    }

    @Test fun otherVendorsAndRejectedScenesKeepTheStandardNotification() {
        for (notification in listOf(build(registered = false), build(LiveCardVendor.GENERIC))) {
            assertFalse(notification.extras.containsKey("notification.superx.island"))
            assertEquals("Math", notification.extras.getCharSequence("android.title"))
            assertNotNull(notification.contentIntent)
        }
    }
}
