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
package cn.qqtheme.pocketenv.shared.state

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Pro 守卫回归：OSS 默认拦截、Pro 实现可注入、授权态枚举稳定。
 *
 * <p>契约（长期行为，非本次改动视角）：开源仓不提供激活码实现，默认 [Pro.impl] 为
 * [OSSProFeature]（[Pro.isActivated] 恒为 false）；闭源 Pro 模块注入真实现后守卫随
 * [Pro.impl] 切换。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProFeatureTest {
    @Before
    fun setUp() {
        Pro.impl = OSSProFeature
    }

    @After
    fun tearDown() {
        Pro.impl = OSSProFeature
    }

    @Test
    fun `开源默认实现拦截全部Pro能力`() {
        Pro.impl = OSSProFeature
        assertFalse(Pro.isActivated())
    }

    @Test
    fun `Pro实现可注入并切换守卫`() {
        Pro.impl = ProFeature { true }
        assertTrue(Pro.isActivated())
    }

    @Test
    fun `授权态包含开源与专业两种`() {
        assertEquals(listOf(LicenseState.OSS, LicenseState.PRO_ACTIVATED), LicenseState.values().toList())
    }
}
