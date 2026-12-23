package com.lingion.sleepy.data.jw

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 学校目录的整体约束:每条都能识别、能路由、能唯一定位;具体学校的事实见 [Schools179CrossValidationTest]。 */
class SchoolsJsonConsistencyTest {

    private val json = File("src/main/assets/schools.json").readText()
    private val schools = JwImportViewModel.parseSchoolsJson(json)

    @Test
    fun `every protocol used by the catalogue is routable and has a display name and category`() {
        val types = schools.mapNotNull { it.type }.toSet()
        val bad = types.filter { type ->
            !JwImportViewModel.isRoutable(type) || JwProtocol.category(type).isBlank() ||
                JwProtocol.displayName(type).let { it.isBlank() || it == type }
        }
        assertEquals(emptyList<String>(), bad)
        assertEquals("仅此一校使用的协议不得在改目录时丢失", emptySet<String>(), setOf(
            JwProtocol.TYPE_HNUST, JwProtocol.TYPE_CF, JwProtocol.TYPE_PKU, JwProtocol.TYPE_BNUZ, JwProtocol.TYPE_SEU,
            JwProtocol.TYPE_ZJU, JwProtocol.TYPE_USTC, JwProtocol.TYPE_SCU, JwProtocol.TYPE_NEU,
        ) - types)
    }

    @Test
    fun `entries have unique keys, known status and admission matching that status`() {
        val array = JSONArray(json)
        val statuses = (0 until array.length()).map { array.getJSONObject(it).optString("status") }.toSet()
        assertEquals("状态写错会被静默降为待适配", emptySet<String>(), statuses -
            setOf("", "supported", "pending", "grad_supported", "grad_pending", "legacy", "unverified", "grad_unverified"))
        assertEquals(emptyList<String>(), schools.groupBy { it.stableKey }.filterValues { it.size > 1 }.keys.toList())
        assertEquals("未验证条目必须有目录标识", emptyList<String>(),
            schools.filter { !it.isSupported && it.catalogId.isBlank() }.map { it.name })
        assertEquals("准入与状态不符", emptyList<String>(),
            schools.filter { it.canImport != (it.isSupported || it.isUnverified) }.map { it.name })
        // 只防批量误删;新增学校不需要改这里。
        assertTrue("已支持学校减少到 ${schools.count { it.isSupported }}", schools.count { it.isSupported } >= 357)
    }
}
