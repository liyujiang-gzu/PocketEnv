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
package cn.qqtheme.pocketenv.crash

import android.content.Context
import cn.qqtheme.pocketenv.shared.util.Io
import java.io.File
import java.io.FileInputStream
import java.io.IOException

/**
 * 崩溃日志文件位置与读取：不依赖崩溃处理流程或崩溃页，供写入端与展示端共用。
 *
 * <p>日志固定写在 `files/crash/last_crash.log`，独立 `:crash` 进程读取同一路径。
 */
object CrashLog {
    private const val CRASH_DIR = "crash"
    private const val CRASH_FILE = "last_crash.log"

    /** 崩溃日志文件。 */
    @JvmStatic
    fun file(context: Context): File = File(File(context.filesDir, CRASH_DIR), CRASH_FILE)

    /** 读取崩溃日志正文；不存在或读取失败时返回可展示的错误说明。 */
    @JvmStatic
    fun read(context: Context): String {
        try {
            FileInputStream(file(context)).use { input ->
                return Io.decodeUtf8(Io.readAllBytes(input))
            }
        } catch (error: IOException) {
            return "无法读取崩溃日志：$error"
        }
    }
}
