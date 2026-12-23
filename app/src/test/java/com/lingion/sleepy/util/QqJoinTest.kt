package com.lingion.sleepy.util

import org.junit.Assert.assertEquals
import org.junit.Test

/** QQ 加群拉起链路：群号放对字段才能拉起，字段名写错时 QQ 不报错也不跳转。 */
class QqJoinTest {
    @Test
    fun groupLinks_carryGroupNumberInTheExpectedField() {
        assertEquals(
            "mqqapi://card/show_pslcard?src_type=internal&version=1&card_type=group&uin=1063407652",
            QqJoin.groupCardUri("1063407652"),
        )
        assertEquals(
            "mqqapi://card/show_pslg?src_type=internal&version=1&groupuin=1063407652",
            QqJoin.groupCardUriAlt("1063407652"),
        )
        assertEquals(
            "https://qm.qq.com/cgi-bin/qm/qr?from=app&jump_from=webapi&href=1063407652",
            QqJoin.webFallbackUri("1063407652"),
        )
    }
}
