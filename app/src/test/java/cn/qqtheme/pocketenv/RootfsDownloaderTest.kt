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

import cn.qqtheme.pocketenv.runtime.container.RootfsDownloader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

/**
 * rootfs 下载完整性与源回退顺序的单测。
 *
 * <p>`verify` 保证被篡改或截断的 tarball 不会被解压进环境；`attempts` 保证
 * 「自定义地址 → 选定内置源 → 其余内置源」的兜底顺序。两者都是纯函数/临时文件，
 * 不触网，也不依赖 Android 运行时。
 */
class RootfsDownloaderTest {
    @get:Rule
    val temp = TemporaryFolder()

    private fun sources(): Array<RootfsDownloader.Source> =
        arrayOf(
            RootfsDownloader.Source(R.string.source_qlu, "https://a/rootfs.tgz", "sha-a"),
            RootfsDownloader.Source(R.string.source_nju, "https://b/rootfs.tgz", "sha-b"),
            RootfsDownloader.Source(R.string.source_tuna, "https://c/rootfs.tgz", "sha-c"),
        )

    @Test
    fun `自定义地址优先且选定的内置源紧随其后`() {
        val attempts = RootfsDownloader.attempts(2, " https://custom/rootfs.tgz ", " sha-custom ", sources())
        assertEquals(4, attempts.size)
        assertEquals("https://custom/rootfs.tgz", attempts[0].url)
        assertEquals("sha-custom", attempts[0].sha256)
        assertEquals("https://c/rootfs.tgz", attempts[1].url)
        assertEquals(
            listOf("https://a/rootfs.tgz", "https://b/rootfs.tgz"),
            attempts.drop(2).map { it.url },
        )
    }

    @Test
    fun `空白自定义校验值跳过校验`() {
        val attempts = RootfsDownloader.attempts(0, "https://custom/rootfs.tgz", "   ", sources())
        assertEquals("https://custom/rootfs.tgz", attempts[0].url)
        assertNull("空白 SHA 应视为未填写并跳过校验", attempts[0].sha256)
    }

    @Test
    fun `空白自定义地址被忽略`() {
        val attempts = RootfsDownloader.attempts(1, "   ", null, sources())
        assertEquals(3, attempts.size)
        assertEquals("https://b/rootfs.tgz", attempts[0].url)
    }

    @Test
    fun `选定源越界时按原顺序全部兜底`() {
        val attempts = RootfsDownloader.attempts(-1, null, null, sources())
        assertEquals(
            listOf("https://a/rootfs.tgz", "https://b/rootfs.tgz", "https://c/rootfs.tgz"),
            attempts.map { it.url },
        )
    }

    @Test
    fun `哈希匹配通过且大小写不敏感`() {
        val file = temp.newFile("rootfs.tgz").apply { writeText("hello") }
        RootfsDownloader.verify(file, "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824")
        RootfsDownloader.verify(file, "2CF24DBA5FB0A30E26E83B2AC5B9E29E1B161E5C1FA7425E73043362938B9824")
    }

    @Test
    fun `哈希不匹配抛异常`() {
        val file = temp.newFile("rootfs.tgz").apply { writeText("tampered") }
        assertThrows(IOException::class.java) {
            RootfsDownloader.verify(file, "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824")
        }
    }
}
