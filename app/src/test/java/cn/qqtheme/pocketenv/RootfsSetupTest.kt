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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * 初始化待完成标记（.ubox-setup-pending）的生命周期（Java→Kotlin 迁移删除后补回）。
 *
 * <p>该标记决定应用被杀/重启后回到初始化步骤（OnboardingViewModel.showSetup）。
 * 复用它借用 TestRootfs 的已安装布局，验证 mark/clear/isSetupPending 的契约。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RootfsSetupTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val rootfs: Rootfs get() = Rootfs(context)

    @Before
    fun setUp() {
        TestRootfs.reset(context)
    }

    @Test
    fun 未标记时不属于初始化待完成() {
        TestRootfs.fakeInstalled(context)
        assertFalse(rootfs.isSetupPending())
    }

    @Test
    fun 标记后可续跑清理后恢复() {
        TestRootfs.fakeInstalled(context)
        rootfs.markSetupPending()
        assertTrue(rootfs.isSetupPending())

        rootfs.clearSetupPending()
        assertFalse(rootfs.isSetupPending())
        assertFalse("标记文件应被删除", File(TestRootfs.path(context), ".ubox-setup-pending").exists())
    }

    @Test
    fun rootfs未安装时待完成标记不生效() {
        // 不调用 fakeInstalled：根目录未装
        rootfs.markSetupPending()
        assertFalse("rootfs 未安装时标记不应使 isSetupPending 生效", rootfs.isSetupPending())
    }
}
