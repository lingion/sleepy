package com.lingion.sleepy.ui.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

/**
 * 导航图标的部件表 [navIconPartsFor]: 拆分不改静息外观, 各部件各自动作。
 * 洞必须与挖它的外框同部件, 否则分开变换时洞会被重新填满。
 */
class NavIconPartsTest {
    private val quarterTurn = PI.toFloat() / 2f

    private fun parts(key: NavIconMotionKey) = navIconPartsFor(key)!!

    @Test
    fun `parts rebuild the original icon and keep holes with their frame`() {
        assertNull(navIconPartsFor(NavIconMotionKey.None))
        // 键 → 静息整图, 各部件按顺序包含的子路径下标
        mapOf(
            NavIconMotionKey.PageFlip to (restPageFlip to listOf(listOf(0, 1, 2), listOf(3), listOf(4), listOf(5), listOf(6), listOf(7), listOf(8))),
            NavIconMotionKey.Hop to (originalToday to listOf(listOf(0, 1, 2), listOf(3))),
            NavIconMotionKey.Jelly to (originalPerson to listOf(listOf(0, 1), listOf(2, 3))),
            NavIconMotionKey.GearSpin to (originalSettings to listOf(listOf(0, 1), listOf(2, 3))),
        ).forEach { (key, expected) ->
            val whole = splitSubpaths(expected.first)
            assertEquals("$key", expected.second.map { part -> part.map(whole::get) }, parts(key).map { splitSubpaths(it.pathData) })
            // 加零把负零归一, 数据类相等会把两者当成不同
            for (part in parts(key)) assertEquals("$key 静息恒等", PartTransform(),
                part.motion(0f, 0f).let { it.copy(translationUnitsY = it.translationUnitsY + 0f) })
        }
    }

    @Test
    fun `calendar dots and today square pop in while the frame stays`() {
        for (key in listOf(NavIconMotionKey.PageFlip, NavIconMotionKey.Hop)) {
            assertEquals("$key 外框", PartTransform(), parts(key)[0].motion(1f, 0f))
            parts(key).drop(1).forEach { assertEquals("$key 起始隐去", PartTransform(0f, 0f, alpha = 0f), it.motion(1f, 0f)) }
        }
        val alphas = parts(NavIconMotionKey.PageFlip).drop(1).map { it.motion(0.7f, 0f).alpha }
        assertTrue("日期格按顺序出现: $alphas", alphas.zipWithNext().all { (a, b) -> a > b || (a == 0f && b == 0f) })
        assertTrue(alphas.first() > 0f && alphas.last() == 0f)
        val square = parts(NavIconMotionKey.Hop)[1].motion(0.5f, 0f)
        assertTrue(square.alpha > 0f && square.scaleX > 0f)
    }

    @Test
    fun `head sways both ways on a still body and the gear core pumps without turning`() {
        val (head, body) = parts(NavIconMotionKey.Jelly)
        assertEquals(PartTransform(), body.motion(0.875f, 0f))
        assertTrue(head.motion(0.875f, 0f).rotationZ > 0.5f)
        assertTrue(head.motion(0.625f, 0f).rotationZ < -0.5f)
        for (t in listOf(head.motion(0.875f, 0f), head.motion(0.625f, 0f))) assertEquals("摇头不形变", 1f to 1f, t.scaleX to t.scaleY)

        val (ring, core) = parts(NavIconMotionKey.GearSpin)
        assertEquals(90f, ring.motion(0f, quarterTurn).rotationZ, 1e-3f)
        val pumped = core.motion(0.5f, quarterTurn)
        assertEquals(0f, pumped.rotationZ, 0f)
        assertTrue(pumped.scaleX > 1f && pumped.scaleX == pumped.scaleY)
    }

