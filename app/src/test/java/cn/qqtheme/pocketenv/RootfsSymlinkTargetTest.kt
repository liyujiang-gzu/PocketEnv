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

/**
 * Rootfs.symlinkTarget 的软链目标换算。
 *
 * <p>Ubuntu Base 里大量软链指向绝对路径或含 `..`，原实现会丢掉它们或建出断链；
 * 这里固定关键路径的换算结果，防止解压逻辑回退。
 */
class RootfsSymlinkTargetTest {
    @Test
    fun `绝对目标换算为链接目录到目标的相对路径`() {
        assertEquals("../../etc/alternatives/awk", Rootfs.symlinkTarget("usr/bin/awk", "/etc/alternatives/awk"))
        assertEquals("../../usr/bin/mawk", Rootfs.symlinkTarget("etc/alternatives/awk", "/usr/bin/mawk"))
        assertEquals("../../etc/alternatives/which", Rootfs.symlinkTarget("usr/bin/which", "/etc/alternatives/which"))
        assertEquals("../run", Rootfs.symlinkTarget("var/run", "/run"))
    }

    @Test
    fun `含上级目录的目标保留并解析`() {
        assertEquals("../usr/lib/os-release", Rootfs.symlinkTarget("etc/os-release", "../usr/lib/os-release"))
        assertEquals("../mail", Rootfs.symlinkTarget("var/spool/mail", "../mail"))
        assertEquals(
            "../LC_MESSAGES/coreutils.mo",
            Rootfs.symlinkTarget("usr/share/locale/af/LC_TIME/coreutils.mo", "../LC_MESSAGES/coreutils.mo"),
        )
    }

    @Test
    fun `顶层软链保持相对目标`() {
        assertEquals("usr/bin", Rootfs.symlinkTarget("bin", "usr/bin"))
    }

    @Test
    fun `目标逃出 rootfs 时返回 null`() {
        assertNull(Rootfs.symlinkTarget("a/b", "../../../etc/passwd"))
        assertNull(Rootfs.symlinkTarget("a", "/../etc/passwd"))
        assertNull(Rootfs.symlinkTarget("a", "/"))
        assertNull(Rootfs.symlinkTarget("a", ""))
    }
}
