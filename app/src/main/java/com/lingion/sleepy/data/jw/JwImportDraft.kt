package com.lingion.sleepy.data.jw

import org.json.JSONArray
import org.json.JSONObject

/**
 * The resumable part of the JW import confirmation flow.
 *
 * This is deliberately independent of Room, Compose, and Android lifecycle state so a
 * future screen or persistence adapter can consume it without changing the import model.
 */
data class JwImportDraftSnapshot(
    val school: JwSchoolInfo,
    val courses: List<JwCourse>,
    val periods: List<JwImportDraftPeriod>,
    val termStartDate: String = "",
    val tableName: String = "",
    /** Serialized SmartPeriodConfig; kept opaque to avoid coupling this contract to UI/entity classes. */
    val smartConfigJson: String = "",
    val phase: JwImportDraftPhase = JwImportDraftPhase.CONFIGURE_CONFIRM,
    /** Explicit semester length, including weeks without courses; zero means unknown. */
    val termWeekCount: Int = 0,
    /** Original calendar used to turn single-date SHSMU lessons into course weeks. */
    val datedCourseOrigin: String = "",
    val importSourceJson: String = "",
    /** May be set before any courses have been captured; revalidate against the current manifest. */
    val selectedSgAdapterId: String = "",
    /** Raw editable semester text; null means a legacy draft without editor state. */
    val termWeekText: String? = null,
    /** Optional source-provided date-aware timetable combination. */
    val comboScheduleJson: String = "",
    /** Existing timetable the courses were meant for; zero means a new timetable. */
    val targetTableId: Long = 0L,
) {
    /** Reopening a login draft never skips the school admission confirmation. */
    val requiresSchoolConfirmation: Boolean get() = phase == JwImportDraftPhase.WEBVIEW_LOGIN &&
        (!school.canImport || school.isUnverified)
}

data class JwImportDraftPeriod(
    val node: Int,
    val start: String,
    val end: String,
)

enum class JwImportDraftPhase {
    WEBVIEW_LOGIN,
    CONFIGURE_CONFIRM,
}

/** Versioned JSON boundary for [JwImportDraftSnapshot]. */
object JwImportDraftCodec {
    const val SCHEMA_VERSION: Int = 1
    private const val SCHOOL_SOURCE_SCHEMA_VERSION: Int = 1

    fun toJson(snapshot: JwImportDraftSnapshot): String = JSONObject().apply {
        put("schemaVersion", SCHEMA_VERSION)
        put("phase", snapshot.phase.name)
        put("school", schoolToJson(snapshot.school))
        put("courses", JSONArray().apply {
            snapshot.courses.forEach { put(courseToJson(it)) }
        })
        put("periods", JSONArray().apply {
            snapshot.periods.forEach { put(periodToJson(it)) }
        })
        put("termStartDate", snapshot.termStartDate)
        put("termWeekCount", snapshot.termWeekCount)
        snapshot.termWeekText?.let { put("termWeekText", it) }
        put("datedCourseOrigin", snapshot.datedCourseOrigin)
        put("tableName", snapshot.tableName)
        put("smartConfigJson", snapshot.smartConfigJson)
        put("importSourceJson", snapshot.importSourceJson)
        put("selectedSgAdapterId", snapshot.selectedSgAdapterId)
        put("comboScheduleJson", snapshot.comboScheduleJson)
        if (snapshot.targetTableId > 0L) put("targetTableId", snapshot.targetTableId)
    }.toString()

    /** Points a stored draft at the new id of its timetable; a timetable without one becomes a new import. */
    fun remapTargetTable(json: String, tableIds: Map<Long, Long>): String = runCatching {
        val root = JSONObject(json)
        val target = root.optLong("targetTableId", 0L)
        if (target <= 0L) return json
        val mapped = tableIds[target]
        if (mapped != null) root.put("targetTableId", mapped) else root.remove("targetTableId")
        root.toString()
    }.getOrDefault(json)

