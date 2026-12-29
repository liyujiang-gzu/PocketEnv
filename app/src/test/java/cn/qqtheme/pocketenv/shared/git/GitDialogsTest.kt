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
package cn.qqtheme.pocketenv.shared.git

import cn.qqtheme.pocketenv.shared.model.AppLanguage
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.util.LocaleOverride
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 差异弹窗必须显式开启行级着色，否则会静默退回 ANSI 解析（无颜色）。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GitDialogsTest {
    @Test
    fun `远端地址输入弹窗构造标题提示字段与确认按钮`() {
        val app = RuntimeEnvironment.getApplication()
        val state = GitDialogs.remote(app)

        assertEquals(app.getString(cn.qqtheme.pocketenv.R.string.project_git_remote_title), state.title)
        assertEquals(app.getString(cn.qqtheme.pocketenv.R.string.project_git_remote_message), state.message)
        assertEquals(1, state.fields.size)
        assertEquals(app.getString(cn.qqtheme.pocketenv.R.string.project_git_remote_label), state.fields.single().label)
        assertEquals(app.getString(cn.qqtheme.pocketenv.R.string.project_git_remote_confirm), state.confirmLabel)
    }

    @Test
    fun `变动文件差异弹窗启用行级着色`() {
        val state = GitDialogs.fileDiff("src/A.kt", "@@ -1 +1 @@\n-old\n+new\n")

        assertTrue("差异弹窗应为等宽输出", state.monospace)
        assertTrue("差异弹窗应启用 diff 着色", state.diff)
    }

    @Test
    fun `提交补丁弹窗启用行级着色`() {
        val state =
            GitDialogs.commitDiff(
                RuntimeEnvironment.getApplication(),
                "abcdef",
                "commit abcdef\nAuthor: dev\n\n@@ -1 +1 @@\n-old\n+new\n",
            )

        assertTrue(state is DialogState.Output)
        assertTrue("提交补丁应启用 diff 着色", state.diff)
    }

    @Test
    fun `相对时间按档位渲染英文`() {
        val app = RuntimeEnvironment.getApplication()
        try {
            LocaleOverride.applyToApplication(app, AppLanguage.EN)
            val now = 1_800_000_000L
            assertEquals("30 seconds ago", GitDialogs.relativeTime(app, now - 30, now))
            assertEquals("1 minute ago", GitDialogs.relativeTime(app, now - 60, now))
            assertEquals("59 minutes ago", GitDialogs.relativeTime(app, now - 3_599, now))
            assertEquals("1 hour ago", GitDialogs.relativeTime(app, now - 3_600, now))
            assertEquals("1 day ago", GitDialogs.relativeTime(app, now - 86_400, now))
            assertEquals("1 year ago", GitDialogs.relativeTime(app, now - 31_536_000, now))
        } finally {
            LocaleOverride.applyToApplication(app, AppLanguage.SYSTEM)
        }
    }

    @Test
    fun `相对时间按档位渲染中文且时钟回拨归零`() {
        val app = RuntimeEnvironment.getApplication()
        try {
            LocaleOverride.applyToApplication(app, AppLanguage.ZH)
            val now = 1_800_000_000L
            assertEquals("30秒前", GitDialogs.relativeTime(app, now - 30, now))
            assertEquals("2分钟前", GitDialogs.relativeTime(app, now - 120, now))
            assertEquals("1年前", GitDialogs.relativeTime(app, now - 31_536_000, now))
            // 提交时间晚于当下（时钟回拨/异常数据）按 0 秒处理，避免负档位
            assertEquals("0秒前", GitDialogs.relativeTime(app, now + 60, now))
        } finally {
            LocaleOverride.applyToApplication(app, AppLanguage.SYSTEM)
        }
    }
}
