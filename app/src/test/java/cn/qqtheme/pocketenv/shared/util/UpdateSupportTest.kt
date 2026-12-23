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
package cn.qqtheme.pocketenv.shared.util

import cn.qqtheme.pocketenv.R
import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 版本更新共用业务：update.json 解析兜底与更新详情弹窗构造。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UpdateSupportTest {
    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun `解析完整字段`() {
        val json =
            """{"versionCode":26020002,"versionName":"2026.2.2","releaseNotes":"说明","releaseUrlGitee":"https://gitee.com/x/releases","releaseUrlGithub":"https://github.com/x/releases"}"""
        val meta = UpdateSupport.parse(json)
        assertEquals(26020002, meta.versionCode())
        assertEquals("2026.2.2", meta.versionName())
        assertEquals("说明", meta.releaseNotes())
        assertEquals("https://gitee.com/x/releases", meta.releaseUrlGitee())
        assertEquals("https://github.com/x/releases", meta.releaseUrlGithub())
    }

    @Test
    fun `缺失字段时回退兜底值`() {
        val meta = UpdateSupport.parse("{}")
        assertEquals(0, meta.versionCode())
        assertEquals("", meta.versionName())
        assertEquals("", meta.releaseNotes())
        // 发布链接缺失时兜底到项目 releases 页
        assertEquals("https://github.com/liyujiang-gzu/PocketEnv/releases/", meta.releaseUrlGitee())
        assertEquals("https://github.com/liyujiang-gzu/PocketEnv/releases/", meta.releaseUrlGithub())
    }

    @Test(expected = JSONException::class)
    fun `非 JSON 文本解析抛异常`() {
        UpdateSupport.parse("not json")
    }

    @Test
    fun `updateDialog 构造带说明与版本对照的确认弹窗`() {
        val meta =
            UpdateSupport.parse(
                """{"versionCode":99,"versionName":"9.9","releaseNotes":"更新说明","releaseUrlGitee":"https://gitee.com/x","releaseUrlGithub":"https://github.com/x"}""",
            )
        val dialog = UpdateSupport.updateDialog(context, meta, "1.0")
        assertEquals(context.getString(R.string.settings_new_version_title, "9.9"), dialog.title)
        assertTrue("应包含更新说明", dialog.message.contains("更新说明"))
        assertTrue("应包含当前版本", dialog.message.contains(context.getString(R.string.settings_current_version, "1.0")))
        assertEquals(context.getString(R.string.settings_update_now), dialog.confirmLabel)
        assertEquals(context.getString(R.string.settings_update_later), dialog.dismissLabel)
    }

    @Test
    fun `updateDialog 无说明时兜底文案`() {
        val meta = UpdateSupport.parse("""{"versionCode":99,"versionName":"9.9","releaseNotes":""}""")
        val dialog = UpdateSupport.updateDialog(context, meta, "1.0")
        assertTrue(
            "空说明应兜底",
            dialog.message.contains(context.getString(R.string.settings_no_release_notes)),
        )
    }
}
