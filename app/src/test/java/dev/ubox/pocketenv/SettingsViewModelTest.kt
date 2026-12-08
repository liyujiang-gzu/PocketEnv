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
package dev.ubox.pocketenv

import dev.ubox.pocketenv.activity.SettingsViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** SettingsViewModel 的同步状态契约：安装结果与镜像/SSH 状态同步。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsViewModelTest {
    private val app = RuntimeEnvironment.getApplication()
    private val viewModel = SettingsViewModel(app)

    @Test
    fun `applyStatus 记录已安装并同步镜像与 SSH 状态`() {
        viewModel.applyStatus(
            mapOf("git" to true, "curl" to false, "sshd" to true, "sshpw" to false),
            "mirror",
            "npm",
            "pypi",
            "go",
            2,
        )

        assertEquals(setOf("git", "sshd"), viewModel.ui.installed.keys)
        assertEquals("mirror", viewModel.currentMirror)
        assertEquals("npm", viewModel.currentNpm)
        assertEquals("pypi", viewModel.currentPypi)
        assertEquals("go", viewModel.currentGo)
        assertEquals("sshd 应同步为已安装", true, viewModel.ui.sshInstalled)
        assertEquals("ssh 公钥数应同步为 2", 2, viewModel.ui.sshKeyCount)
        assertEquals("ssh 密码未设应保持 false", false, viewModel.ui.sshHasPassword)
        assertTrue(viewModel.ui.status.isEmpty())
    }

    @Test
    fun `applyStatus 无 SSH 回调时安全`() {
        viewModel.applyStatus(mapOf("git" to true), "m", "n", "p", "g", 0)

        assertEquals(setOf("git"), viewModel.ui.installed.keys)
        assertEquals("m", viewModel.currentMirror)
    }
}
