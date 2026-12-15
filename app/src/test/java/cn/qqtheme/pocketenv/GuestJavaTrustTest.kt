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

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * JVM 信任库自检（guest 侧）的回归。
 *
 * <p>精简 rootfs 里 `/var/lib/ca-certificates-java` 这个空目录常被裁掉，而
 * ca-certificates-java 的 postinst 一上来就 `touch` 它，于是 JDK 安装/升级后
 * `/etc/ssl/certs/java/cacerts` 永远不会重建，Java 报
 * 「the trustAnchors parameter must be non-empty」，gradle 下载发行版随之失败。
 * 这里固定「安装入口能重建 + 构建前会自检」两条约定。
 */
class GuestJavaTrustTest {
    private val guestDir: File? =
        listOf("app/src/main/assets/guest", "src/main/assets/guest")
            .map { File(it) }
            .firstOrNull { it.isDirectory }

    @Test
    fun `安装入口在重建前补回触发目录`() {
        val script = File(guestDir ?: return, "ubox-install").readText()
        assertTrue("需提供 java-trust 子命令", script.contains("java-trust)"))
        assertTrue("postinst 依赖该目录，缺失时会直接失败", script.contains("mkdir -p /var/lib/ca-certificates-java"))
        assertTrue("走发行版自己的重建路径", script.contains("update-ca-certificates --fresh"))
        assertTrue("装完 JDK 等 apt 包后自动自检", script.contains("\"\$@\" && ensure_java_trust"))
    }

    @Test
    fun `Android SDK 环境脚本在构建前自检信任库`() {
        val script = File(guestDir ?: return, "ubox-android-sdk").readText()
        assertTrue(script.contains("lib/security/cacerts"))
        assertTrue("信任库缺失时调用 ubox-install java-trust", script.contains("ubox-install java-trust"))
    }
}
