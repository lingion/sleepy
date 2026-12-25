package com.lingion.sleepy.ui.screen.mine

import com.lingion.sleepy.R
import com.lingion.sleepy.data.migration.MigrationPackageCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** 备份恢复失败时, 不是备份、版本过新、损坏三类要给出不同提示。 */
class MigrationImportErrorTest {
    private fun zip(name: String, text: String): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use {
            it.putNextEntry(ZipEntry(name))
            it.write(text.toByteArray())
            it.closeEntry()
        }
        return out.toByteArray()
    }

    private fun messageFor(bytes: ByteArray): Int =
        migrationImportErrorRes(assertThrows(Exception::class.java) { MigrationPackageCodec.read(bytes) })

    @Test
    fun ordinaryFileIsReportedAsNotABackup() {
        assertEquals(R.string.settings_migration_import_not_backup, messageFor("hello".toByteArray()))
        assertEquals(R.string.settings_migration_import_not_backup, messageFor(zip("a.txt", "a")))
    }

    @Test
    fun unreadableManifestIsReportedAsDamaged() {
        assertEquals(R.string.settings_migration_import_damaged, messageFor(zip("manifest.json", "{")))
    }

    @Test
    fun otherFailuresKeepTheGenericMessage() {
        assertEquals(R.string.settings_migration_import_fail, migrationImportErrorRes(IllegalStateException()))
    }
}
