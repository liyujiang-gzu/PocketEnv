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
package cn.qqtheme.pocketenv.runtime.service

import cn.qqtheme.pocketenv.TestRootfs
import cn.qqtheme.pocketenv.terminal.ui.SilentSessionClient
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

/** 终端会话创建：guest 环境准备必须与一次性命令共用同一入口。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TerminalServiceSessionTest {
    private val app = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        TestRootfs.reset(app)
    }

    @Test
    fun `未安装环境时创建会话直接报错且不落骨架目录`() {
        val service = Robolectric.buildService(TerminalService::class.java).get()
        val error = runCatching { service.createSession(SilentSessionClient()) }.exceptionOrNull()

        assertTrue("应抛出 IOException：$error", error is IOException)
        assertFalse("不得在空 rootfs 下创建骨架目录", File(TestRootfs.path(app), "usr").exists())
    }
}
