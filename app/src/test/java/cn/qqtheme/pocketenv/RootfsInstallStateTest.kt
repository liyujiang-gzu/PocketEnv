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

import android.content.Context
import cn.qqtheme.pocketenv.runtime.container.Rootfs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** 持久化安装状态标记（rootfs 外的 .ubox-install-state）生命周期与兼容语义。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RootfsInstallStateTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val rootfs: Rootfs get() = Rootfs(context)

    @Before
    fun setUp() {
        TestRootfs.reset(context)
    }

    @Test
    fun `已安装布局带持久化状态时判定已安装`() {
        TestRootfs.fakeInstalled(context)

        assertTrue(rootfs.isInstalled())
        assertEquals(Rootfs.STATE_INSTALLED, rootfs.installState.readText().trim())
    }

    @Test
    fun `重置后写入重置中状态且半删残留不误判为已安装`() {
        TestRootfs.fakeInstalled(context)

        rootfs.delete()

        assertFalse("重置后不应判定已安装", rootfs.isInstalled())
        assertEquals("重置应持久化重置中状态", Rootfs.STATE_RESETTING, rootfs.installState.readText().trim())
        // 模拟进程中途被杀/删除失败：目录布局仍在，但持久化状态仍为 resetting
        TestRootfs.fakeResettingResidue(context)
        assertFalse("残留目录布局不应盖过重置中状态", rootfs.isInstalled())
    }

    @Test
    fun `旧版本无状态文件时按目录布局兼容识别已安装`() {
        TestRootfs.fakeInstalled(context)
        File(rootfs.base, ".ubox-install-state").delete()

        assertTrue("老环境升级后不应被误判为未安装", rootfs.isInstalled())
    }

    @Test
    fun `状态文件非法值时按未安装处理`() {
        TestRootfs.fakeInstalled(context)
        rootfs.installState.writeText("corrupted")

        assertFalse(rootfs.isInstalled())
    }
}
