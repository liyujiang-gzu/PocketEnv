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
package cn.qqtheme.pocketenv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 共享测试假实现 [FakeProjectRepository] 的契约：strict 模式对未配置 handler 的交互式方法显式报错。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FakeProjectRepositoryTest {
    private val app = RuntimeEnvironment.getApplication()

    @Test
    fun `严格模式下未配置 handler 的 pull 与 push 抛错`() {
        val repo = FakeProjectRepository(app).apply { strict = true }

        assertThrows(IllegalStateException::class.java) { repo.gitPull("/repo") {} }
        assertThrows(IllegalStateException::class.java) { repo.gitPush("/repo") {} }
    }

    @Test
    fun `非严格模式下未配置 handler 的 pull 与 push 返回空串并记录调用`() {
        val repo = FakeProjectRepository(app)

        assertEquals("", repo.gitPull("/repo") {})
        assertEquals("", repo.gitPush("/repo") {})
        assertEquals(listOf(Call.GitPull("/repo"), Call.GitPush("/repo")), repo.events())
    }

    @Test
    fun `严格模式下配置了 handler 的 pull 与 push 正常执行`() {
        val repo =
            FakeProjectRepository(app).apply {
                strict = true
                gitPullHandler = { "pulled" }
                gitPushHandler = { "pushed" }
            }

        assertEquals("pulled", repo.gitPull("/repo") {})
        assertEquals("pushed", repo.gitPush("/repo") {})
    }
}
