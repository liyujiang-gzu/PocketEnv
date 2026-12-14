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
package cn.qqtheme.pocketenv.terminal.repository

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** CommandStore 的 DataStore 持久化行为（Robolectric 提供 Android Context）。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CommandStoreRobolectricTest {
    private lateinit var store: CommandStore

    @Before
    fun setUp() {
        // DataStore 在同一测试类内跨方法共享，每方法前清空以隔离
        store = CommandStore(RuntimeEnvironment.getApplication())
        runBlocking { store.clear() }
    }

    @Test
    fun `初始命令列表为空`() {
        assertTrue(runBlocking { store.load() }.isEmpty())
    }

    @Test
    fun `保存后可原样读回`() {
        runBlocking {
            store.save(listOf("ls", "cd ~/work/PocketEnv"))
            assertEquals(listOf("ls", "cd ~/work/PocketEnv"), store.load())
        }
    }

    @Test
    fun `保存空列表清空已有命令`() {
        runBlocking {
            store.save(listOf("a"))
            store.save(listOf())
            assertTrue(store.load().isEmpty())
        }
    }
}
