package com.lingion.sleepy.util

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** AppPrefs 里每个键都要在类型声明里登记。 */
class AppPrefsStorageTypeTest {

    @Test
    fun every_typed_accessor_key_is_declared() {
        val source = File("src/main/java/com/lingion/sleepy/util/AppPrefs.kt").readText()
        val values = Regex("""const val (KEY_\w+)\s*=\s*"([^"]+)"""").findAll(source)
            .associate { it.groupValues[1] to it.groupValues[2] }
        val used = Regex("""\b(?:get|put)(Boolean|Int|Long|Float|String)\(\s*(KEY_\w+)""").findAll(source)
            .map { it.groupValues[2] to it.groupValues[1].uppercase() }.toList()
        assertTrue(used.isNotEmpty())
        for ((name, type) in used) {
            assertEquals(name, type, AppPrefs.declaredStorageType(values.getValue(name))?.name)
        }
        for ((name, value) in values) {
            assertNotNull(name, AppPrefs.declaredStorageType(value))
        }
    }

    @Test
    fun dynamic_keys_are_declared_and_unknown_keys_are_not() {
        assertEquals(AppPrefs.StorageType.STRING, AppPrefs.declaredStorageType("holiday_transfer_3"))
        assertEquals(AppPrefs.StorageType.STRING, AppPrefs.declaredStorageType("holiday_entries_2026"))
        assertEquals(AppPrefs.StorageType.BOOLEAN, AppPrefs.declaredStorageType("holiday_entries_2026_loaded"))
        assertNull(AppPrefs.declaredStorageType("custom_ratio"))
    }
}
