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
package dev.ubox.pocketenv.util

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** CommandStore 的 SharedPreferences 持久化行为（Robolectric 提供 Android Context）。 */
@RunWith(RobolectricTestRunner::class)
// 环境 JVM 为 Java 17，Robolectric 测 SDK 36 需要 Java 21；SharedPreferences 行为与 SDK 无关，限定 35 即可
@Config(sdk = [35])
class CommandStoreRobolectricTest {
    private lateinit var store: CommandStore

    @Before
    fun setUp() {
        store = CommandStore(RuntimeEnvironment.getApplication())
    }

    @Test
    fun `初始命令列表为空`() {
        assertTrue(store.load().isEmpty())
    }

    @Test
    fun `保存后可原样读回`() {
        store.save(listOf("ls", "cd ~/work/PocketEnv"))
        assertEquals(listOf("ls", "cd ~/work/PocketEnv"), store.load())
    }

    @Test
    fun `保存空列表清空已有命令`() {
        store.save(listOf("a"))
        store.save(listOf())
        assertTrue(store.load().isEmpty())
    }

    @Test
    fun `坏持久化数据回退为空`() {
        // 用真实键写入坏数据，避免复制常量导致改名后测试假绿
        RuntimeEnvironment
            .getApplication()
            .getSharedPreferences(CommandStore.PREF, Context.MODE_PRIVATE)
            .edit()
            .putString(CommandStore.KEY, "[\"a\", bad]")
            .commit()
        assertTrue(store.load().isEmpty())
    }
}
