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

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** isInsideGitRepo：目录自身或任一级上级含 .git 判定，纯函数。 */
class GitOpsGitDirTest {
    @get:Rule val tmp = TemporaryFolder()

    private lateinit var rootfs: File

    @Before
    fun setUp() {
        rootfs = tmp.newFolder("rootfs")
    }

    private fun repo(dir: String): File = File(rootfs, dir.trimStart('/')).also { File(it, ".git").mkdirs() }

    @Test
    fun 当前目录即Git仓库根() {
        val work = repo("root/work")
        assertTrue(GitOpsStatus.isInsideGitRepo(rootfs, "/root/work"))
        // 目录本身带 .git：仓库根命中
        assertTrue(File(work, ".git").isDirectory)
    }

    @Test
    fun 上级目录含Git仓库也命中() {
        repo("work")
        // 当前目录没有 .git，但上级 work 有，仍命中
        assertTrue(GitOpsStatus.isInsideGitRepo(rootfs, "/work/sub"))
    }

    @Test
    fun 非Git目录返回false() {
        File(rootfs, "plain").mkdirs()
        assertFalse(GitOpsStatus.isInsideGitRepo(rootfs, "/plain"))
    }

    @Test
    fun rootfs未安装或空路径返回false() {
        assertFalse(GitOpsStatus.isInsideGitRepo(File(rootfs, "missing"), "/root"))
        assertFalse(GitOpsStatus.isInsideGitRepo(rootfs, ""))
        assertFalse(GitOpsStatus.isInsideGitRepo(rootfs, null))
    }
}
