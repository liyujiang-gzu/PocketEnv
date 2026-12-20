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

import android.os.Looper
import org.junit.Assert.assertTrue
import org.robolectric.Shadows
import java.util.concurrent.TimeUnit

/** 轮询主 Looper 直到条件成立；供 Robolectric 测试等待协程/绑定的异步回调。 */
internal fun await(
    timeoutMs: Long = TimeUnit.SECONDS.toMillis(10),
    condition: () -> Boolean,
) {
    val looper = Shadows.shadowOf(Looper.getMainLooper())
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
        looper.idle()
        if (condition()) return
        Thread.sleep(10)
    }
    looper.idle()
    assertTrue("等待条件超时（${timeoutMs}ms）", condition())
}
