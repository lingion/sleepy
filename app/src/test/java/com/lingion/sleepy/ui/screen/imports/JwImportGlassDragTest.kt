package com.lingion.sleepy.ui.screen.imports

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JwImportGlassDragTest {

    @Test
    fun `released control stays where it is but never leaves the safe area`() {
        for ((released, expected) in listOf(
            Offset(180f, 420f) to Offset(180f, 420f),
            Offset(-500f, -500f) to Offset(-8f, -12f),
            Offset(2000f, 3000f) to Offset(896f, 2064f),
        )) assertEquals(
            "$released", expected,
            clampJwGlassDragOffset(
                offset = released, baseTopLeft = Offset(24f, 112f), controlSize = IntSize(144, 144), containerSize = IntSize(1080, 2400),
                safeTop = 100f, safeBottom = 80f, safeStart = 16f, safeEnd = 16f,
            ),
        )
    }

    @Test
    fun `drag host tracks independent offsets and raises dragged control to front`() {
        val host = JwGlassDragHostState()
        host.setOffset(JwGlassControlId.Back, Offset(50f, 120f))
        host.setOffset(JwGlassControlId.Capture, Offset(-40f, -300f))

        assertEquals(Offset(50f, 120f), host.offsetOf(JwGlassControlId.Back))
        assertEquals(Offset(-40f, -300f), host.offsetOf(JwGlassControlId.Capture))
        assertEquals(Offset.Zero, host.offsetOf(JwGlassControlId.Refresh))

        host.bringToFront(JwGlassControlId.Back)
        host.bringToFront(JwGlassControlId.Capture)
        assertTrue(host.zOrderOf(JwGlassControlId.Capture) > host.zOrderOf(JwGlassControlId.Back))
    }

}
