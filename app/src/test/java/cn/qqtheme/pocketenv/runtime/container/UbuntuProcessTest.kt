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
package cn.qqtheme.pocketenv.runtime.container

import android.content.Context
import cn.qqtheme.pocketenv.TestRootfs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * UbuntuProcess 单测：宿主进程环境必须与 guest 隔离（不继承 App 进程环境），
 * 只注入 proot 自身需要的 PROOT_* / LD_LIBRARY_PATH。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UbuntuProcessTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private lateinit var rootfs: Rootfs
    private lateinit var proot: Proot

    @Before
    fun fakeInstalledRootfs() {
        TestRootfs.reset(context)
        TestRootfs.fakeInstalled(context)
        rootfs = Rootfs(context)
        // Robolectric 不填 nativeLibraryDir，按真机布局注入，proot 依赖它定位 loader 与库目录
        context.applicationInfo.nativeLibraryDir = File(context.filesDir, "native").absolutePath
        proot = Proot(context, rootfs, hardlinksOverride = true)
    }

    @Test
    fun `没有已安装环境时 newProot 直接报错且不落骨架目录`() {
        TestRootfs.reset(context)

        val error = runCatching { UbuntuProcess.newProot(context) }.exceptionOrNull()

        assertTrue("应抛出 IOException：$error", error is java.io.IOException)
        assertFalse("不得在空 rootfs 下创建骨架目录", File(TestRootfs.path(context), "usr").exists())
    }

    @Test
    fun `applyEnvironment 清空宿主继承变量并注入 proot 变量`() {
        val builder = ProcessBuilder("bash", "-c", "true")
        builder.environment()["LEAKED_FROM_HOST"] = "1"

        UbuntuProcess.applyEnvironment(builder, proot)

        val env = builder.environment()
        assertNull("宿主进程环境不能带进 proot：$env", env["LEAKED_FROM_HOST"])
        assertEquals("proot 临时目录落在 rootfs：$env", rootfs.tmp.absolutePath, env["PROOT_TMP_DIR"])
        assertTrue(
            "loader 必须来自随 APK 解压的 nativeLibraryDir：$env",
            env["PROOT_LOADER"]!!.startsWith(context.applicationInfo.nativeLibraryDir),
        )
        val libraryPath = env["LD_LIBRARY_PATH"]!!
        assertTrue("proot 依赖 rootfs 内的库目录：$libraryPath", libraryPath.contains(rootfs.lib.absolutePath))
        assertTrue(
            "proot 依赖 nativeLibraryDir 内的库目录：$libraryPath",
            libraryPath.contains(File(context.applicationInfo.nativeLibraryDir).absolutePath),
        )
        assertFalse("支持硬链接时不应注入 L2S 目录：$env", env.containsKey("PROOT_L2S_DIR"))
    }

    @Test
    fun `不支持硬链接时注入 L2S 目录`() {
        val noHardlink = Proot(context, rootfs, hardlinksOverride = false)
        val builder = ProcessBuilder("bash", "-c", "true")

        UbuntuProcess.applyEnvironment(builder, noHardlink)

        assertEquals(
            "模拟硬链接的产物目录：${builder.environment()}",
            File(rootfs.rootfs, ".l2s").absolutePath,
            builder.environment()["PROOT_L2S_DIR"],
        )
    }

    @Test
    fun `timeoutMs 把秒换算成毫秒`() {
        assertEquals(15_000L, UbuntuProcess.timeoutMs(15))
    }
}
