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
package dev.ubox.pocketenv.ui.compose.settings

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.ubox.pocketenv.R
import dev.ubox.pocketenv.activity.SettingsActivity
import dev.ubox.pocketenv.ui.compose.components.TestTags
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** 真机验证设置页 Compose 渲染与 Navigation 3 二级页导航。 */
@RunWith(AndroidJUnit4::class)
class SettingsComposeInstrumentedTest {
    @get:Rule val compose = createAndroidComposeRule<SettingsActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun 设置页展示系统分区与关键入口() {
        compose.onNodeWithText(context.getString(R.string.settings_tab_system)).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.settingsRow("apt")).assertExists()
        compose.onNodeWithTag(TestTags.settingsRow("ssh")).assertExists()
        compose.onNodeWithTag(TestTags.settingsRow("backup")).assertExists()
    }

    @Test
    fun 关于页可进入第三方许可列表与详情并返回() {
        compose.onNodeWithText(context.getString(R.string.settings_tab_about)).performClick()
        compose.onNodeWithTag(TestTags.settingsRow("third_party")).performScrollTo().performClick()

        compose.onNodeWithText(context.getString(R.string.title_licenses)).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.license(0)).performClick()
        compose.onNodeWithTag(TestTags.BACK).performClick()
        compose.onNodeWithText(context.getString(R.string.title_licenses)).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.BACK).performClick()
        compose.onNodeWithText(context.getString(R.string.settings_tab_about)).assertIsDisplayed()
    }

    @Test
    fun 关于页可进入APP许可详情() {
        compose.onNodeWithText(context.getString(R.string.settings_tab_about)).performClick()
        compose.onNodeWithTag(TestTags.settingsRow("license")).performScrollTo().performClick()

        compose.onNodeWithText(context.getString(R.string.title_app_license)).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.BACK).performClick()
        compose.onNodeWithText(context.getString(R.string.settings_tab_about)).assertIsDisplayed()
    }
}
