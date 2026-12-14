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
import org.junit.Test

/** Rootfs.normalize 的路径安全：拒绝绝对路径与 ..，防止解压逃逸。 */
class RootfsNormalizeTest {
    @Test
    fun `去掉相对前缀`() {
        assertEquals("etc/hosts", Rootfs.normalize("./etc/hosts"))
        assertEquals("etc/hosts", Rootfs.normalize("././etc/hosts"))
    }

    @Test
    fun `去掉绝对前缀`() {
        assertEquals("etc/hosts", Rootfs.normalize("/etc/hosts"))
    }

    @Test
    fun `去掉尾部斜杠`() {
        assertEquals("etc", Rootfs.normalize("etc/"))
        assertEquals("usr", Rootfs.normalize("/usr/"))
    }

    @Test
    fun `拒绝路径逃逸`() {
        assertNull(Rootfs.normalize("../escape"))
        assertNull(Rootfs.normalize("a/../../escape"))
        assertNull(Rootfs.normalize("a/../b/../../../c"))
    }

    @Test
    fun `空与当前目录返回 null`() {
        assertNull(Rootfs.normalize(""))
        assertNull(Rootfs.normalize("."))
        assertNull(Rootfs.normalize("./"))
        assertNull(Rootfs.normalize("/"))
    }

    @Test
    fun `中间的点保留为普通路径`() {
        // 只有「整段等于 ..」才拒绝，名字里含点的正常文件不受影响
        assertEquals("a.txt", Rootfs.normalize("a.txt"))
        assertEquals("dir/file.name", Rootfs.normalize("dir/file.name"))
    }
}
