package com.lingion.sleepy.data.migration

import org.junit.Assert.assertEquals
import org.junit.Test

class MigrationPackageCodecTest {
    @Test
    fun `write and read preserves manifest and module JSON`() {
        val bytes = MigrationPackageCodec.write(
            modules = mapOf(
                MigrationModule.PREFERENCES to "{\"theme\":\"dark\"}",
                MigrationModule.DATABASE to "{\"tables\":[]}",
                MigrationModule.PERSISTED_STATE to "{\"drafts\":[]}"
            ),
            createdAt = 1234L
        )

        val result = MigrationPackageCodec.read(bytes)

        assertEquals(MigrationBackup.FORMAT, result.manifest.format)
        assertEquals(1, result.manifest.version)
        assertEquals(1234L, result.manifest.createdAt)
        assertEquals("{\"theme\":\"dark\"}", result.modules[MigrationModule.PREFERENCES])
        assertEquals(listOf("database", "persisted_state", "preferences"), result.manifest.modules)
    }

    @Test
    fun `module from a newer version is reported and ignored`() {
        val result = MigrationPackageCodec.read(unknownModulePackage())
        assertEquals(listOf("future_settings"), result.unknownModules)
        assertEquals(0, result.modules.size)
    }

    private fun unknownModulePackage(): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(output).use { zip ->
            zip.putNextEntry(java.util.zip.ZipEntry(MigrationBackup.ENTRY_MANIFEST))
            zip.write(
                MigrationBackup.encodeManifest(
                    MigrationBackup.Manifest(createdAt = 1L, modules = listOf("future_settings"))
                ).toByteArray()
            )
            zip.closeEntry()
            zip.putNextEntry(java.util.zip.ZipEntry("modules/future_settings.json"))
            zip.write("{\"value\":true}".toByteArray())
            zip.closeEntry()
        }
        return output.toByteArray()
    }
}
