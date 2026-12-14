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

import android.os.Looper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

/**
 * 回归：DataStore 写入不得把调用方调度器（如 Main）带入单写 actor。
 *
 * <p>DataStore 的写 transform 在调用方协程上下文执行；单消费者 actor 会等待它返回。
 * 若从主线程发起写而主 Looper 处于 PAUSED（Robolectric 默认），该续体不恢复，写槽被占住，
 * 后续任意写永久排队。修复前本用例在 [withTimeoutOrNull] 超时后返回 null（失败而非挂起）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@LooperMode(LooperMode.Mode.PAUSED)
class PrefsDispatchTest {
    private val app = RuntimeEnvironment.getApplication()
    private val prefs = Prefs(app)

    @Before
    fun clear() {
        runBlocking { prefs.clear() }
    }

    @Test
    fun `主线程发起的写不会永久占住 DataStore 单写槽`() {
        // 确保 launch 在 Main.immediate 上内联执行，否则用例可能静默假通过。
        assertSame(Looper.getMainLooper().thread, Thread.currentThread())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        try {
            // fire-and-forget：模拟 viewModelScope.launch 在主线程发起写，不 await。
            scope.launch { prefs.putString(prefs.workspace, "main") }
            // 修复前第一条写占住写槽，这里会超时返回 null；修复后应在 IO 上完成。
            val done =
                runBlocking {
                    withTimeoutOrNull(2_000) { prefs.putString(prefs.genImageBase, "io") }
                }
            assertNotNull("主线程发起的写占住了 DataStore 单写槽", done)
            assertEquals("io", runBlocking { prefs.string(prefs.genImageBase) })
        } finally {
            scope.cancel()
        }
    }
}
