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
package cn.qqtheme.pocketenv.shared.model

import java.io.File

/**
 * 公共备份目录（`Download/backups`）的唯一契约。
 *
 * <p>构建/导出脚本、SAF 选择器初始位置、备份恢复列表、rootfs 归档与 guest 脚本都从这里派生，
 * 避免同一目录在多个模块各自硬编码后发生漂移。guest 脚本通过占位符在写入时替换为
 * [GUEST_DIR]，因此 APK 资产里也只保留一个来源。
 */
object BackupPaths {
    /** 公共下载目录名。 */
    const val DOWNLOAD_DIR = "Download"

    /** 备份子目录名。 */
    const val BACKUP_DIR = "backups"

    /** MediaStore 公共下载根目录相对路径（尾随斜杠，供 DownloadsStore 使用）。 */
    const val DOWNLOAD_RELATIVE_PATH = "$DOWNLOAD_DIR/"

    /** guest 内公共下载根目录绝对路径。 */
    const val DOWNLOAD_GUEST_DIR = "/sdcard/$DOWNLOAD_DIR"

    /** MediaStore / 宿主相对目录（无前导与尾随斜杠）。 */
    const val RELATIVE_DIR = "$DOWNLOAD_DIR/$BACKUP_DIR"

    /** MediaStore 相对路径（尾随斜杠，供 DownloadsStore 使用）。 */
    const val RELATIVE_PATH = "$RELATIVE_DIR/"

    /** guest 内绝对路径（guest `/sdcard` 映射到应用专属外部目录）。 */
    const val GUEST_DIR = "/sdcard/$RELATIVE_DIR"

    /** guest 脚本里待替换的备份目录占位符。 */
    const val BACKUP_DIR_TOKEN = "@UBOX_BACKUP_DIR@"

    /** 增量备份文件名前缀（与 ubox-backup 输出契约一致）。 */
    const val INCREMENTAL_PREFIX = "ubuntu-delta-"

    /** 增量备份归档后缀。 */
    const val INCREMENTAL_SUFFIX = ".tar.gz"

    /** 增量备份校验文件后缀（sha256sum 旁文件）。 */
    const val CHECKSUM_SUFFIX = ".sha256"

    /** Ubuntu 根文件系统归档文件名。 */
    const val ROOTFS_NAME = "rootfs.tar.gz"

    /** 备份文件名内的时间戳格式（与 ubox-backup 输出契约一致）。 */
    private const val BACKUP_STAMP_PATTERN = "yyyyMMdd-HHmmss"

    private val BACKUP_STAMP_REGEX =
        Regex(
            "^${Regex.escape(INCREMENTAL_PREFIX)}(\\d{8}-\\d{6})${Regex.escape(INCREMENTAL_SUFFIX)}$",
            RegexOption.IGNORE_CASE,
        )

    private val BACKUP_STAMP_FORMATTER =
        java.time.format.DateTimeFormatter
            .ofPattern(BACKUP_STAMP_PATTERN)

    /** 是否为本应用生成的增量备份归档。 */
    fun isIncrementalBackup(name: String): Boolean = name.startsWith(INCREMENTAL_PREFIX) && name.endsWith(INCREMENTAL_SUFFIX, ignoreCase = true)

    /** 从增量备份文件名解析备份时间（毫秒）；命名不符合契约返回 null。 */
    fun backupTimestamp(name: String): Long? {
        val stamp = BACKUP_STAMP_REGEX.find(name)?.groupValues?.get(1) ?: return null
        return runCatching {
            java.time.LocalDateTime
                .parse(stamp, BACKUP_STAMP_FORMATTER)
                .atZone(java.time.ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
        }.getOrNull()
    }

    /** 应用专属存储下承载 guest `/sdcard` 的本地备份目录。 */
    fun localDir(guestRoot: File): File = File(guestRoot, RELATIVE_DIR)

    /** 把 guest 脚本中的备份目录占位符渲染为唯一契约路径。 */
    fun renderGuestScript(source: String): String = source.replace(BACKUP_DIR_TOKEN, GUEST_DIR)
}
