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

import cn.qqtheme.pocketenv.settings.repository.SettingsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

/**
 * 备份恢复时由 SAF 文档 ID 还原归档路径的纯函数回归。
 *
 * <p>校验文件复制依赖这段路径推导：从「最近使用」等入口选择时提供方可能不是系统文件管理器，
 * 此时应返回 null 交给 MediaStore 兜底，而不是拼出一个错误的路径。
 */
class SettingsRestoreChecksumTest {
    private val primary = File("/storage/emulated/0")

    @Test
    fun `内部存储文档还原成绝对路径`() {
        val path =
            SettingsRepository.documentPath(
                "com.android.externalstorage.documents",
                "primary:Download/backups/ubuntu-delta.tar.gz",
                primary,
            )
        assertEquals("/storage/emulated/0/Download/backups/ubuntu-delta.tar.gz", path)
    }

    @Test
    fun `存储卡文档按卷 UUID 还原路径`() {
        val path =
            SettingsRepository.documentPath(
                "com.android.externalstorage.documents",
                "1234-ABCD:Download/backups/ubuntu-delta.tar.gz",
                primary,
            )
        assertEquals("/storage/1234-ABCD/Download/backups/ubuntu-delta.tar.gz", path)
    }

    @Test
    fun `Downloads 的 raw 文档还原成绝对路径`() {
        val path =
            SettingsRepository.documentPath(
                "com.android.providers.downloads.documents",
                "raw:/storage/emulated/0/Download/backups/ubuntu-delta.tar.gz",
                primary,
            )
        assertEquals("/storage/emulated/0/Download/backups/ubuntu-delta.tar.gz", path)
    }

    @Test
    fun `Downloads 的 msf 文档无法还原`() {
        assertNull(
            SettingsRepository.documentPath(
                "com.android.providers.downloads.documents",
                "msf:1234",
                primary,
            ),
        )
    }

    @Test
    fun `非系统文件管理器的文档不还原路径`() {
        // 从「最近使用」选择时可能是 MediaProvider，文档 ID 形如 file:1234
        assertNull(
            SettingsRepository.documentPath(
                "com.android.providers.media.documents",
                "file:1234",
                primary,
            ),
        )
        assertNull(SettingsRepository.documentPath(null, null, primary))
        assertNull(
            SettingsRepository.documentPath(
                "com.android.externalstorage.documents",
                "no-volume-prefix",
                primary,
            ),
        )
    }
}
