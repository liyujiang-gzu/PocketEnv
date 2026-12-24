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

import cn.qqtheme.pocketenv.runtime.container.Rootfs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File

/** Rootfs.toGuestPath：终端会话宿主 cwd 到 guest 内路径的换算。 */
class RootfsToGuestPathTest {
    private val base = "/data/user/0/cn.qqtheme.pocketenv/files/ubox/rootfs"

    @Test
    fun `rootfs 根映射为 guest 根`() {
        assertEquals("/", Rootfs.toGuestPath(base, base))
    }

    @Test
    fun `rootfs 内路径映射为对应 guest 路径`() {
        assertEquals("/root", Rootfs.toGuestPath(base, "$base/root"))
        assertEquals("/root/work", Rootfs.toGuestPath(base, "$base/root/work"))
        assertEquals("/root/work/foo", Rootfs.toGuestPath(base, "$base/root/work/foo"))
    }

    @Test
    fun `rootfs 外路径返回 null`() {
        assertNull(Rootfs.toGuestPath(base, "/storage/emulated/0"))
        assertNull(Rootfs.toGuestPath(base, "/sdcard"))
        assertNull(Rootfs.toGuestPath(base, base + "extra"))
    }

    @Test
    fun `相似前缀不误判`() {
        assertNull(Rootfs.toGuestPath(base, "$base-ish/root"))
    }

    @Test
    fun `guest 路径映射到宿主 rootfs`() {
        val root = File(base)
        assertEquals(File(root, "root/work/a"), Rootfs.hostPath(root, "~/work/a"))
        assertEquals(File(root, "root/x"), Rootfs.hostPath(root, "/root/x"))
        assertEquals(root, Rootfs.hostPath(root, "/"))
        assertThrows(IllegalArgumentException::class.java) { Rootfs.hostPath(root, "../x") }
        assertThrows(IllegalArgumentException::class.java) { Rootfs.hostPath(root, "relative/x") }
    }
}