    private companion object {
        // PageFlip 锁定圆角化后的静息路径；其余常量是 Tab 图标原始 pathData。
        const val restPageFlip =
            "M19,4h-1V2h-2v2H8V2H6v2H5C3.89,4 3.01,4.9 3.01,6L3,20c0,1.1 0.89,2 2,2h14c1.1,0 2,-0.9 2,-2V6C21,4.9 20.1,4 19,4z" +
                "M19,20H5V10h14V20zM19,8H5V6h14V8z" +
                "M7.35,12h1.3c.19,0 .35,.16 .35,.35v1.3c0,.19-.16,.35-.35,.35h-1.3c-.19,0-.35-.16-.35-.35v-1.3c0-.19,.16-.35,.35-.35z" +
                "M11.35,12h1.3c.19,0 .35,.16 .35,.35v1.3c0,.19-.16,.35-.35,.35h-1.3c-.19,0-.35-.16-.35-.35v-1.3c0-.19,.16-.35,.35-.35z" +
                "M15.35,12h1.3c.19,0 .35,.16 .35,.35v1.3c0,.19-.16,.35-.35,.35h-1.3c-.19,0-.35-.16-.35-.35v-1.3c0-.19,.16-.35,.35-.35z" +
                "M7.35,16h1.3c.19,0 .35,.16 .35,.35v1.3c0,.19-.16,.35-.35,.35h-1.3c-.19,0-.35-.16-.35-.35v-1.3c0-.19,.16-.35,.35-.35z" +
                "M11.35,16h1.3c.19,0 .35,.16 .35,.35v1.3c0,.19-.16,.35-.35,.35h-1.3c-.19,0-.35-.16-.35-.35v-1.3c0-.19,.16-.35,.35-.35z" +
                "M15.35,16h1.3c.19,0 .35,.16 .35,.35v1.3c0,.19-.16,.35-.35,.35h-1.3c-.19,0-.35-.16-.35-.35v-1.3c0-.19,.16-.35,.35-.35z"
        const val originalToday =
            "M19,3h-1V1h-2v2H8V1H6v2H5c-1.11,0 -2,0.9 -2,2v14c0,1.1 0.89,2 2,2h14c1.1,0 2,-0.9 2,-2V5c0,-1.1 -0.9,-2 -2,-2z" +
                "M19,19H5V9h14v10z" +
                "M19,7H5V5h14v2z" +
                "M7,11h5v5H7z"
        const val originalPerson =
            "M12,4C9.79,4 8,5.79 8,8s1.79,4 4,4 4,-1.79 4,-4 -1.79,-4 -4,-4z" +
                "M12,6c1.1,0 2,0.9 2,2s-0.9,2 -2,2 -2,-0.9 -2,-2 0.9,-2 2,-2z" +
                "M12,14c-2.67,0 -8,1.34 -8,4v2h16v-2c0,-2.66 -5.33,-4 -8,-4z" +
                "M12,16c2.7,0 5.8,1.29 6,2L6,18c0.23,-0.72 3.31,-2 6,-2z"
        const val originalSettings =
            "M19.43,12.98c0.04,-0.32 0.07,-0.64 0.07,-0.98 0,-0.34 -0.03,-0.66 -0.07,-0.98l2.11,-1.65c0.19,-0.15 0.24,-0.42 0.12,-0.64" +
                "l-2,-3.46c-0.09,-0.16 -0.26,-0.25 -0.44,-0.25 -0.06,0 -0.12,0.01 -0.17,0.03l-2.49,1c-0.52,-0.4 -1.08,-0.73 -1.69,-0.98l-0.38,-2.65" +
                "C14.46,2.18 14.25,2 14,2h-4c-0.25,0 -0.46,0.18 -0.49,0.42l-0.38,2.65c-0.61,0.25 -1.17,0.59 -1.69,0.98l-2.49,-1c-0.06,-0.02 -0.12,-0.03" +
                " -0.18,-0.03 -0.17,0 -0.34,0.09 -0.43,0.25l-2,3.46c-0.13,0.22 -0.07,0.49 0.12,0.64l2.11,1.65c-0.04,0.32 -0.07,0.65 -0.07,0.98" +
                " 0,0.33 0.03,0.66 0.07,0.98l-2.11,1.65c-0.19,0.15 -0.24,0.42 -0.12,0.64l2,3.46c0.09,0.16 0.26,0.25 0.44,0.25 0.06,0 0.12,-0.01" +
                " 0.17,0.03l2.49,-1c0.52,0.4 1.08,0.73 1.69,0.98l0.38,2.65c0.03,0.24 0.24,0.42 0.49,0.42h4c0.25,0 0.46,-0.18 0.49,-0.42l0.38,-2.65" +
                "c0.61,-0.25 1.17,-0.59 1.69,-0.98l2.49,1c0.06,0.02 0.12,0.03 0.18,0.03 0.17,0 0.34,-0.09 0.43,-0.25l2,-3.46c0.12,-0.22 0.07,-0.49" +
                " -0.12,-0.64l-2.11,-1.65z" +
                "M17.45,11.27c0.04,0.31 0.05,0.52 0.05,0.73 0,0.21 -0.02,0.43 -0.05,0.73l-0.14,1.13 0.89,0.7 1.08,0.84" +
                " -0.7,1.21 -1.27,-0.51 -1.04,-0.42 -0.9,0.68c-0.43,0.32 -0.84,0.56 -1.25,0.73l-1.06,0.43 -0.16,1.13 -0.2,1.35h-1.4l-0.19,-1.35" +
                " -0.16,-1.13 -1.06,-0.43c-0.43,-0.18 -0.83,-0.41 -1.23,-0.71l-0.91,-0.7 -1.06,0.43 -1.27,0.51 -0.7,-1.21 1.08,-0.84 0.89,-0.7" +
                " -0.14,-1.13c-0.03,-0.31 -0.05,-0.54 -0.05,-0.74s0.02,-0.43 0.05,-0.73l0.14,-1.13 -0.89,-0.7 -1.08,-0.84 0.7,-1.21 1.27,0.51" +
                " 1.04,0.42 0.9,-0.68c0.43,-0.32 0.84,-0.56 1.25,-0.73l1.06,-0.43 0.16,-1.13 0.2,-1.35h1.39l0.19,1.35 0.16,1.13 1.06,0.43" +
                "c0.43,0.18 0.83,0.41 1.23,0.71l0.91,0.7 1.06,-0.43 1.27,-0.51 0.7,1.21 -1.07,0.85 -0.89,0.7 0.14,1.13z" +
                "M12,8c-2.21,0 -4,1.79 -4,4s1.79,4 4,4 4,-1.79 4,-4 -1.79,-4 -4,-4z" +
                "M12,14c-1.1,0 -2,-0.9 -2,-2s0.9,-2 2,-2 2,0.9 2,2 -0.9,2 -2,2z"
    }
}
