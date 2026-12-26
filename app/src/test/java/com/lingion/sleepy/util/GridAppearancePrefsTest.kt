package com.lingion.sleepy.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 网格卡片文字与节次栏尺寸的读写: 默认值、往返、越界收口。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class GridAppearancePrefsTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("sleepy_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        AppPrefs.clearMemoryCachesForTesting()
    }

    @Test
    fun unset_values_are_the_original_appearance() {
        assertEquals(GridCardTextSpec(), AppPrefs.getGridCardText(context))
        assertEquals(1f, AppPrefs.getPeriodHeaderFontScale(context), 0f)
        assertEquals(1f, AppPrefs.getPeriodHeaderWidthScale(context), 0f)
    }

    @Test
    fun card_text_round_trips_each_field() {
        val spec = GridCardTextSpec(
            name = GridTextSpec(scale = 1.25f, maxLines = 3, x = 0.1f, y = 0.2f),
            sub = GridTextSpec(scale = 0.8f, maxLines = 4, x = 0.9f, y = 0.6f),
        )
        AppPrefs.setGridCardText(context, spec)
        assertEquals(spec, AppPrefs.getGridCardText(context))
    }

    @Test
    fun out_of_range_values_are_clamped() {
        AppPrefs.setGridCardText(
            context,
            GridCardTextSpec(GridTextSpec(9f, 99, -1f, 2f), GridTextSpec(0f, 0, 2f, -1f)),
        )
        assertEquals(
            GridCardTextSpec(GridTextSpec(1.6f, 10, 0f, 1f), GridTextSpec(0.7f, 1, 1f, 0f)),
            AppPrefs.getGridCardText(context),
        )
        AppPrefs.setPeriodHeaderFontScale(context, 5f)
        AppPrefs.setPeriodHeaderWidthScale(context, 0f)
        assertEquals(1.5f, AppPrefs.getPeriodHeaderFontScale(context), 0f)
        assertEquals(0.7f, AppPrefs.getPeriodHeaderWidthScale(context), 0f)
    }
}
