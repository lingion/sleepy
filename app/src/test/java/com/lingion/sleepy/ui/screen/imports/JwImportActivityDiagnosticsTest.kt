package com.lingion.sleepy.ui.screen.imports

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.data.jw.JwParseDiagnostics
import com.lingion.sleepy.data.jw.JwParseDiagnostics.Category
import com.lingion.sleepy.data.jw.JwProtocol
import com.lingion.sleepy.data.jw.JwSchoolInfo
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 抓取失败后给用户看的说明:每种原因说法不同,受限学校补充换网络的提示,原因不明时带上页面特征。 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class JwImportActivityDiagnosticsTest {
    private fun school(type: String, url: String) = JwSchoolInfo("S", "某校", url, type, aliases = emptyList(), sortKeyFull = "s")
    private val linyi = school(JwProtocol.TYPE_ZF_NEW, "http://jwgl.lyu.edu.cn/jwglxt")
    private val qz = school(JwProtocol.TYPE_QZ, "http://jwgl.sdust.edu.cn")
    private val plain = school(JwProtocol.TYPE_PKU, "https://elective.pku.edu.cn")

    private val features = listOf("kbtable", "img_in_table")

    private fun message(category: Category, school: JwSchoolInfo, context: Context? = null): String {
        val diag = JwParseDiagnostics.Result(category, emptyList(), features, 0, "")
        return if (context == null) DiagMapper.mapForTest(diag, school) else DiagMapper.mapImpl(diag, school, context)
    }

    private fun localizedContext(language: String): Context {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val config = Configuration(app.resources.configuration)
        config.setLocale(Locale.forLanguageTag(language))
        return app.createConfigurationContext(config)
    }

    @Test
    fun everyFailureIsExplainedWithAdviceForTheSchool() {
        // 语言 to (校园网提示片段, 强智提示片段)。fr 没有翻译,用来覆盖默认资源;null 是无 Context 时的内置兜底文案。
        val hints = listOf(
            "zh-CN" to ("连接校园网或 VPN" to "强智无法加载"),
            "zh-TW" to ("連線校園網或 VPN" to "強智教務長時間無法載入"),
            "en" to ("campus network or VPN" to "QiangZhi does not load"),
            "es" to ("red del campus o una VPN" to "QiangZhi no carga"),
            "ja" to ("学内ネットワークまたはVPN" to "強智が読み込めない"),
            "fr" to ("连接校园网或 VPN" to "强智教务长时间无法加载"),
            null to ("连接校园网或 VPN" to "强智教务长时间无法加载"),
        )
        val untranslated = localizedContext("fr")
        for ((language, hint) in hints) {
            val (campusHint, qzHint) = hint
            val context = language?.let(::localizedContext)
            assertEquals("$language", Category.entries.size, Category.entries.map { message(it, plain, context) }.toSet().size)
            for (category in Category.entries) {
                val base = message(category, plain, context)
                val label = "$language $category: $base"
                assertTrue(label, "某校" in base && "%" !in base && campusHint !in base && qzHint !in base)
                // 有译文的语言不能回落到默认的简体文案。
                if (language in listOf("zh-TW", "en", "es", "ja")) assertNotEquals(label, message(category, plain, untranslated), base)
                // 页面特征只在原因不明时出现,且只出现一次。
                val expected = if (category == Category.UNKNOWN_EMPTY) 1 else 0
                for (feature in features) assertEquals("$label [$feature]", expected, base.split(feature).size - 1)
                val linyiMessage = message(category, linyi, context)
                assertTrue("$label -> $linyiMessage", linyiMessage.startsWith(base) && campusHint in linyiMessage)
                val qzMessage = message(category, qz, context)
                assertTrue("$label -> $qzMessage", qzMessage.startsWith(base) && qzHint in qzMessage)
            }
        }
        assertTrue("会话已过期" in message(Category.SESSION_EXPIRED, plain))
        assertTrue("kbtable/img_in_table" in message(Category.UNKNOWN_EMPTY, plain))
    }
}
