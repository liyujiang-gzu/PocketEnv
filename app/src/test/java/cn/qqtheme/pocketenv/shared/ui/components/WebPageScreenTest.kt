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
package cn.qqtheme.pocketenv.shared.ui.components

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 内置浏览器外壳：导航按钮接线、菜单三项与复制 URL 的副作用。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class WebPageScreenTest {
    @get:Rule val compose = createComposeRule()

    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun 浏览器模式前进按钮禁用且菜单三项可点() {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                WebPageScreen(
                    title = "示例",
                    initialUrl = "https://example.com/",
                    onBack = {},
                )
            }
        }

        // 新打开的页面不能前进
        compose.onNodeWithTag(TestTags.WEB_FORWARD).assertIsNotEnabled()

        compose.onNodeWithTag(TestTags.WEB_MENU).performClick()
        compose.onNodeWithText(context.getString(R.string.web_reload)).assertExists()
        compose.onNodeWithText(context.getString(R.string.web_open_external)).assertExists()
        compose.onNodeWithText(context.getString(R.string.web_copy_url)).performClick()

        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        assertEquals(
            "复制 URL 应写入当前地址",
            "https://example.com/",
            clipboard.primaryClip
                ?.getItemAt(0)
                ?.text
                ?.toString(),
        )
    }

    @Test
    fun 文档模式不显示浏览器导航() {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                WebPageScreen(
                    title = "隐私政策",
                    initialUrl = "file:///android_asset/privacy.html",
                    onBack = {},
                )
            }
        }

        compose.onNodeWithTag(TestTags.WEB_FORWARD).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.WEB_MENU).assertDoesNotExist()
    }
}
