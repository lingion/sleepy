package com.lingion.sleepy.data.jw

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 按城市推荐学校:城市表来自官方资料,不从校名猜测。 */
class SchoolCityIndexTest {

    private val metadata = JSONObject(File("src/main/assets/school_cities.json").readText())
    private val cities by lazy { SchoolCityIndex.parse(metadata.toString()) }

    private fun school(name: String, sortKey: String, pinyin: String, vararg cities: String,
        status: String = JwSchoolInfo.STATUS_SUPPORTED) =
        JwSchoolInfo(sortKey, name, status = status, sortKeyFull = pinyin, cities = cities.toList())
    private fun strings(array: JSONArray) = (0 until array.length()).map { array.getString(it) }

    @Test
    fun `lookup matches whole city names, sorts by pinyin and lists each school once`() {
        val hefei = school("合肥大学", "H", "hefeidaxue", "合肥市")
        val pending = school("安庆学校", "A", "anqingxuexiao", "合肥市", status = JwSchoolInfo.STATUS_PENDING)
        val anhui = school("安徽大学", "A", "anhuidaxue", "合肥市", "保定市")
        val feicheng = school("肥城学校", "F", "feichengxuexiao", "肥城市")
        val unknown = JwSchoolInfo("B", "保定未知学校")
        val input = listOf(hefei, pending, anhui, anhui, feicheng, unknown)
        for ((city, expected) in mapOf(
            " 合肥 " to listOf(anhui, pending, hefei),
            "保定市" to listOf(anhui),
            "肥" to emptyList(),
            "安徽省" to emptyList(),
            " " to emptyList(),
        )) assertEquals(city, expected, SchoolCityIndex.schoolsInCity(input, city))
        assertEquals(mapOf("学校" to listOf("合肥市")),
            SchoolCityIndex.parse("""{"_source":"official","schools":{"学校":["", "合肥市"]}}"""))
    }

    @Test
    fun `city table covers every supported school and matches the catalogue`() {
        val schools = JwImportViewModel.parseSchoolsJson(File("src/main/assets/schools.json").readText())
        val names = schools.map { it.name }
        assertEquals("同名学校无法关联城市", emptySet<String>(), names.groupingBy { it }.eachCount().filterValues { it > 1 }.keys)
        assertEquals(emptyList<String>(), names.filter { it.isBlank() || it != it.trim() })
        assertEquals("已支持学校缺少城市", emptySet<String>(), schools.filter { it.isSupported }.map { it.name }.toSet() - cities.keys)
        assertEquals("城市表残留目录外学校", emptySet<String>(), cities.keys - names.toSet())
        val raw = metadata.getJSONObject("schools")
        assertEquals("城市为空、重复或带空格", emptyList<String>(), raw.keys().asSequence().filter { name ->
            val values = strings(raw.getJSONArray(name))
            values.isEmpty() || values.distinct() != values || values.any { it.isBlank() || it != it.trim() }
        }.toList())

        // 整个目录(含跨城校区、独立学院和研究生条目)参与推荐,不多不少。
        val located = schools.map { it.copy(cities = cities[it.name].orEmpty()) }
        for (city in listOf("常州市", "绍兴市", "漳州市", "南京市")) {
            assertEquals(city, cities.filterValues { city in it }.keys,
                SchoolCityIndex.schoolsInCity(located, city).map { it.name }.toSet())
        }
    }

    @Test
    fun `misleading names and extra campuses use their real cities`() {
        for ((name, expected) in mapOf(
            "五邑大学" to "江门市", "燕山大学" to "秦皇岛市", "东北大学秦皇岛分校" to "秦皇岛市", "山东大学（威海）" to "威海市",
            "广东东软学院" to "佛山市", "成都理工大学工程技术学院" to "乐山市", "南京师范大学中北学院" to "镇江市",
            "南京邮电大学通达学院" to "扬州市", "青岛农业大学海都学院" to "烟台市", "电子科技大学中山学院" to "中山市",
            "浙江工业大学之江学院" to "绍兴市", "江西农业大学南昌商学院" to "九江市",
        )) assertEquals(name, listOf(expected), cities[name])
        for ((name, campus) in listOf(
            "河海大学" to "常州市", "南京航空航天大学" to "常州市", "合肥工业大学" to "宣城市", "广东医科大学" to "东莞市",
            "华南师范大学" to "汕尾市", "苏州科技大学天平学院" to "苏州市", "苏州科技大学天平学院" to "南京市",
            "厦门大学" to "漳州市", "厦门大学 - 研究生" to "漳州市",
        )) assertTrue("$name $campus", campus in cities.getValue(name))
        assertEquals(cities["中国科学技术大学"], cities["中国科学技术大学 - 研究生"])
    }

    @Test
    fun `campus overrides cite sources and apply to explicit aliases only`() {
        val aliases = metadata.getJSONObject("_nameMappings")
        val overrides = metadata.getJSONObject("_campusOverrides")
        for (canonical in overrides.keys()) {
            val entry = overrides.getJSONObject(canonical)
            val sources = strings(entry.getJSONArray("sources"))
            assertTrue(canonical, sources.isNotEmpty() && sources.all { it.startsWith("https://") })
            assertTrue(canonical, entry.getString("reason").isNotBlank())
            val names = cities.keys.filter { aliases.optString(it, it) == canonical }
            assertTrue("没有学校使用: $canonical", names.isNotEmpty())
            for (name in names) assertEquals(name, strings(entry.getJSONArray("cities")), cities[name])
        }
    }
}
