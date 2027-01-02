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
import cn.qqtheme.pocketenv.runtime.storage.StorageBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

/**
 * Proot 单测：锁住「所有进入 guest 的执行都经 Proot 组装」这条不变式的参数契约。
 *
 * <p>argv 里的 rootfs、-0、--kill-on-exit、bind 对与 env -i 环境段一旦漏改，任何会话/一次性
 * 命令/sshd 都会以「容器里找不到命令或文件」失败，因此逐项断言而不是只看命令尾部。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProotTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private lateinit var rootfs: Rootfs
    private lateinit var nativeDir: File

    @Before
    fun fakeInstalledRootfs() {
        TestRootfs.reset(context)
        TestRootfs.fakeInstalled(context)
        rootfs = Rootfs(context)
        // Robolectric 不填 nativeLibraryDir，按真机布局注入：proot 可执行文件与 loader 都随 APK 解压到这里
        nativeDir = File(context.filesDir, "native")
        context.applicationInfo.nativeLibraryDir = nativeDir.absolutePath
    }

    @Test
    fun `argv 以 proot 可执行文件开头并带 rootfs 与容器标志`() {
        val proot = Proot(context, rootfs, hardlinksOverride = true)
        val argv = proot.argv("bash", "-lc", "echo hi").toList()

        val executable = File(argv.first())
        assertEquals("argv[0] 必须落在 nativeLibraryDir：$argv", nativeDir, executable.parentFile)
        assertEquals("Android 10+ 只允许从 nativeLibraryDir 执行随 APK 解压的 proot", "libproot.so", executable.name)
        assertTrue("-L 关闭 proot 对符号链接的解析：$argv", argv.contains("-L"))
        assertTrue("-0 伪造 root：$argv", argv.contains("-0"))
        assertTrue("--kill-on-exit 让会话结束即回收容器进程：$argv", argv.contains("--kill-on-exit"))
        assertTrue("--rootfs 指向已安装的 rootfs：$argv", argv.contains("--rootfs=" + rootfs.rootfs.absolutePath))
        assertTrue("--cwd 固定落在 /root：$argv", argv.contains("--cwd=/root"))
        assertFalse("支持硬链接时不应模拟硬链接：$argv", argv.contains("--link2symlink"))
    }

    @Test
    fun `不支持硬链接时补 link2symlink 并绑定 l2s 目录`() {
        val argv = Proot(context, rootfs, hardlinksOverride = false).argv("bash").toList()

        assertTrue("dpkg 依赖硬链接，必须开启模拟：$argv", argv.contains("--link2symlink"))
        val l2s = File(rootfs.rootfs, ".l2s").absolutePath
        val bindAt = argv.indexOf(l2s)
        assertTrue("模拟链接要能按同一路径访问，需 -b 绑定 l2s：$argv", bindAt > 0)
        assertEquals("-b 必须紧邻 l2s 目录：$argv", "-b", argv[bindAt - 1])
    }

    @Test
    fun `每个 bind 参数都是 host 或 host guest 对`() {
        val argv = Proot(context, rootfs, hardlinksOverride = true).argv("bash").toList()

        argv.forEachIndexed { index, arg ->
            if (arg != "-b") return@forEachIndexed
            val target = argv.getOrNull(index + 1)
            assertTrue("-b 之后必须有绑定目标：$argv", target != null)
            val parts = target!!.split(":")
            assertTrue(
                "绑定目标应为 host 或 host:guest 的绝对路径，实际：$target",
                parts.size == 1 || (parts.size == 2 && parts[0].startsWith("/") && parts[1].startsWith("/")),
            )
        }
    }

    @Test
    fun `恢复副本目录存在时绑定到 guest 临时目录`() {
        val storage = StorageBridge(context)
        storage.restoreDir.mkdirs()

        val argv = Proot(context, rootfs, hardlinksOverride = true).argv("bash").toList()

        val pair = storage.restoreDir.absolutePath + ":" + StorageBridge.RESTORE_GUEST_DIR
        assertTrue("恢复目录应绑定进 guest：$argv", argv.contains(pair))
        val mountPoint = File(rootfs.rootfs, StorageBridge.RESTORE_GUEST_DIR.removePrefix("/"))
        assertTrue("guest 挂载点必须存在：$mountPoint", mountPoint.isDirectory)
    }

    @Test
    fun `guest 命令段由 env -i 重建环境后执行`() {
        val argv = Proot(context, rootfs, hardlinksOverride = true).argv("bash", "-lc", "echo hi").toList()

        val envAt = argv.indexOf("/usr/bin/env")
        assertTrue("guest 环境统一由 env -i 重建：$argv", envAt > 0)
        assertEquals("-i 紧跟 env：$argv", "-i", argv[envAt + 1])
        assertTrue("PATH 必须是 guest 内路径：$argv", argv.contains("PATH=" + Proot.GUEST_PATH))
        assertTrue("HOME 必须为 /root：$argv", argv.contains("HOME=/root"))
        assertEquals("命令段原样追加在环境之后：$argv", listOf("bash", "-lc", "echo hi"), argv.takeLast(3))
        argv.subList(envAt + 2, argv.size - 3).forEach {
            assertTrue("env -i 与命令之间只能是 KEY=VALUE，实际：$it", it.contains("="))
        }
    }

    @Test
    fun `没有 guest 命令时落到登录 shell`() {
        val argv = Proot(context, rootfs, hardlinksOverride = true).argv().toList()

        assertEquals("空命令应进入 bash 登录态：$argv", listOf("/bin/bash", "-l"), argv.takeLast(2))
    }

    @Test
    fun `ensureSuccess 只在退出码非 0 时抛异常并携带输出`() {
        Proot.ensureSuccess(0, "ok")

        val withOutput = assertThrows(IOException::class.java) { Proot.ensureSuccess(1, " fatal: not a git repository \n") }
        assertEquals("命令失败（退出码 1）: fatal: not a git repository", withOutput.message)

        val blankOutput = assertThrows(IOException::class.java) { Proot.ensureSuccess(2, "   ") }
        assertEquals("命令失败（退出码 2）", blankOutput.message)
    }
}
