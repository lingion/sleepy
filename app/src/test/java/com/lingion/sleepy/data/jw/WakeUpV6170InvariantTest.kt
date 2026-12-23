package com.lingion.sleepy.data.jw

import com.lingion.sleepy.data.parser.ScheduleParser
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WakeUp 分享口令协议 v6.1.70 的 Kotlin 移植与拾光 `schools/resources/GLOBAL_TOOLS/wake_up.js` 逐字节一致。
 * vectors.json 由直接执行该 JS 生成（固定随机字节，Date.now 固定为 1730000000000）；致谢见 LicenseScreen。
 */
class WakeUpV6170InvariantTest {
    private val vectors = Json.parseToJsonElement(checkNotNull(javaClass.getResource("/jw/wakeup/vectors.json")).readText()).jsonObject
    private val JsonElement.text get() = jsonPrimitive.content
    private fun arr(key: String) = vectors.getValue(key).jsonArray
    private fun obj(key: String) = vectors.getValue(key).jsonObject
    private fun JsonObject.text(key: String) = getValue(key).text
    private val token = vectors.text("token10")
    private val shareData = vectors.text("shareData")
    private val device get() = WakeUpShareProtocol.createDevice()
    private fun parts() = WakeUpShareProtocol.parseRawScheduleData(shareData)

    @Test fun `协议常量与口令正则和 JS 逐字符相同`() {
        val c = WakeUpShareProtocol.V6170
        val actual = mapOf("host" to c.host, "antispamPath" to c.antispamPath, "sharePath" to c.sharePath, "packageName" to c.packageName,
            "versionName" to c.versionName, "versionCode" to c.versionCode.toString(), "channel" to c.channel, "publicToken" to c.publicToken,
            "signatureMd5" to c.signatureMd5, "magic" to c.magic, "signAKey" to c.signAKey, "keySalt" to c.keySalt)
        assertEquals(actual.mapValues { (key, _) -> obj("constants").text(key) }, actual)
        // wake_up.js 第 48、62、65、68 行的正则字面量；引号三成员为直角引号、弯引号、ASCII 双引号。
        fun pattern(name: String) = (WakeUpShareProtocol.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(WakeUpShareProtocol) as Regex).pattern
        assertEquals("^[A-Za-z0-9_-]{8,200}$", WakeUpShareProtocol.KEY_PATTERN.pattern)
        assertEquals("分享口令(?:为)?\\s*[「“\"]?\\s*([A-Za-z0-9_-]{1,200})\\s*[」”\"]?", pattern("LABELLED_PATTERN"))
        assertEquals("[「“\"]\\s*([A-Za-z0-9_-]{8,200})\\s*[」”\"]", pattern("QUOTED_PATTERN"))
        assertEquals("[A-Za-z0-9_-]{8,200}", pattern("BARE_PATTERN"))
    }

    @Test fun `摘要、编码与加密原语和 JS 黄金向量一致`() {
        for ((key, function) in listOf<Pair<String, (String) -> String>>("md5Hex" to WakeUpV6170Crypto::md5Hex, "md5Upper" to WakeUpV6170Crypto::md5Upper, "formEncode" to WakeUpV6170Crypto::androidQuote))
            for (pair in arr(key)) assertEquals("$key $pair", pair.jsonArray[1].text, function(pair.jsonArray[0].text))
        for (case in arr("rc4Cases")) {
            val (data, key, expected) = case.jsonArray.map { it.text }
            assertEquals("rc4 $case", expected, WakeUpV6170Crypto.bytesToBase64(WakeUpV6170Crypto.rc4(data, key)))
        }
        for (case in arr("des").map { it.jsonObject }) {
            val cipher = WakeUpV6170Crypto.desEncrypt(case.text("plain"), case.text("key"))
            assertEquals("des $case", case.text("cipherHex"), cipher.toHexLowerString())
            assertEquals("des 解密 $case", case.text("plain"), WakeUpV6170Crypto.bytesToUtf8(WakeUpV6170Crypto.desDecrypt(cipher, case.text("key"))))
        }
        val hex = obj("nativeHex").text("hex")
        assertEquals(hex, WakeUpV6170Crypto.nativeHexEncode(ByteArray(33) { (it * 53 + 7).toByte() }))
        for (text in listOf(hex, hex + "0")) assertEquals("末尾不足四位的残组丢弃", obj("nativeHex").text("roundtrip"), WakeUpV6170Crypto.nativeHexDecode(text).toHexLowerString())
    }