    /** Returns null for an unsupported schema or any invalid/incomplete external payload. */
    fun fromJson(json: String): JwImportDraftSnapshot? = runCatching {
        val root = JSONObject(json)
        if (root.optInt("schemaVersion", -1) != SCHEMA_VERSION) return null

        val phase = when (root.optString("phase", JwImportDraftPhase.CONFIGURE_CONFIRM.name)) {
            JwImportDraftPhase.WEBVIEW_LOGIN.name -> JwImportDraftPhase.WEBVIEW_LOGIN
            JwImportDraftPhase.CONFIGURE_CONFIRM.name -> JwImportDraftPhase.CONFIGURE_CONFIRM
            else -> return null
        }
        val school = schoolFromJson(root.optJSONObject("school") ?: return null) ?: return null
        val coursesJson = root.optJSONArray("courses") ?: return null
        val periodsJson = root.optJSONArray("periods") ?: return null
        val courses = buildList {
            for (index in 0 until coursesJson.length()) {
                add(courseFromJson(coursesJson.optJSONObject(index) ?: return null) ?: return null)
            }
        }
        val periods = buildList {
            for (index in 0 until periodsJson.length()) {
                add(periodFromJson(periodsJson.optJSONObject(index) ?: return null) ?: return null)
            }
        }

        val termWeekCount = if (!root.has("termWeekCount")) 0 else {
            root.opt("termWeekCount")?.toString()?.toIntOrNull()?.takeIf { it in 0..366 } ?: return null
        }
        JwImportDraftSnapshot(
            school = school,
            courses = courses,
            periods = periods,
            termStartDate = root.optString("termStartDate", ""),
            tableName = root.optString("tableName", ""),
            smartConfigJson = root.optString("smartConfigJson", ""),
            phase = phase,
            termWeekCount = termWeekCount,
            termWeekText = if (root.has("termWeekText")) {
                root.opt("termWeekText") as? String ?: return null
            } else null,
            datedCourseOrigin = root.optString("datedCourseOrigin", "").also { origin ->
                if (origin.isNotEmpty() && JwShsmuCaptureCalendar.monday(origin)?.toString() != origin) return null
            },
            importSourceJson = root.optString("importSourceJson", "").also {
                if (it.isNotEmpty() && JwSgSourceMetadata.read(it) == null) return null
            },
            selectedSgAdapterId = root.optString("selectedSgAdapterId", ""),
            comboScheduleJson = root.optString("comboScheduleJson", ""),
            targetTableId = root.optLong("targetTableId", 0L).coerceAtLeast(0L),
        )
    }.getOrNull()

    /** Stable snapshot of the exact school entry used to create a timetable. */
    fun toSchoolSourceJson(school: JwSchoolInfo): String = JSONObject().apply {
        put("schemaVersion", SCHOOL_SOURCE_SCHEMA_VERSION)
        put("sourceType", "jw")
        put("school", schoolToJson(school))
    }.toString()

    /** Resolve a database source only when the timetable was verified by the in-app JW import flow. */
    fun schoolFromSourceJson(
        json: String,
        catalog: List<JwSchoolInfo>,
        sourceVerified: Boolean,
    ): JwSchoolInfo? {
        if (!sourceVerified) return null
        val snapshot = parseSchoolSourceJson(json) ?: return null
        val matches = if (snapshot.catalogId.isNotBlank()) {
            catalog.filter { it.catalogId == snapshot.catalogId }
        } else {
            catalog.filter {
                it.sortKey == snapshot.sortKey &&
                    it.name == snapshot.name &&
                    it.url == snapshot.url &&
                    it.type == snapshot.type
            }
        }
        val catalogMatch = matches.singleOrNull()?.takeIf { school ->
            school.canImport && snapshot.sortKey == school.sortKey &&
                snapshot.name == school.name && snapshot.type == school.type
        }
        if (catalogMatch != null || matches.isNotEmpty()) return catalogMatch
        if (snapshot.catalogId.isNotBlank() || snapshot.sortKey.isNotBlank()) return null

        // A confirmed in-app import may use a school outside the bundled directory. Keep its
        // exact URL for the next update. Backup and schedule-file imports never set sourceVerified.
        return snapshot.takeIf { it.canImport && it.isSupported }
    }

