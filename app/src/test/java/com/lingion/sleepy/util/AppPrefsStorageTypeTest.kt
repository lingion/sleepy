package com.lingion.sleepy.util

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** AppPrefs 里每个按 Boolean/Int/Long/Float 读写的键都要在类型声明里登记。 */
class AppPrefsStorageTypeTest {

    @Test
    fun every_typed_accessor_key_is_declared() {
        val source = File("src/main/java/com/lingion/sleepy/util/AppPrefs.kt").readText()
        val values = Regex("""const val (KEY_\w+)\s*=\s*"([^"]+)"""").findAll(source)
            .associate { it.groupValues[1] to it.groupValues[2] }
        val used = Regex("""\b(?:get|put)(Boolean|Int|Long|Float)\(\s*(KEY_\w+)""").findAll(source)
            .map { it.groupValues[2] to it.groupValues[1].uppercase() }.toList()
        assertTrue(used.isNotEmpty())
        for ((name, type) in used) {
            assertEquals(name, type, AppPrefs.declaredStorageType(values.getValue(name))?.name)
        }
    }
}
