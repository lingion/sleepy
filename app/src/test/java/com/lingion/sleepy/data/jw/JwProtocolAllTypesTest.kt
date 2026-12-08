package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T8 — JwProtocol 常量完备性 + displayName/category 一致性。
 */
class JwProtocolAllTypesTest {

    @Test
    fun `ALL_TYPES contains cf_new`() {
        assertTrue(JwProtocol.ALL_TYPES.contains(JwProtocol.TYPE_CF_NEW))
        assertEquals("青果教务（新版）", JwProtocol.displayName(JwProtocol.TYPE_CF_NEW))
        assertEquals("cf", JwProtocol.category(JwProtocol.TYPE_CF_NEW))
    }

    @Test
    fun `hunan protocols keep their catalog IDs and category`() {
        for (type in listOf("hnust", "hniu")) {
            assertTrue(type, type in JwProtocol.ALL_TYPES)
            assertEquals(type, "hnust", JwProtocol.category(type))
        }
    }

    @Test
    fun `ALL_TYPES has consistent displayName for every entry`() {
        for (t in JwProtocol.ALL_TYPES) {
            assertTrue("type $t displayName 必须非空", JwProtocol.displayName(t).isNotBlank())
            assertTrue(
                "type $t category 必须落到已知九档之一",
                JwProtocol.category(t) in setOf("qz", "zf", "urp", "wisedu", "cqu", "chaoxing", "eams5", "hnust", "cf", "other"),
            )
        }
    }
}
