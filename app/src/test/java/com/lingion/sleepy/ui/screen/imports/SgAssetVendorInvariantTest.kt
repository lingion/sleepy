package com.lingion.sleepy.ui.screen.imports

import com.lingion.sleepy.testutil.projectSourceFile
import com.lingion.sleepy.testutil.readProjectSource
import java.security.MessageDigest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 随应用打包的第三方适配脚本(shiguang_warehouse,MIT):网页桥接的方法与类型声明一致,
 * 清单与落盘脚本的校验值、来源、许可证一致,学校目录里走这条通路的学校都有脚本。
 */
class SgAssetVendorInvariantTest {

    private val bridgeSource: String = readProjectSource(
        "app/src/main/java/com/lingion/sleepy/ui/screen/imports/JwSgAssetBridge.kt"
    )

    private val dts: String = projectSourceFile("scripts/types/shiguang-bridge.d.ts").readText()

    private val manifestJson: JSONObject = JSONObject(
        projectSourceFile("app/src/main/assets/third_party/shiguang/manifest.json").readText()
    )

    /** 去注释后提取接口体内的方法名集合。 */
    private fun interfaceMethodNames(body: String): Set<String> {
        val noComments = body
            .replace(Regex("/\\*\\*?[\\s\\S]*?\\*/"), "")
            .replace(Regex("//[^\n]*"), "")
        return Regex("""^\s{4}([A-Za-z]\w*)\(""", RegexOption.MULTILINE)
            .findAll(noComments)
            .map { it.groupValues[1] }
            .toSet()
    }

    private fun dtsPromiseMethods(): Set<String> {
        val start = dts.indexOf("interface ShiguangBridgePromise {")
        val end = dts.indexOf("interface ShiguangBridge {")
        assertTrue("d.ts must declare ShiguangBridgePromise", start in 0 until end)
        return interfaceMethodNames(dts.substring(start, end))
    }

    private fun dtsSyncMethods(): Set<String> {
        val start = dts.indexOf("interface ShiguangBridge {")
        val end = dts.indexOf("declare global")
        assertTrue("d.ts must declare ShiguangBridge", start in 0 until end)
        return interfaceMethodNames(dts.substring(start, end))
    }

    /** shim 字符串里 promiseApi / syncApi 两个块的 `name: function(` 集合。 */
    private fun shimMethods(api: String): Set<String> {
        val start = bridgeSource.indexOf("var $api = {")
        assertTrue("shim must declare $api", start >= 0)
        val rest = bridgeSource.substring(start)
        val end = rest.indexOf("\n  };")
        assertTrue("shim $api block must close", end > 0)
        return Regex("""(\w+):\s*function\(""").findAll(rest.substring(0, end))
            .map { it.groupValues[1] }
            .toSet()
    }

    @Test
    fun shim_implements_exactly_the_declared_bridge_methods() {
        for ((api, count, declared) in listOf(Triple("promiseApi", 7, dtsPromiseMethods()), Triple("syncApi", 2, dtsSyncMethods()))) {
            assertEquals(api, count, declared.size)
            assertEquals(api, declared, shimMethods(api))
        }
    }

    @Test
    fun manifest_is_internally_consistent_with_vendored_files() {
        assertEquals("sleepy-sg-asset-manifest-v1", manifestJson.getString("schema"))
        val source = manifestJson.getJSONObject("source")
        assertEquals("shiguang_warehouse", source.getString("repo").substringAfterLast('/'))
        assertEquals("MIT", source.getString("license"))
        val scripts = manifestJson.getJSONArray("scripts")
        val schools = manifestJson.getJSONArray("schools")
        val jsDir = projectSourceFile("app/src/main/assets/third_party/shiguang/js")
        assertEquals(
            "落盘 .js 文件数必须等于 manifest scripts 数",
            scripts.length(),
            jsDir.walkTopDown().count { it.isFile && it.name.endsWith(".js") }
        )
        val scriptPaths = (0 until scripts.length())
            .associateBy({ scripts.getJSONObject(it).getString("path") }, { scripts.getJSONObject(it) })
        for (i in 0 until schools.length()) {
            val adapters = schools.getJSONObject(i).getJSONArray("adapters")
            assertTrue("每校至少一个适配器", adapters.length() > 0)
            for (j in 0 until adapters.length()) {
                val a = adapters.getJSONObject(j)
                // 适配器 jsPath 带 assets 内完整前缀, scripts.path 相对 manifest 目录
                val rel = a.getString("jsPath").removePrefix("third_party/shiguang/")
                assertTrue("jsPath 必须在 scripts 清单: ${a.getString("jsPath")}", scriptPaths.containsKey(rel))
                val file = projectSourceFile("app/src/main/assets/third_party/shiguang/$rel")
                assertEquals(
                    "asset 内容漂移 (按 LF 校验): $rel",
                    scriptPaths.getValue(rel).getString("sha256"),
                    lfSha256(file.readText(Charsets.UTF_8))
                )
                assertTrue("适配器必须声明 importUrl", a.getString("importUrl").isNotBlank())
            }
        }
    }

    private fun lfSha256(text: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(text.replace("\r\n", "\n").replace('\r', '\n').toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    @Test
    fun every_catalog_sg_asset_entry_has_a_manifest_adapter() {
        val schoolsJson = JSONArray(
            projectSourceFile("app/src/main/assets/schools.json").readText()
        )
        val manifestSchools = manifestJson.getJSONArray("schools")
        val matchKeys = (0 until manifestSchools.length())
            .map { manifestSchools.getJSONObject(it).getString("matchKey") }
            .toSet()
        val orphans = (0 until schoolsJson.length())
            .map { schoolsJson.getJSONObject(it) }
            .filter { it.optString("type") == "sg_asset" }
            .map { it.getString("name").trim() }
            .filter { JwSgAssetNfk(it) !in matchKeys }
        assertEquals("目录 sg_asset 条目缺 manifest 适配器: $orphans", 0, orphans.size)
    }

    /** 与 JwSgAssetBridge.nfk / vendor 脚本同口径的 NFKC 归一 (测试侧独立实现, 防实现侧改坏)。 */
    private fun JwSgAssetNfk(name: String): String =
        java.text.Normalizer.normalize(name.trim(), java.text.Normalizer.Form.NFKC)
}
