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

/**
 * 流式命令日志缓冲区：IO 线程逐行追加，按间隔节流返回快照，超长时裁掉前半保留尾部。
 *
 * <p>调用方拿到非空快照后自行切主线程刷新弹窗，避免每行输出都触发一次重组。
 */
internal class LogTail(
    private val maxChars: Int = 4000,
    private val trimChars: Int = 2000,
    private val intervalMs: Long = 100,
) {
    private val buffer = StringBuilder()
    private var lastUpdate = 0L

    /** 追加一行输出；距上次刷新不足间隔时返回 null。 */
    fun append(line: String): String? =
        synchronized(this) {
            buffer.append(line).append('\n')
            while (buffer.length > maxChars) buffer.delete(0, trimChars)
            val now = System.currentTimeMillis()
            if (now - lastUpdate < intervalMs) return null
            lastUpdate = now
            buffer.toString()
        }

    /** 当前日志全文（去除末尾换行）。 */
    fun text(): String = synchronized(this) { buffer.toString().trimEnd() }
}

/**
 * 合并失败信息与实时日志尾部：异常消息可能已包含命令完整输出，此时不再重复追加日志；
 * 仅当尾部不在消息中时才补在消息后面，保留独立的执行输出。
 */
internal fun mergeLogTail(
    message: String,
    tail: String,
): String {
    val base = message.trimEnd()
    val log = tail.trim()
    if (log.isEmpty()) return base
    if (base.contains(log)) return base
    return if (base.isEmpty()) log else base + "\n\n" + log
}
