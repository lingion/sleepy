package com.lingion.sleepy.data.jw

object ClassicEamsWebVpn {
    /**
     * 桌面 UA 初值 (设计 §3.5): 判据 = type==classic_eams ∧ enableFetch ∧
     * hostOf(url)=="webvpn.nbcc.edu.cn" (门户 Q1 形态)。
     * Q2 直链 (jwgl.webvpn.nbcc.cn) 本身就是 PC 教务页, 无需桌面 UA 切换;
     * 其余 48 校 enableFetch 恒 false 或 host 不匹配 → false, 零影响。
     */
    fun initialDesktopUa(school: JwSchoolInfo): Boolean =
        school.type == JwProtocol.TYPE_CLASSIC_EAMS && school.enableFetch &&
            hostOf(school.url) == "webvpn.nbcc.edu.cn"

    private fun hostOf(url: String): String? = runCatching {
        val uri = java.net.URI(url)
        if (uri.scheme?.lowercase() in setOf("http", "https")) uri.host?.lowercase() else null
    }.getOrNull()
}

/** 便捷入口 (照 Eams5PathPrefix.kt 风格)。 */
fun initialDesktopUa(school: JwSchoolInfo): Boolean = ClassicEamsWebVpn.initialDesktopUa(school)
