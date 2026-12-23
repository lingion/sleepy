package com.lingion.sleepy.util

import org.junit.Assert.assertEquals
import org.junit.Test

class UpdateInfoParseTest {
    private fun release(vararg assets: Pair<String, String>, body: String = "修复") =
        """{"tag_name":"v1.0.58","body":"$body","assets":[${
            assets.joinToString(",") { (name, url) -> """{"name":"$name","browser_download_url":"$url"}""" }
        }]}"""

    @Test
    fun release_isUpdateWhenNewerOrForced() {
        val json = release("app-arm64-v8a-release.apk" to "https://example.com/a.apk")
        assertEquals(
            UpdateInfo("1.0.58", "修复", "https://example.com/a.apk", true),
            parseReleaseJson(json, "1.0.57", "arm64-v8a"),
        )
        assertEquals(false, parseReleaseJson(json, "1.0.58", "arm64-v8a").isUpdateAvailable)
        assertEquals("线上更旧时不能提示降级", false, parseReleaseJson(json, "1.0.59", "arm64-v8a").isUpdateAvailable)
        val forced = release(body = "SLEEPY_FORCE_UPDATE=true")
        assertEquals(true, parseReleaseJson(forced, "1.0.58", "arm64-v8a").isUpdateAvailable)
        assertEquals(
            "没有资产列表时仍能判断版本",
            UpdateInfo("1.0.58", "x", "", true),
            parseReleaseJson("""{"tag_name":"v1.0.58","body":"x"}""", "1.0.57", "arm64-v8a"),
        )
    }

    /** 1.0.58 改过一次文件名，老客户端认不出，下载地址变空。两种命名都要认，同时存在时旧名优先。 */
    @Test
    fun asset_isPickedByAbiUnderEitherNaming() {
        val renamed = arrayOf(
            "Sleepy-v1.0.58-arm64-v8a.apk" to "https://example.com/new-arm64.apk",
            "Sleepy-v1.0.58-x86_64.apk" to "https://example.com/new-x86.apk",
        )
        val legacy = "app-arm64-v8a-release.apk" to "https://example.com/legacy.apk"
        for ((name, json, abi, expected) in listOf(
            listOf("新命名", release(*renamed), "x86_64", "https://example.com/new-x86.apk"),
            listOf("旧名优先", release(legacy, *renamed), "arm64-v8a", "https://example.com/legacy.apk"),
            listOf("没有对应架构", release(*renamed), "armeabi-v7a", ""),
        )) {
            assertEquals(name, expected, parseReleaseJson(json, "1.0.57", abi).downloadUrl)
        }
    }

    /** 国内能连通接口但下载不动资产，因此下载走镜像，失败时再换回直连。 */
    @Test
    fun githubAsset_isMirroredAndCanFallBackToDirect() {
        val path = "/lingion/sleepy/releases/download/v1.0.58/app-arm64-v8a-release.apk"
        val json = release("app-arm64-v8a-release.apk" to "https://github.com$path")
        val mirror = parseReleaseJson(json, "1.0.57", "arm64-v8a").downloadUrl
        assertEquals("https://gh.qdp.qzz.io$path", mirror)
        assertEquals("https://github.com$path", toDirectGithubUrl(mirror))
        assertEquals("https://github.com$path", toDirectGithubUrl("https://github.com$path"))
        assertEquals("https://gh.qdp.qzz.io/other", toDirectGithubUrl("https://gh.qdp.qzz.io/other"))
    }

    @Test
    fun mirrorPage_convertsOnlyTheFirstReleaseBody() {
        val page = """
            <html><head><title>Release v1.0.39</title></head><body>
            <div data-pjax="true" class="markdown-body tmp-my-3"><h2>v1.0.39</h2>
            <p>Reported in <a class="issue-link" href="https://github.com/lingion/sleepy/issues/5">#5</a> &amp; fixed.</p>
            <h3>New</h3>
            <ul>
            <li><strong>Own week range</strong> for <em>each</em> slot.</li>
            <li><p>Uses <code>type</code></p></li>
            </ul>
            </div>
            <div class="markdown-body"><h2>comment</h2></div></body></html>
        """.trimIndent()
        assertEquals(
            listOf(
                "## v1.0.39",
                "Reported in [#5](https://github.com/lingion/sleepy/issues/5) & fixed.",
                "### New",
                "- **Own week range** for *each* slot.",
                "- Uses `type`",
            ),
            parseMirrorPage(page, "v1.0.39").lines().filter { it.isNotBlank() },
        )
        assertEquals("", parseMirrorPage("<html><body>404</body></html>", "v1.0.39"))
        assertEquals("正文未闭合", "", parseMirrorPage("""<div class="markdown-body"><p>x""", "v1.0.39"))
    }
}
