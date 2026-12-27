package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 协议注册、按声明协议分发,以及多解析器同场时的裁决。 */
class JwParserRegistryTest {

    private fun page(path: String) = File("src/test/resources/$path.html").readText()

    @Test
    fun `every registered type has a parser and catalogue labels`() {
        val categories = setOf("qz", "zf", "urp", "wisedu", "cqu", "chaoxing", "eams5", "hnust", "cf", "other")
        val types = JwProtocol.ALL_TYPES + JwProtocol.WAKEUP_COMPAT_TYPES + JwProtocol.TYPE_JW_HOME
        assertEquals("类型不得重复登记", types.distinct(), types)
        for (type in types) {
            assertTrue(type, JwImportViewModel.isRoutable(type))
            JwParserRegistry.parserFor(type, "")
            assertTrue(type, JwProtocol.displayName(type).isNotBlank())
            assertTrue(type, JwProtocol.category(type) in categories)
        }
        assertEquals("cf", JwProtocol.category(JwProtocol.TYPE_CF_NEW))
        assertEquals("hnust", JwProtocol.category(JwProtocol.TYPE_HNIU))

        assertFalse(JwImportViewModel.isRoutable("unknown_type"))
        val error = assertThrows(IllegalArgumentException::class.java) {
            JwImportViewModel.dispatchParser("<html/>", "unknown_type")
        }
        assertTrue(error.message!!, "暂不支持" in error.message!! && "unknown_type" in error.message!!)
    }

    @Test
    fun `run-all returns the result of the parser that owns the page`() {
        listOf(
            Winner("jw_fixtures/detection-pages/zf-old-xskbcx-courses", JwProtocol.TYPE_ZF, 6),
            Winner("jw_fixtures/detection-pages/zf-new-xskbcx-kblist", JwProtocol.TYPE_ZF_NEW, 3),
            Winner("jw_fixtures/detection-pages/qz-base-xskb-courses", JwProtocol.TYPE_QZ, 5),
            Winner("jw_fixtures/adversarial/cross-fp-parsers/qz_html_into_newzf", JwProtocol.TYPE_QZ, 7),
            Winner("jw_fixtures/adversarial/cross-fp-parsers/zfnew_kblist_into_qzparser", JwProtocol.TYPE_ZF_NEW, 2),
            Winner("jw_fixtures/cf-chengfang/typical_two_courses", JwProtocol.TYPE_CF, 2),
            Winner("jw_fixtures/pku-bnuz/pku_normal", JwProtocol.TYPE_PKU, 3),
            Winner("jw_fixtures/pku-bnuz/bnuz_normal", JwProtocol.TYPE_BNUZ, 6),
            Winner("jw_fixtures/hnust-urp/hnust_kbtable_hidden_div", JwProtocol.TYPE_HNUST, 6),
        ).forEach { (file, type, count) ->
            val html = page(file)
            val best = JwImportViewModel.tryAllParsersForTest(html)
            assertEquals(file, count, best.size)
            assertEquals(file, JwImportViewModel.dispatchParser(html, type).generateCourseList(), best)
        }
    }

    @Test
    fun `parsers of other systems do not claim a foreign page`() {
        fun attempt(file: String, parser: String) =
            JwImportViewModel.tryAllParsersForTestWithAttempts(page("jw_fixtures/adversarial/cross-fp-parsers/$file"))
                .second.first { it.parserName == parser }

        assertEquals(0, attempt("cf_kbxx_into_newzf", "JwNewZfParser").courseCount)
        val qz = attempt("zfnew_kblist_into_qzparser", "JwQzParser")
        assertEquals(0 to "NO_TABLE_CONTAINER_MARKER", qz.courseCount to qz.exception)
    }

    @Test
    fun `login and unknown pages yield no courses from any parser`() {
        listOf(
            "jw_fixtures/detection-pages/zf-old-login",
            "jw_fixtures/adversarial/empty-semester/unknown_protocol_all_parsers_empty",
            "jw_fixtures/adversarial/login-expired/bnuz_es_default_login",
        ).forEach { file ->
            val (best, attempts) = JwImportViewModel.tryAllParsersForTestWithAttempts(page(file))
            assertEquals(file, emptyList<JwCourse>(), best)
            assertTrue(file, attempts.any { it.parserName == "JwOldZfParser(type=0)" })
            assertTrue(file, attempts.all { it.courseCount == 0 })
        }
    }

    @Test
    fun `declared type wins over higher confidence parsers`() {
        val html = page("jw_fixtures/detection-pages/qz-base-xskb-courses")
        for (type in listOf(JwProtocol.TYPE_QZ, JwProtocol.TYPE_ZF_NEW)) {
            assertEquals(
                type,
                JwImportViewModel.dispatchParser(html, type).generateCourseList(),
                JwParserRegistry.selectBest(html, declaredType = type).first,
            )
        }
    }

    /** jw_home 只登记学校主页:可打开、自动识别协议,自身永远不参与裁决。 */
    @Test
    fun `home-only type uses automatic detection and never competes`() {
        val html = page("jw_fixtures/detection-pages/zf-old-xskbcx-courses")
        val home = JwParserRegistry.parserFor(JwProtocol.TYPE_JW_HOME, html)
        assertEquals(emptyList<JwCourse>(), home.generateCourseList())
        assertEquals(0 to emptyList<String>(), home.confidence() to home.matchedFeatures())
        assertFalse(JwProtocol.TYPE_JW_HOME in JwParserRegistry.allCandidates(html).map { it.first })
        assertEquals(
            listOf(true, true, false, false),
            listOf("", JwProtocol.TYPE_JW_HOME, JwProtocol.TYPE_QZ, JwProtocol.TYPE_SG_ASSET)
                .map(JwImportViewModel::isAutoDetectProtocol),
        )
    }

    private data class Winner(val file: String, val type: String, val count: Int)
}
