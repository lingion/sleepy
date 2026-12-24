package com.lingion.sleepy

import com.lingion.sleepy.data.migration.MigrationPrefsFileMap
import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** 系统备份规则是白名单, 漏掉的偏好文件在换机或云恢复后直接丢失。 */
class SystemBackupRulesTest {
    private val xml = File(System.getProperty("sleepy.test.root"), "app/src/main/res/xml")
    private val expected = MigrationPrefsFileMap.PREFERENCES.map { "$it.xml" }.toSet()

    private fun elements(file: String, tag: String): List<Element> {
        val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(xml, file)).getElementsByTagName(tag)
        return (0 until nodes.length).map { nodes.item(it) as Element }
    }

    private fun sharedPrefs(section: Element): Set<String> {
        val includes = section.getElementsByTagName("include")
        return (0 until includes.length).map { includes.item(it) as Element }
            .filter { it.getAttribute("domain") == "sharedpref" }
            .map { it.getAttribute("path") }
            .toSet()
    }

    @Test fun everyBackupSectionIncludesAllPreferenceFiles() {
        val sections = elements("data_extraction_rules.xml", "cloud-backup") +
            elements("data_extraction_rules.xml", "device-transfer") +
            elements("backup_rules.xml", "full-backup-content")
        assertEquals(3, sections.size)
        sections.forEach { assertEquals(it.tagName, emptySet<String>(), expected - sharedPrefs(it)) }
    }
}
