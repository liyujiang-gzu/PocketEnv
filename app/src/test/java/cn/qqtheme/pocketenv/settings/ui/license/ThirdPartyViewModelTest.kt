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
package cn.qqtheme.pocketenv.settings.ui.license

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 许可列表 ViewModel：把数据源结果映射为 StateFlow 中的不可变状态。 */
class ThirdPartyViewModelTest {
    private class FakeSource(
        private val components: List<LicenseComponent> = emptyList(),
        private val error: String? = null,
    ) : LicenseSource {
        override fun components(): List<LicenseComponent> = components

        override fun loadError(): String? = error
    }

    private val sample =
        listOf(
            LicenseComponent("Retrofit", "2.11.0", "Apache-2.0", null, null),
            LicenseComponent("proot", null, "GPL-2.0", "https://proot.me", "licenses/proot-COPYING.txt"),
        )

    @Test
    fun 构造时加载许可清单() {
        val viewModel = ThirdPartyViewModel(FakeSource(components = sample))

        val state = viewModel.uiState.value
        assertNull(state.loadError)
        assertEquals(sample, state.components)
    }

    @Test
    fun 清单解析失败时状态携带错误() {
        val viewModel = ThirdPartyViewModel(FakeSource(error = "清单损坏"))

        val state = viewModel.uiState.value
        assertTrue(state.components.isEmpty())
        assertEquals("清单损坏", state.loadError)
    }
}