    @Test fun `设备标识、签名与请求体和 JS 逐字节一致`() {
        val ids = obj("deviceWithIds")
        assertEquals(ids.text("cuid") to ids.text("adid"), device.cuid to device.adid)
        assertEquals(obj("signA").text("signA") to obj("signA").text("rand10"), WakeUpShareProtocol.makeSignA(device.cuid, obj("signA").text("rand10")))
        val signB = obj("signB")
        assertEquals(signB.text("token"), WakeUpShareProtocol.tokenFromSignB(signB.text("cipherNativeHex"), vectors.text("fixRand10")))
        assertThrows("随机串不符必须拒绝", Exception::class.java) { WakeUpShareProtocol.tokenFromSignB(signB.text("cipherNativeHex"), "ABCDEFGHIX") }
        assertEquals(obj("rc4Key").text("key"), WakeUpShareProtocol.getRc4Key(obj("rc4Key").text("token")))
        assertEquals(vectors.text("sign"), WakeUpShareProtocol.getSign(WakeUpV6170Crypto.bytesToBase64("a=1b=2".toByteArray()), token))
        val common = WakeUpShareProtocol.makeCommonParams(device)
        assertEquals("公共参数的顺序与取值", arr("commonParams").map { it.jsonArray[0].text to it.jsonArray[1].text }, common)
        val expected = obj("buildShareRequest")
        val request = WakeUpShareProtocol.buildShareRequest(expected.text("code"), token, device, common, vectors.getValue("nowMs").jsonPrimitive.long)
        assertEquals(expected.text("rc4Key") to expected.text("body"), request.rc4Key to request.body)
        assertEquals("data=SIGN+A%C2%B1&k1=v+1&k2=k&", WakeUpShareProtocol.antispamBody("SIGN A±", listOf("k1" to "v 1", "k2" to "k")))
    }

    @Test fun `口令提取与校验和 JS 判定一致，普通课表文本不当作口令`() {
        for (row in arr("extractKey")) {
            val (text, key, verdict) = row.jsonArray.map { it.text }
            assertEquals("提取 $text", key, WakeUpShareProtocol.extractKeyFromText(text))
            assertEquals("校验 $text", verdict.takeIf { it != "true" }, WakeUpShareProtocol.validateKey(text))
        }
        for (blank in listOf(null, "   ")) assertEquals("输入不能为空！", WakeUpShareProtocol.validateKey(blank))
        assertEquals("", WakeUpShareProtocol.extractKeyFromText(null))
        for (text in listOf("ZX9kQ3r7Lp", "【来自WakeUp课程表】分享口令为「Zx9kQ3r7LpTt」 快去查看吧")) assertTrue(text, WakeUpShareClient.looksLikeShareCode(text))
        for (text in listOf("""{"courses":[],"tableInfo":{}}""", "BEGIN:VCALENDAR\nBEGIN:VEVENT\nEND:VEVENT\nEND:VCALENDAR", "<table><tr><td>高数</td></tr></table>", "", "短"))
            assertFalse(text, WakeUpShareClient.looksLikeShareCode(text))
    }

