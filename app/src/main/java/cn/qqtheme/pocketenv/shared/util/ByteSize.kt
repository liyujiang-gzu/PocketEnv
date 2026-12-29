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
package cn.qqtheme.pocketenv.shared.util

import java.util.Locale

/** 字节大小展示：下载进度、构建产物等共用同一套人类可读格式。 */
object ByteSize {
    private const val KB = 1024.0
    private const val MB = KB * 1024
    private const val GB = MB * 1024

    /** 人类可读的字节大小：GB/MB 保留一位小数，KB 取整，小尺寸直接显示 B。 */
    @JvmStatic
    fun format(bytes: Long): String {
        if (bytes <= 0) return "0 B"
        val value = bytes.toDouble()
        return when {
            value >= GB -> String.format(Locale.US, "%.1f GB", value / GB)
            value >= MB -> String.format(Locale.US, "%.1f MB", value / MB)
            value >= KB -> String.format(Locale.US, "%.0f KB", value / KB)
            else -> "$bytes B"
        }
    }
}
