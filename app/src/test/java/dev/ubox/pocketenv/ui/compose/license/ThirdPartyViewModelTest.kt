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
package dev.ubox.pocketenv.ui.compose.license

import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import dev.ubox.pocketenv.ui.LicenseSection
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 许可列表 ViewModel：从许可数据源读取清单并以 StateFlow 暴露。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ThirdPartyViewModelTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    /** assets 不可读的 Context，用于覆盖解析失败分支。 */
    private class BrokenAssetsContext(
        base: Context,
    ) : ContextWrapper(base) {
        override fun getAssets(): AssetManager = throw IllegalStateException("assets 不可用")
    }

    @Test
    fun 构造时加载许可清单() {
        val viewModel = ThirdPartyViewModel(LicenseSection(context))

        val state = viewModel.uiState.value
        assertNull(state.loadError)
        assertTrue(state.components.isNotEmpty())
        assertTrue(state.components[0].name.isNotEmpty())
    }

    @Test
    fun 清单解析失败时状态携带错误() {
        val viewModel = ThirdPartyViewModel(LicenseSection(BrokenAssetsContext(context)))

        val state = viewModel.uiState.value
        assertTrue(state.components.isEmpty())
        assertNotNull(state.loadError)
    }
}
