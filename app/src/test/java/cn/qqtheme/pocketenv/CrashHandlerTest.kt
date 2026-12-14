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

import cn.qqtheme.pocketenv.crash.handler.CrashHandler
import org.junit.Assert.assertTrue
import org.junit.Test

/** 崩溃信息格式：线程名、异常类型与堆栈来源。 */
class CrashHandlerTest {
    @Test
    fun `格式化包含线程异常与堆栈`() {
        val ex = RuntimeException("boom")
        val text = CrashHandler.format(Thread.currentThread(), ex)

        assertTrue(text.contains("线程: " + Thread.currentThread().name))
        assertTrue(text.contains("java.lang.RuntimeException: boom"))
        assertTrue(text.contains("CrashHandlerTest"))
    }
}
