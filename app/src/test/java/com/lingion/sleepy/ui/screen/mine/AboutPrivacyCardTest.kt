package com.lingion.sleepy.ui.screen.mine

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.ui.component.liquidglass.GlassHost
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h800dp-mdpi")
class AboutPrivacyCardTest {
    @get:Rule val compose = createComposeRule()

    @Test fun productionGlassExternalLinksShareTextEdgesAndButtonGeometryWithSeparateDestinations() {
        val opens = intArrayOf(0, 0, 0)
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalUiStyle provides UiStyle.LiquidGlass) {
                    GlassHost {
                        Box(Modifier.width(328.dp)) {
                            AboutExternalLinks(
                                onOpenSource = { opens[0]++ },
                                onOpenPrivacy = { opens[1]++ },
                                onOpenLicenses = { opens[2]++ },
                                modifier = Modifier.testTag("external_links"),
                            )
                        }
                    }
                }
            }
        }
        val titles = listOf("开源地址", "隐私政策", "开源声明")
        val details = listOf(
            "github.com/lingion/sleepy", "sleepy.qdp.qzz.io/privacy", "在官网查看许可、贡献者与完整来源清单",
        )
        val destinations = listOf(
            "https://github.com/lingion/sleepy", "https://sleepy.qdp.qzz.io/privacy", "https://sleepy.is-my.app/licenses/",
        )
        val actionTags = listOf("about_source_link", "about_privacy_link", "about_license_entry")
        val container = compose.onNodeWithTag("external_links").fetchSemanticsNode().boundsInRoot
        val titleBounds = titles.map { compose.onNodeWithText(it, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot }
        assertProjectTitleOrder(titleBounds)
        val buttonBounds = actionTags.map { compose.onNodeWithTag(it).fetchSemanticsNode().boundsInRoot }
        details.forEachIndexed { index, detail ->
            val title = compose.onNodeWithText(titles[index], useUnmergedTree = true)
            val link = compose.onNodeWithText(detail, useUnmergedTree = true)
            val button = compose.onNodeWithTag(actionTags[index])
            val icon = compose.onNodeWithContentDescription(titles[index], useUnmergedTree = true)
            title.assertIsDisplayed()
            link.assertIsDisplayed()
            button.assertHasClickAction()
            val linkBounds = link.fetchSemanticsNode().boundsInRoot
            val iconBounds = icon.fetchSemanticsNode().boundsInRoot
            assertEquals("All three titles share a leading edge", titleBounds.first().left, titleBounds[index].left, .1f)
            assertEquals("Each description starts at its title", titleBounds[index].left, linkBounds.left, .1f)
            assertEquals("All three actions share a trailing edge", buttonBounds.first().right, buttonBounds[index].right, .1f)
            assertEquals("All three action widths match", buttonBounds.first().width, buttonBounds[index].width, .1f)
            assertEquals("All three action heights match", buttonBounds.first().height, buttonBounds[index].height, .1f)
            assertEquals("The native action slot is 48dp wide", 48f * compose.density.density, buttonBounds[index].width, .1f)
            assertEquals("The native action slot is 48dp high", 48f * compose.density.density, buttonBounds[index].height, .1f)
            assertEquals("Each external icon is 20dp wide", 20f * compose.density.density, iconBounds.width, .1f)
            assertEquals("Each external icon is 20dp high", 20f * compose.density.density, iconBounds.height, .1f)
            assertEquals("Each icon is centered in its slot", buttonBounds[index].center.x, iconBounds.center.x, .1f)
            assertTrue("Descriptions leave room for their independent action", linkBounds.right <= buttonBounds[index].left + .1f)
            assertTrue("Titles fit inside the production container", titleBounds[index].left >= container.left && titleBounds[index].right <= container.right)
            assertTrue("Descriptions fit inside the production container", linkBounds.left >= container.left && linkBounds.right <= container.right)
            assertTrue("Actions fit inside the production container", buttonBounds[index].right <= container.right)
            val layout = assertActualLink(link, destinations[index])
            assertFalse("Descriptions wrap without losing content", layout.hasVisualOverflow)

            link.performTouchInput { click(layout.getBoundingBox(0).center) }
            assertEquals("The link opens its own destination exactly once", 1, opens[index])
            button.performClick()
            assertEquals("The independent button opens that destination once", 2, opens[index])
            opens.forEachIndexed { target, count ->
                assertEquals("A destination does not trigger another destination", if (target <= index) 2 else 0, count)
            }
        }
    }

    /** Material 样式, 以及 Glass 样式但没有玻璃宿主时, 都用 Material 的链接和图标布局。 */
    @Test fun productionMaterialExternalLinksKeepProjectOrderAndSeparateDestinations() {
        val opens = intArrayOf(0, 0, 0)
        var style by mutableStateOf(UiStyle.Classic)
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalUiStyle provides style) {
                    GlassHost(enabled = false) {
                        Box(Modifier.width(328.dp)) {
                            AboutExternalLinks(
                                onOpenSource = { opens[0]++ },
                                onOpenPrivacy = { opens[1]++ },
                                onOpenLicenses = { opens[2]++ },
                            )
                        }
                    }
                }
            }
        }
        for (current in listOf(UiStyle.Classic, UiStyle.LiquidGlass)) {
            style = current
            opens.fill(0)
            assertProjectTitleOrder(listOf("开源地址", "隐私政策", "开源声明").map {
                compose.onNodeWithText(it, useUnmergedTree = true).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            })
            listOf(
                Triple("github.com/lingion/sleepy", "https://github.com/lingion/sleepy", "about_source_link"),
                Triple("sleepy.qdp.qzz.io/privacy", "https://sleepy.qdp.qzz.io/privacy", "about_privacy_link"),
            ).forEachIndexed { index, (detail, destination, actionTag) ->
                val link = compose.onNodeWithText(detail, useUnmergedTree = true).assertIsDisplayed()
                val layout = assertActualLink(link, destination)
                assertFalse("$current: 网址完整显示", layout.hasVisualOverflow)
                link.performTouchInput { click(layout.getBoundingBox(0).center) }
                assertEquals("$current: 文字链接打开一次", 1, opens[index])
                compose.onNodeWithTag(actionTag).assertHasClickAction().performTouchInput { click() }
                assertEquals("$current: 图标打开同一个地址", 2, opens[index])
            }
            compose.onNodeWithTag("about_license_entry").assertHasClickAction().performTouchInput { click() }
            assertEquals("$current: 互不串台", listOf(2, 2, 1), opens.toList())
        }
    }

    private fun assertProjectTitleOrder(bounds: List<Rect>) {
        bounds.zipWithNext().forEach { (before, after) ->
            assertTrue("Project information stays source, privacy, then license without overlap", before.bottom <= after.top)
        }
    }



    private fun assertActualLink(link: SemanticsNodeInteraction, destination: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        link.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        val text = layout.layoutInput.text
        val annotation = text.getLinkAnnotations(0, text.length).single()
        assertEquals(destination, (annotation.item as LinkAnnotation.Url).url)
        assertEquals("External descriptions remain visibly underlined", TextDecoration.Underline, layout.layoutInput.style.textDecoration)
        return layout
    }
}
