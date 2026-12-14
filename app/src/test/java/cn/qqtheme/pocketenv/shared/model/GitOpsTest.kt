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
import org.junit.Assert.assertTrue
import org.junit.Test

/** GitOps 纯逻辑单测：porcelain -z 解析、提交/配置命令拼装。 */
class GitOpsTest {
    @Test
    fun `changedFiles 解析修改新增未跟踪`() {
        val porcelain = " M src/App.vue\u0000A  new.ts\u0000?? README.md\u0000"
        assertEquals(listOf("src/App.vue", "new.ts", "README.md"), GitOps.changedFiles(porcelain))
    }

    @Test
    fun `changedFiles 重命名取新路径并跳过旧路径`() {
        assertEquals(listOf("new name.ts"), GitOps.changedFiles("R  new name.ts\u0000old.ts\u0000"))
    }

    @Test
    fun `changedFiles 特殊路径保持原样`() {
        // -z 不做引号转义：含换行的路径原样返回，可直接回传给 git add
        assertEquals(listOf("line\nbreak.txt"), GitOps.changedFiles("?? line\nbreak.txt\u0000"))
    }

    @Test
    fun `changedFiles 空输入`() {
        assertTrue(GitOps.changedFiles("").isEmpty())
        assertTrue(GitOps.changedFiles(null).isEmpty())
    }

    @Test
    fun `提交脚本只添加并提交指定文件`() {
        val script = GitOps.commitScript("/root/work/web", listOf("a.txt", "b c.txt"), "fix: x")
        assertEquals(
            "cd '/root/work/web' && git add -- 'a.txt' 'b c.txt'" +
                " && git commit -m 'fix: x' -- 'a.txt' 'b c.txt'",
            script,
        )
        assertTrue(!script.contains("git add -A"))
        assertTrue(!script.contains("git add ."))
        // 末尾再限定路径：避免把索引里未勾选的已暂存变更一并提交
        assertTrue(script.contains("git commit -m 'fix: x' -- 'a.txt' 'b c.txt'"))
    }

    @Test
    fun `status 脚本使用 NUL 分隔的 porcelain`() {
        assertEquals("cd '/root/work/web' && git status --porcelain -z", GitOps.statusScript("/root/work/web"))
    }

    @Test
    fun `log 脚本使用单行格式并容忍空仓库`() {
        assertEquals(
            "cd '/root/work/web' && git log -n 30" +
                " --pretty=format:'%s %ad %an' --date=short 2>/dev/null || true",
            GitOps.logScript("/root/work/web"),
        )
    }

    @Test
    fun `配置写入跳过空值`() {
        assertEquals("git config --global user.name 'Ada'", GitOps.configWriteScript("Ada", "", ""))
        assertEquals(
            "git config --global user.name 'Ada' && git config --global user.email 'a@b.c'",
            GitOps.configWriteScript("Ada", "a@b.c", ""),
        )
        assertEquals(
            "git config --global user.name 'Ada' && git config --global user.email 'a@b.c'" +
                " && git config --global init.defaultBranch 'main'",
            GitOps.configWriteScript("Ada", "a@b.c", "main"),
        )
    }

    @Test
    fun `配置读取使用带前缀的行`() {
        assertEquals(
            "echo \"name=\$(git config --global user.name)\"; " +
                "echo \"email=\$(git config --global user.email)\"; " +
                "echo \"branch=\$(git config --global init.defaultBranch)\"",
            GitOps.configReadScript(),
        )
    }

    @Test
    fun `配置值按名称前缀提取`() {
        val output = "name=Ada\nemail=a@b.c\nbranch=main\n"
        assertEquals("Ada", GitOps.configValue(output, "name"))
        assertEquals("a@b.c", GitOps.configValue(output, "email"))
        assertEquals("main", GitOps.configValue(output, "branch"))
        assertEquals("", GitOps.configValue(output, "missing"))
        assertEquals("", GitOps.configValue(null, "name"))
    }
}
