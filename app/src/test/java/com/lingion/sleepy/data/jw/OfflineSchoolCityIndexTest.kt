package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.GZIPInputStream

/** 离线城市边界:坐标只在边界内才给出城市,不取最近的城市,也不拿省界冒充城市。 */
class OfflineSchoolCityIndexTest {

    private companion object {
        val index by lazy {
            GZIPInputStream(File("src/main/assets/school_city_boundaries.bin.gz").inputStream())
                .use { OfflineSchoolCityIndex.parse(it) }
        }
    }

    @Test
    fun `bundled boundaries resolve known coordinates`() {
        for ((point, city) in listOf(
            (23.103775 to 114.471620) to "惠州市",
            // 珠三角相邻城市
            (23.1385 to 113.0270) to "佛山市", (23.1291 to 113.2644) to "广州市",
            (22.5431 to 114.0579) to "深圳市", (23.0207 to 113.7518) to "东莞市",
            // 直辖市的区归到市
            (39.9042 to 116.4074) to "北京市", (31.2304 to 121.4737) to "上海市",
            (39.1256 to 117.1902) to "天津市", (29.5630 to 106.5516) to "重庆市",
            (22.3193 to 114.1694) to "香港", (22.1987 to 113.5439) to "澳门",
            (25.0330 to 121.5654) to "臺北市", (24.1477 to 120.6736) to "臺中市", (25.012 to 121.465) to "新北市",
            (22.6273 to 120.3014) to "高雄市", (23.565 to 119.565) to "澎湖縣", (24.432 to 118.318) to "金門縣",
            (26.151 to 119.930) to "連江縣",
            // 县级市归到所属地级市:昆山、共青城
            (31.385 to 120.953) to "苏州市", (29.2 to 115.8) to "九江市",
            (37.4220 to -122.0840) to null, (0.0 to 0.0) to null, (35.6762 to 139.6503) to null,
            (Double.NaN to 114.0) to null, (23.0 to Double.POSITIVE_INFINITY) to null,
            (91.0 to 114.0) to null, (23.0 to -181.0) to null,
        )) assertEquals("$point", city, index.cityAt(point.first, point.second))
    }

    @Test
    fun `holes, islands and province outlines are respected`() {
        val small = SchoolBoundaryFixture.parse("""{"areas":[{"name":"A","polygons":[
            [[[0,0],[10,0],[10,10],[0,10],[0,0]],[[4,4],[6,4],[6,6],[4,6],[4,4]]],
            [[[20,20],[22,20],[22,22],[20,22],[20,20]]]]},
            {"name":"台湾省","polygons":[[[[120,20],[125,20],[125,26],[120,26],[120,20]]]]}]}""")
        for ((point, city) in listOf((1.0 to 1.0) to "A", (0.0 to 2.0) to "A", (21.0 to 21.0) to "A",
            (5.0 to 5.0) to null, (15.0 to 15.0) to null, (25.0330 to 121.5654) to null)) {
            assertEquals("$point", city, small.cityAt(point.first, point.second))
        }
        assertEquals(setOf("A"), small.cityNames.toSet())
    }

    @Test
    fun `every city in the school table has a boundary or an audited reason`() {
        val names = index.cityNames.map(SchoolCityIndex::normalizeCity).toSet()
        val reasons = OfflineSchoolCityIndex.unsupportedCityReasons
        val used = SchoolCityIndex.parse(File("src/main/assets/school_cities.json").readText()).values.flatten().toSet()
        assertEquals(reasons.keys, used.filter { SchoolCityIndex.normalizeCity(it) !in names }.toSet())
        assertTrue(reasons.values.all { it.isNotBlank() })

        // 学校写县级市或简称时,仍能由边界城市找到。
        val kunshan = JwSchoolInfo("K", "昆山杜克大学", cities = listOf("昆山市"))
        val linxia = JwSchoolInfo("L", "临夏现代职业学院", cities = listOf("临夏州"))
        for ((city, expected) in mapOf("苏州市" to listOf(kunshan), "临夏回族自治州" to listOf(linxia), "临夏" to emptyList())) {
            assertEquals(city, expected, SchoolCityIndex.schoolsInCity(listOf(kunshan, linxia), city))
        }
    }
}
