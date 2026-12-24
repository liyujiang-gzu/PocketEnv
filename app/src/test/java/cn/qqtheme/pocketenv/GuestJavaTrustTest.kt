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

import org.junit.Assert.assertFalse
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
    fun `JDK 安装后重建信任库且构建前自检`() {
        val script = File(guestDir ?: return, "ubox-install").readText()
        assertTrue("需提供 java-trust 子命令", script.contains("java-trust)"))
        assertTrue("postinst 依赖该目录，缺失时会直接失败", script.contains("mkdir -p /var/lib/ca-certificates-java"))
        assertTrue("走发行版自己的重建路径", script.contains("/usr/sbin/update-ca-certificates"))
        assertTrue("重建时不能吞掉发行版输出，否则无法定位失败原因", script.contains("\"\$uc\" --fresh"))
        assertTrue("装完 JDK 等 apt 包后自动自检", script.contains("\"\$@\" && ensure_java_trust"))
    }

    @Test
    fun `发行版钩子失效时先修包状态而不是手搓信任库`() {
        val script = File(guestDir ?: return, "ubox-install").readText()
        assertTrue("先补回 postinst 依赖的目录", script.contains("mkdir -p /var/lib/ca-certificates-java"))
        assertTrue("重跑发行版自己的重建路径", script.contains("\"\$uc\" --fresh"))
        assertTrue("修不好时提示 dpkg 半配置", script.contains("dpkg --configure -a 后重试"))
        assertFalse("不在 guest 里手搓信任库", script.contains("keytool -importcert"))
        assertFalse("不靠重装包碰运气", script.contains("--reinstall ca-certificates-java"))
    }

    @Test
    fun `启动自检按基础包清单补齐并修信任库`() {
        val script = File(guestDir ?: return, "ubox-install").readText()
        assertTrue("需提供 repair 子命令", script.contains("repair)     repair_rootfs"))
        assertTrue("先修 dpkg 半配置的包，postinst 才会重跑", script.contains("repair_rootfs() {\n  repair_dpkg"))
        assertTrue("以基础镜像的包清单为准", script.contains("/usr/local/lib/ubox/base-packages.txt"))
        assertTrue("逐个 dpkg 查询，只装缺失的", script.contains("dpkg -s \"\$pkg\""))
        assertTrue("补齐后仍要校验信任库", script.contains("ensure_java_trust"))
    }

    @Test
    fun `Android SDK 环境脚本在构建前自检信任库`() {
        val script = File(guestDir ?: return, "ubox-android-sdk").readText()
        assertTrue(script.contains("lib/security/cacerts"))
        assertTrue("信任库缺失时调用 ubox-install java-trust", script.contains("ubox-install java-trust"))
    }
}
