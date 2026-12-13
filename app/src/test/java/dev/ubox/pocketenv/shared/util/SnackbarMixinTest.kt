/*
 * Copyright (c) 2026 gzu-liyujiang (1032694760@qq.com)
 * PocketEnv is licensed under Mulan PSL v2.
 * You can use this software according to the terms and conditions of the Mulan
 * PSL v2.
 * You may obtain a copy of Mulan PSL v2 at:
 *          http://license.coscl.org.cn/MulanPSL2
 * THIS SOFTWARE IS PROVIDED ON AN "AS IS" BASIS, WITHOUT WARRANTIES OF ANY
 * KIND, EITHER EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO
 * NON-INFRINGEMENT, MERCHANTABILITY OR FIT FOR A PARTICULAR PURPOSE.
 * See the Mulan PSL v2 for more details.
 */
package dev.ubox.pocketenv.shared.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** SnackbarMixin 投递：普通与带确认按钮两种形态。 */
class SnackbarMixinTest {
    @Test
    fun `普通投递不携带确认按钮`() {
        val mixin = SnackbarMixin()
        mixin.show("提示", false)

        val snack = mixin.lastSnack()!!
        assertEquals("提示", snack.message)
        assertNull(snack.actionLabel)
        assertNull(snack.onAction)
    }

    @Test
    fun `带确认按钮投递保留标签且确认后执行动作`() {
        val mixin = SnackbarMixin()
        var ran = false
        mixin.show("确认清屏 Ctrl+L？", false, "确认") { ran = true }

        val snack = mixin.lastSnack()!!
        assertEquals("确认清屏 Ctrl+L？", snack.message)
        assertEquals("确认", snack.actionLabel)

        snack.onAction!!.run()
        assertTrue(ran)
    }
}
