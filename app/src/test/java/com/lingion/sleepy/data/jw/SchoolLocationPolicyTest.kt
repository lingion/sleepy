package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.TimeUnit

/** 定位取舍:尊重用户授予的精度,只用新鲜且足够精确的位置,跨边界时宁可不给城市。 */
class SchoolLocationPolicyTest {

    private val precise = SchoolLocationMode.PRECISE
    private val approximate = SchoolLocationMode.APPROXIMATE
    private val fix = SchoolLocationFix(23.123456, 114.456789, 30.0, TimeUnit.SECONDS.toNanos(1))

    @Test
    fun `granted permissions decide mode and providers`() {
        for ((coarse, fine, mode) in listOf(Triple(true, true, precise), Triple(true, false, approximate),
            Triple(false, false, null), Triple(false, true, null))) {
            assertEquals("$coarse $fine", mode, SchoolLocationPolicy.modeForPermissions(coarse = coarse, fine = fine))
        }
        val providers = listOf("gps", "network", "fused", "passive", "network")
        assertEquals("大概位置不得启动 GPS", listOf("network", "fused"), SchoolLocationPolicy.providers(approximate, providers))
        assertEquals(listOf("gps", "network", "fused"), SchoolLocationPolicy.providers(precise, providers))
    }

    @Test
    fun `only fresh, accurate and valid fixes are usable`() {
        fun aged(seconds: Long) = fix.copy(ageNanos = TimeUnit.SECONDS.toNanos(seconds))
        for ((mode, sample, usable) in listOf(
            Triple(precise, aged(30), true), Triple(precise, aged(31), false), Triple(precise, aged(-1), false),
            Triple(precise, fix.copy(accuracyMeters = 1_000.0), true), Triple(precise, fix.copy(accuracyMeters = 1_001.0), false),
            Triple(approximate, fix.copy(accuracyMeters = 10_000.0), true),
            Triple(approximate, fix.copy(accuracyMeters = 10_001.0), false),
        ) + listOf(0.0, Double.NaN, Double.POSITIVE_INFINITY).map { Triple(approximate, fix.copy(accuracyMeters = it), false) } +
            listOf(fix.copy(latitude = Double.NaN), fix.copy(latitude = 91.0), fix.copy(longitude = -181.0),
                fix.copy(longitude = Double.POSITIVE_INFINITY)).map { Triple(approximate, it, false) }) {
            assertEquals("$mode $sample", usable, SchoolLocationPolicy.usable(mode, sample))
        }
    }

    @Test
    fun `approximate lookup rounds the fix and a circle crossing a border gives no city`() {
        assertEquals(fix.copy(latitude = 23.12, longitude = 114.46, accuracyMeters = 830.0),
            SchoolLocationPolicy.forCityLookup(approximate, fix))
        assertEquals(fix, SchoolLocationPolicy.forCityLookup(precise, fix))

        val border = SchoolBoundaryFixture.parse("""{"areas":[
            {"name":"A","polygons":[[[[0,0],[1,0],[1,1],[0,1],[0,0]]]]},
            {"name":"B","polygons":[[[[1,0],[2,0],[2,1],[1,1],[1,0]]]]}]}""")
        val near = SchoolLocationFix(0.5, 0.999, 10.0, 0)
        for ((sample, city) in listOf(near to "A", near.copy(accuracyMeters = 500.0) to null,
            SchoolLocationPolicy.forCityLookup(approximate, near) to null,
            SchoolLocationFix(0.5, 0.5, 5_000.0, 0) to "A", SchoolLocationFix(20.0, 20.0, 10.0, 0) to null)) {
            assertEquals("$sample", city, SchoolLocationPolicy.city(border, sample))
        }
    }
}