    @Test fun `响应解包接受两种嵌套，缺数据、解密失败与段数不足给出原文提示`() {
        assertEquals(arr("extractSignB").map { it.text }, listOf("""{"data":{"data":"STR"}}""", """{"data":"STR2"}""", """{"result":{"data":"STR3"}}""", "null", """{"data":5}""")
            .map { WakeUpShareProtocol.extractSignB(Json.parseToJsonElement(it)) })
        val rc4Key = WakeUpShareProtocol.getRc4Key(token)
        fun decode(source: String) = WakeUpShareProtocol.decodeSharePayload(Json.parseToJsonElement(source), rc4Key)
        val encrypted = WakeUpV6170Crypto.bytesToBase64(WakeUpV6170Crypto.rc4(buildJsonObject { put("shareData", JsonPrimitive(shareData)) }.toString(), rc4Key))
        for (source in listOf("""{"code":0,"data":"$encrypted"}""", """{"code":0,"data":{"data":"$encrypted"}}""")) assertEquals(shareData, decode(source))
        for ((message, action) in listOf<Pair<String, () -> Unit>>(
            "WakeUP 课表响应未包含加密数据。" to { decode("""{"code":1}""") }, "WakeUP 课表响应解密失败。" to { decode("""{"data":"not-base64!!"}""") },
            "数据格式不完整，预期至少包含 5 个部分。" to { WakeUpShareProtocol.parseRawScheduleData("{\"a\":1}\n{}") },
        )) assertEquals(message, assertThrows(message, Exception::class.java) { action() }.message)
    }

    @Test fun `五段数据的课程、作息、节次与日期换算和 JS 一致`() {
        val golden = obj("shareDataPartsParsed")
        val nodes = WakeUpShareProtocol.normalizeNodes(parts().uiConfig)
        assertEquals(setOf(1, 2, 3, 4, 5), nodes)
        assertEquals(golden.getValue("timeSlots").jsonArray.map { it.jsonObject }.map { Triple(it.text("number").toInt(), it.text("startTime"), it.text("endTime")) },
            WakeUpShareProtocol.convertTimeSlots(parts().timeSlotsRaw, nodes))
        for ((config, expected) in listOf("""{"nodes":3}""" to setOf(1, 2, 3), """{"nodes":0}""" to emptySet(), "{}" to emptySet()))
            assertEquals(config, expected, WakeUpShareProtocol.normalizeNodes(Json.parseToJsonElement(config).jsonObject))
        assertEquals(golden.getValue("courses").jsonArray.map { it.toString() }, WakeUpShareProtocol.convertToCourseJsonModel(parts()).map { it.toString() })
        for (row in arr("dateConvertSamples")) {
            val (input, expected) = row.jsonArray.map { if (it is JsonNull) null else it.text }
            assertEquals("日期 $input", expected, WakeUpShareProtocol.convertToSemesterStartDate(input))
        }
        val shape = obj("courseConfigShape")
        assertEquals(listOf("semesterTotalWeeks", "defaultClassDuration", "defaultBreakDuration").map { shape.getValue(it).jsonPrimitive.int },
            parts().run { listOf(uiConfig.getValue("maxWeek"), baseConfig.getValue("courseLen"), baseConfig.getValue("theBreakLen")).map { it.jsonPrimitive.int } })
    }

    @Test fun `离线全链交给课表解析器后字段完整，开学日无效时省略`() {
        val result = ScheduleParser.parse(WakeUpShareClient.buildScheduleJson(parts()), 42L).getOrThrow()
        assertEquals(listOf("WakeUP 分享课表", "2025-09-01", 5, 3), result.run { listOf(tableName, startDate, nodesPerDay, courses.size) })
        assertEquals(listOf("高等数学", "张老师", "A101", 1, 1, 2, 1, 8, 42L), result.courses[0].run { listOf(courseName, teacher, room, day, startNode, step, startWeek, endWeek, tableId) })
        assertEquals(listOf("大学英语", 2, 2), result.courses[1].run { listOf(courseName, startWeek, type) })
        for (clock in listOf("08:00", "14:55")) assertTrue(clock, clock in result.timeJson)
        val badDate = WakeUpShareProtocol.parseRawScheduleData(shareData.replace("\"startDate\":\"2025/9/1\"", "\"startDate\":\"2025/13/45\""))
        assertFalse("startDate" in Json.parseToJsonElement(WakeUpShareClient.buildScheduleJson(badDate)).jsonObject)
    }
}
