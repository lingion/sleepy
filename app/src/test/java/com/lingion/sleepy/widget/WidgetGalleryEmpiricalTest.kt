package com.lingion.sleepy.widget

import android.appwidget.AppWidgetManager
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.ui.screen.widget.WidgetGalleryScreen
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h2400dp-port-mdpi", application = SleepyApp::class)
class WidgetGalleryEmpiricalTest {

    @get:Rule
    val compose = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<SleepyApp>()
    private val groups = WidgetGalleryData.buildGroups()
    private val suffix = "（多尺寸）"

    // 标题不显示尺寸后缀；收起的多尺寸组只在读屏描述里带后缀。
    /** 组标题与界面一致: 取标签里 " · " 之前的基础名, 尺寸后缀只出现在变体卡片上。 */
    private fun title(group: WidgetGalleryGroup) =
        app.getString(group.primaryVariant.displayNameRes).substringBefore(" · ")

    /** 展开标题与主尺寸卡片同名；预览图的无障碍描述只属于可添加的卡片。 */
    private fun variantCard(name: String) = compose.onNode(hasText(name) and hasContentDescription(name))

    private fun toggle(group: WidgetGalleryGroup) {
        val name = title(group)
        compose.onNode(hasText(name) and hasContentDescription(name).not())
            .performScrollTo().performClick()
    }

    private fun assertExpanded(expanded: WidgetGalleryGroup?) {
        compose.onAllNodesWithContentDescription(suffix, substring = true).assertCountEquals(groups.size - if (expanded == null) 0 else 1)
        groups.forEach { group ->
            group.allVariants.forEach { variant ->
                val name = app.getString(variant.displayNameRes)
                if (group == expanded) {
                    variantCard(name).performScrollTo().assertIsDisplayed().assertHasClickAction()
                } else if (variant != group.primaryVariant) {
                    compose.onNodeWithText(name).assertDoesNotExist()
                }
            }
        }
    }

    /** 五个家族默认收起，一次只展开一个；点过的卡片冷却两秒防连点，不影响同组其他卡片。 */
    @Test
    fun galleryExpandsOneFamilyAtATimeAndCoolsDownTheTappedCard() {
        shadowOf(AppWidgetManager.getInstance(app)).setRequestPinAppWidgetSupported(true)
        compose.setContent {
            SleepyThemeProvider(darkTheme = false, themeKey = "default") { WidgetGalleryScreen(onBack = {}) }
        }
        assertExpanded(null)
        groups.forEach { group ->
            toggle(group)
            assertExpanded(group)
        }
        toggle(groups.last())
        assertExpanded(null)

        toggle(groups[1])
        val names = groups[1].allVariants.map { app.getString(it.displayNameRes) }
        val tapped = names.last()
        variantCard(tapped).performScrollTo().performClick()
        variantCard(tapped).performScrollTo().assertHasNoClickAction()
        (names - tapped).forEach { variantCard(it).performScrollTo().assertHasClickAction() }
        compose.mainClock.advanceTimeBy(2100)
        variantCard(tapped).performScrollTo().assertHasClickAction()
    }
}
