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
package cn.qqtheme.pocketenv.shared.model

import org.junit.Assert.assertEquals
import org.junit.Test

/** Shell 参数转义单测：覆盖单引号、空格、换行与空串。 */
class ShellTest {
    @Test
    fun `包装普通值与含空格值`() {
        assertEquals("'web'", Shell.quote("web"))
        assertEquals("'a b'", Shell.quote("a b"))
        assertEquals("''", Shell.quote(""))
    }

    @Test
    fun `转义单引号`() {
        assertEquals("'it'\\''s'", Shell.quote("it's"))
    }

    @Test
    fun `保留换行与中文`() {
        assertEquals("'行\n二'", Shell.quote("行\n二"))
    }
}
