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

/** 空态工作区目录：根解析与“目录名 → 绝对路径”拼接的唯一实现。 */
class GitWorkspaceDirsTest {
    @Test
    fun `root 优先配置工作区并规整路径`() {
        assertEquals("/root/work", GitWorkspaceDirs.root("~/work/", "/root/other"))
    }

    @Test
    fun `root 在配置缺失时回退当前目录`() {
        assertEquals("/root/work", GitWorkspaceDirs.root(null, "~/work"))
        assertEquals("/root/work", GitWorkspaceDirs.root("  ", "/root/work/"))
    }

    @Test
    fun `dirs 把一级目录名补成绝对路径并保持排序`() {
        assertEquals(
            listOf(
                GitWorkspaceDir("alpha", "/root/work/alpha"),
                GitWorkspaceDir("beta", "/root/work/beta"),
            ),
            GitWorkspaceDirs.dirs("/root/work", " beta \n\nalpha\n"),
        )
    }

    @Test
    fun `dirs 空输出返回空列表`() {
        assertEquals(emptyList<GitWorkspaceDir>(), GitWorkspaceDirs.dirs("/root/work", ""))
    }
}
