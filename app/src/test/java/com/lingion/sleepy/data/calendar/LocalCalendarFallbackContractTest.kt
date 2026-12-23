package com.lingion.sleepy.data.calendar

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class LocalCalendarFallbackContractTest {
    private val info = SystemCalendarInfo(42, "Sleepy", "com.lingion.sleepy.account", "LOCAL")
    private inner class Store : LocalCalendarStore {
        var permission = true
        var queryFailure = false
        var ownedFailure = false
        var insertFailure = false
        var enableResult = true
        var inserts = 0
        var enables = 0
        var queries = 0
        var rows = emptyList<LocalCalendarRow>()
        var calendars = emptyList<LocalCalendarRow>()
        override fun hasPermissions() = permission
        override fun queryWritable(): List<LocalCalendarRow> {
            queries++
            check(!queryFailure)
            return calendars
        }
        override fun queryOwned(): List<LocalCalendarRow> {
            queries++
            check(!ownedFailure)
            return rows
        }
        override fun enable(row: LocalCalendarRow): Boolean {
            enables++
            return enableResult
        }
        override fun insert(): SystemCalendarInfo? {
            inserts++
            if (insertFailure) return null
            Thread.sleep(10) // Widen the race window; the policy must hold its lock throughout.
            rows = listOf(LocalCalendarRow(info, true, false, true, true))
            return info
        }
    }

    @Test
    fun repeatedAndConcurrentCallsCreateExactlyOneCalendar() = runBlocking {
        val policy = LocalCalendarFallback()
        val store = Store()
        val results = (1..20).map { async(Dispatchers.Default) { policy.writable(store) } }.awaitAll()
        assertEquals(List(20) { listOf(info) }, results)
        assertEquals(1, store.inserts)
    }

    @Test
    fun calendarIsNeverInsertedWhenTheProviderStateIsUnknownOrUnusable() = runBlocking {
        val hidden = LocalCalendarRow(info, true, false, true, false)
        val cases = mapOf(
            "没有权限" to Store().apply { permission = false },
            "可写日历查询失败" to Store().apply { queryFailure = true },
            "自有日历查询失败" to Store().apply { ownedFailure = true },
            "修复失败" to Store().apply { rows = listOf(hidden); enableResult = false },
            "自有日历已删除" to Store().apply { rows = listOf(LocalCalendarRow(info, true, true, true, true)) },
            "自有日历不可写" to Store().apply { rows = listOf(LocalCalendarRow(info, false, false, true, true)) },
        )
        for ((name, store) in cases) {
            assertEquals(name, emptyList<SystemCalendarInfo>(), LocalCalendarFallback().writable(store))
            assertEquals(name, 0, store.inserts)
        }
        assertEquals("没有权限时连查询都不做", 0, cases.getValue("没有权限").queries)
        val failedInsert = Store().apply { insertFailure = true }
        assertEquals(emptyList<SystemCalendarInfo>(), LocalCalendarFallback().writable(failedInsert))
        assertEquals(1, failedInsert.inserts)
    }

    @Test
    fun hiddenOwnedCalendarIsRepairedInPlace() = runBlocking {
        val cases = mapOf(
            "不可见" to Store().apply { rows = listOf(LocalCalendarRow(info, true, false, false, true)) },
            "未同步实例" to Store().apply { rows = listOf(LocalCalendarRow(info, true, false, true, false)) },
            "已出现在可写列表" to Store().apply { calendars = listOf(LocalCalendarRow(info, true, false, true, false, owned = true)) },
        )
        for ((name, store) in cases) {
            assertEquals(name, listOf(info), LocalCalendarFallback().writable(store))
            assertEquals(name, listOf(1, 0), listOf(store.enables, store.inserts))
        }
    }

    @Test
    fun thirdPartyCalendarIsReturnedUntouchedEvenWhenOwnedRepairFails() = runBlocking {
        val external = info.copy(id = 99, accountName = "external")
        val owned = LocalCalendarRow(info, true, false, true, false, owned = true)
        for ((calendars, enables) in listOf(emptyList<LocalCalendarRow>() to 0, listOf(owned) to 1)) {
            val store = Store().apply {
                this.calendars = calendars + LocalCalendarRow(external, true, false, true, false)
                enableResult = false
            }
            assertEquals(listOf(external), LocalCalendarFallback().writable(store))
            assertEquals(listOf(enables, 0), listOf(store.enables, store.inserts))
        }
    }
}