    /** Invalid, unsupported, or non-JW payloads cannot resolve to a directory entry. */
    private fun parseSchoolSourceJson(json: String): JwSchoolInfo? = runCatching {
        val root = JSONObject(json)
        if (root.optInt("schemaVersion", -1) != SCHOOL_SOURCE_SCHEMA_VERSION ||
            root.optString("sourceType") != "jw"
        ) return null
        schoolFromJson(root.optJSONObject("school") ?: return null)
            ?.takeIf { it.canImport }
    }.getOrNull()

    private fun schoolToJson(school: JwSchoolInfo): JSONObject = JSONObject().apply {
        put("sortKey", school.sortKey)
        put("name", school.name)
        put("url", school.url)
        put("type", school.type ?: JSONObject.NULL)
        put("status", school.status)
        put("aliases", JSONArray().apply { school.aliases.forEach(::put) })
        put("sortKeyFull", school.sortKeyFull)
        put("enableFetch", school.enableFetch)
        put("catalogId", school.catalogId)
    }

    private fun schoolFromJson(json: JSONObject): JwSchoolInfo? {
        val sortKey = json.optString("sortKey", "")
        val name = json.optString("name", "")
        if (name.isBlank()) return null
        val aliasesJson = json.optJSONArray("aliases")
        val aliases = if (aliasesJson == null) {
            emptyList()
        } else {
            buildList {
                for (index in 0 until aliasesJson.length()) {
                    val alias = aliasesJson.optString(index, "")
                    if (alias.isBlank()) return null
                    add(alias)
                }
            }
        }
        val catalogId = json.optString("catalogId", "")
        if (sortKey.isBlank() && catalogId.isNotBlank()) return null
        return JwSchoolInfo(
            sortKey = sortKey,
            name = name,
            url = json.optString("url", ""),
            type = if (json.isNull("type")) null else json.optString("type", "").ifBlank { null },
            status = JwSchoolInfo.normalizeStatus(json.optString("status", "")),
            aliases = aliases,
            sortKeyFull = json.optString("sortKeyFull", ""),
            enableFetch = json.optBoolean("enableFetch", false),
            catalogId = catalogId,
        )
    }

    private fun courseToJson(course: JwCourse): JSONObject = JSONObject().apply {
        put("name", course.name)
        put("room", course.room)
        put("teacher", course.teacher)
        put("day", course.day)
        put("startNode", course.startNode)
        put("endNode", course.endNode)
        put("startWeek", course.startWeek)
        put("endWeek", course.endWeek)
        put("type", course.type)
        put("startTime", course.startTime)
        put("endTime", course.endTime)
        put("credit", course.credit)
        put("note", course.note)
    }

    private fun courseFromJson(json: JSONObject): JwCourse? {
        val course = JwCourse(
            name = json.optString("name", ""),
            room = json.optString("room", ""),
            teacher = json.optString("teacher", ""),
            day = json.optInt("day", 0),
            startNode = json.optInt("startNode", 0),
            endNode = json.optInt("endNode", 0),
            startWeek = json.optInt("startWeek", 0),
            endWeek = json.optInt("endWeek", 0),
            type = json.optInt("type", 0),
            startTime = json.optString("startTime", ""),
            endTime = json.optString("endTime", ""),
            credit = json.optDouble("credit", 0.0).toFloat(),
            note = json.optString("note", ""),
        )
        return course.takeIf {
            it.name.isNotBlank() && it.day in 1..7 &&
                it.startNode >= 1 && it.endNode >= it.startNode &&
                it.startWeek >= 1 && it.endWeek >= it.startWeek &&
                it.type in 0..2 && it.credit.isFinite() &&
                ((it.startTime.isEmpty() && it.endTime.isEmpty()) ||
                    JwCourse.isValidTimeRange(it.startTime, it.endTime))
        }
    }

    private fun periodToJson(period: JwImportDraftPeriod): JSONObject = JSONObject().apply {
        put("node", period.node)
        put("start", period.start)
        put("end", period.end)
    }

    private fun periodFromJson(json: JSONObject): JwImportDraftPeriod? {
        val period = JwImportDraftPeriod(
            node = json.optInt("node", 0),
            start = json.optString("start", ""),
            end = json.optString("end", ""),
        )
        // Unfinished or reversed clocks are editor input; the confirmation page validates them before writing.
        return period.takeIf { it.node >= 1 }
    }
}
