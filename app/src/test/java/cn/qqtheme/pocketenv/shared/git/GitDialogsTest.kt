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

import cn.qqtheme.pocketenv.shared.state.DialogState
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
}
