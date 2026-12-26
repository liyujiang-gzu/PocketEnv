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
package cn.qqtheme.pocketenv.editor

import io.github.rosemoe.sora.widget.layout.AbstractLayout
import java.util.concurrent.ThreadPoolExecutor

/**
 * 等待 sora 异步行布局完成。
 *
 * <p>sora 的 `LineBreakLayout.measureAllLines` 把各行宽度测量提交到静态线程池，
 * 未完成时调用 `CodeEditor.commitText` 会在 `afterInsert` 访问空的 `inlineElementsWidths`
 * 而抛 `ArrayIndexOutOfBoundsException`。测试在编辑前先等线程池空闲，消除竞态。
 */
internal fun awaitSoraLayoutIdle(timeoutMs: Long = 3_000) {
    val field = AbstractLayout::class.java.getDeclaredField("executor").apply { isAccessible = true }
    val executor = field.get(null) as ThreadPoolExecutor
    val deadline = System.currentTimeMillis() + timeoutMs
    while ((executor.activeCount > 0 || !executor.queue.isEmpty()) && System.currentTimeMillis() < deadline) {
        Thread.sleep(2)
    }
    check(executor.activeCount == 0 && executor.queue.isEmpty()) {
        "sora 布局线程池未在 ${timeoutMs}ms 内完成（active=${executor.activeCount}）"
    }
}
