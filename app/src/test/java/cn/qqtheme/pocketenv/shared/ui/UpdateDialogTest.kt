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
package cn.qqtheme.pocketenv.shared.ui

import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.UpdateMeta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 更新详情弹窗展示契约：版本对照与空说明兜底。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UpdateDialogTest {
    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun `updateDialog 构造带说明与版本对照的确认弹窗`() {
        val meta =
            UpdateMeta(
                versionCode = 99,
                versionName = "9.9",
                releaseNotes = "更新说明",
                releaseUrlGitee = "https://gitee.com/x",
                releaseUrlGitHub = "https://github.com/x",
            )
        val dialog = UpdateDialog.create(context, meta, "1.0")
        assertEquals(context.getString(R.string.settings_new_version_title, "9.9"), dialog.title)
        assertTrue("应包含更新说明", dialog.message.contains("更新说明"))
        assertTrue("应包含当前版本", dialog.message.contains(context.getString(R.string.settings_current_version, "1.0")))
        assertEquals(context.getString(R.string.settings_update_now), dialog.confirmLabel)
        assertEquals(context.getString(R.string.settings_update_later), dialog.dismissLabel)
    }

    @Test
    fun `updateDialog 无说明时兜底文案`() {
        val meta =
            UpdateMeta(
                versionCode = 99,
                versionName = "9.9",
                releaseNotes = "",
                releaseUrlGitee = "https://gitee.com/x",
                releaseUrlGitHub = "https://github.com/x",
            )
        val dialog = UpdateDialog.create(context, meta, "1.0")
        assertTrue(
            "空说明应兜底",
            dialog.message.contains(context.getString(R.string.settings_no_release_notes)),
        )
    }
}
