package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 课表保存的来源只用于再次打开教务:目录内学校以目录为准,目录外学校只接受安全网址。 */
class JwSchoolSourceCodecTest {

    private val school = JwSchoolInfo("H", "哈尔滨示例大学", "https://jw.example.edu.cn/", "wisedu",
        catalogId = "example-university-undergraduate")
    private val custom = JwSchoolInfo("", "自定义教务", "https://jw.custom.example/login", "wisedu")

    private fun resolve(json: String, verified: Boolean = true) =
        JwImportDraftCodec.schoolFromSourceJson(json, listOf(school), sourceVerified = verified)
    private fun resolve(saved: JwSchoolInfo, verified: Boolean = true) =
        resolve(JwImportDraftCodec.toSchoolSourceJson(saved), verified)

    @Test
    fun `catalog schools use the catalog URL and custom schools keep their own`() {
        assertEquals(school, resolve(school.copy(url = "https://attacker.example/login")))
        val restored = resolve(custom)!!
        assertEquals(listOf(custom.name, custom.url, custom.type), listOf(restored.name, restored.url, restored.type))
    }

    @Test
    fun `untrusted, malformed or mismatched sources are rejected`() {
        for (json in listOf("", "not json", """{"schemaVersion":1,"sourceType":"file"}""")) assertNull(json, resolve(json))
        for (saved in listOf(
            school.copy(catalogId = "unknown-school"),
            school.copy(name = "另一所学校"),
            school.copy(type = "zf_new"),
            custom.copy(url = "https://user:pass@jw.example/login"),
            custom.copy(url = "javascript:alert(1)"),
        )) assertNull("$saved", resolve(saved))
        assertNull(resolve(school, verified = false))
        assertNull(resolve(custom, verified = false))
    }
}
