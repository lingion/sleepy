package com.lingion.sleepy.ui.screen.imports

import org.junit.Assert.assertEquals
import org.junit.Test

/** 国科大统一认证拒绝带应用包名请求头的请求,只有该站的 GET 要由应用代发。 */
class SepXrwRequestInterceptorTest {
    @Test
    fun onlyGetRequestsToTheSepHostAreProxied() {
        for ((host, method, expected) in listOf(
            Triple("sep.ucas.ac.cn", "GET", true),
            Triple("SEP.UCAS.AC.CN", "get", true),
            Triple("sep.ucas.ac.cn", "POST", false),
            Triple("xkgo.ucas.ac.cn", "GET", false),
            Triple(null, "GET", false),
            Triple("sep.ucas.ac.cn", null, false),
        )) assertEquals("$host $method", expected, SepXrwRequestInterceptor.shouldProxy(host, method))
    }

    @Test
    fun contentTypeIsSplitIntoMimeAndCharset() {
        for ((header, expected) in listOf(
            null to ("text/html" to null),
            "" to ("text/html" to null),
            "text/html" to ("text/html" to null),
            "application/json;charset=UTF-8" to ("application/json" to "utf-8"),
            "text/html;charset=\"utf-8\"" to ("text/html" to "utf-8"),
            "text/html; foo=bar; charset=UTF-8" to ("text/html" to "utf-8"),
        )) assertEquals("$header", expected, SepXrwRequestInterceptor.contentTypeParts(header))
    }

    @Test
    fun redirectsResolveAgainstTheCurrentPage() {
        for ((location, expected) in listOf(
            "https://sep.ucas.ac.cn/?loginFrom=/appStore" to "https://sep.ucas.ac.cn/?loginFrom=/appStore",
            "//sep.ucas.ac.cn/x" to "http://sep.ucas.ac.cn/x",
            "/include/jump?to=x" to "http://sep.ucas.ac.cn/include/jump?to=x",
            "c/d" to "http://sep.ucas.ac.cn/a/c/d",
            "  " to "http://sep.ucas.ac.cn/a/b",
        )) assertEquals(location, expected, SepXrwRequestInterceptor.resolveRedirect("http://sep.ucas.ac.cn/a/b", location))
    }
}
