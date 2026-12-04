package com.lingion.sleepy.ui.screen.imports

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import com.lingion.sleepy.testutil.readProjectSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JwImportGlassDragTest {

    @Test
    fun `offset inside safe bounds stays at exact release point without snapping back`() {
        val released = clampJwGlassDragOffset(
            offset = Offset(180f, 420f),
            baseTopLeft = Offset(24f, 112f),
            controlSize = IntSize(144, 144),
            containerSize = IntSize(1080, 2400),
            safeTop = 100f,
            safeBottom = 80f,
            safeStart = 0f,
            safeEnd = 0f,
        )
        assertEquals(Offset(180f, 420f), released)
    }

    @Test
    fun `offset past screen edges clamps to safe insets`() {
        val topLeftClamped = clampJwGlassDragOffset(
            offset = Offset(-500f, -500f),
            baseTopLeft = Offset(24f, 112f),
            controlSize = IntSize(144, 144),
            containerSize = IntSize(1080, 2400),
            safeTop = 100f,
            safeBottom = 80f,
            safeStart = 16f,
            safeEnd = 16f,
        )
        assertEquals(Offset(-8f, -12f), topLeftClamped)

        val bottomRightClamped = clampJwGlassDragOffset(
            offset = Offset(2000f, 3000f),
            baseTopLeft = Offset(24f, 112f),
            controlSize = IntSize(144, 144),
            containerSize = IntSize(1080, 2400),
            safeTop = 100f,
            safeBottom = 80f,
            safeStart = 16f,
            safeEnd = 16f,
        )
        assertEquals(Offset(896f, 2064f), bottomRightClamped)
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

    @Test
    fun `all nine import glass controls wire independent long-press dragging`() {
        val chrome = readProjectSource("app/src/main/java/com/lingion/sleepy/ui/screen/imports/JwImportGlassChrome.kt")
        val screen = readProjectSource("app/src/main/java/com/lingion/sleepy/ui/screen/imports/JwWebViewLoginScreen.kt")

        assertTrue(screen.contains("JwImportGlassOverlay("))
        assertTrue(chrome.contains("R.string.jw_glass_drag_hint"))
        assertTrue(chrome.contains("jw_toolbar_collapse_toggle"))
        JwGlassControlId.entries.forEach { id ->
            assertTrue(
                "Missing draggable wiring for $id",
                chrome.contains("jwDraggableGlassControl(JwGlassControlId.${id.name}"),
            )
        }
    }

    @Test
    fun `expanded toolbar uses one shared Glasmio spring transition and unified GlassSurface controls`() {
        val chrome = readProjectSource("app/src/main/java/com/lingion/sleepy/ui/screen/imports/JwImportGlassChrome.kt")

        assertTrue(chrome.contains("TransformOrigin(1f, 0.5f)"))
        assertTrue(chrome.contains("JwImportGlassToolbarSharedSpring"))
        assertTrue(chrome.contains("JwImportGlassDragLift"))
        assertTrue(chrome.contains("translationY = rowPitchPx * expandProgress"))
        assertTrue(chrome.contains("GlassSurface("))
        assertTrue(chrome.contains("hasBaseLayout && rawOffset != Offset.Zero"))
        assertTrue("Should not split expand button across AnimatedContent crossfade", !chrome.contains("AnimatedContent("))
    }
}
