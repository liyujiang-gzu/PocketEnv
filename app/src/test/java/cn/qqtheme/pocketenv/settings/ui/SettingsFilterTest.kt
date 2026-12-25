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
package cn.qqtheme.pocketenv.settings.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsFilterTest {
    private val node = FilterCard("node", "Node.js", "JavaScript 运行时", listOf("node", "npm"))
    private val section = "语言运行时"

    @Test
    fun `空白关键词匹配全部`() {
        assertTrue(SettingsFilter.matches("   ", node, section))
    }

    @Test
    fun `命中条目名忽略大小写`() {
        assertTrue(SettingsFilter.matches("NODE", node, section))
    }

    @Test
    fun `命中简介`() {
        assertTrue(SettingsFilter.matches("JavaScript", node, section))
    }

    @Test
    fun `命中分区名`() {
        assertTrue(SettingsFilter.matches("语言运行时", node, section))
    }

    @Test
    fun `命中条目id`() {
        assertTrue(SettingsFilter.matches("npm", node, section))
    }

    @Test
    fun `无命中返回false`() {
        assertFalse(SettingsFilter.matches("mysql", node, section))
    }

    @Test
    fun `关键词前后空白忽略`() {
        assertTrue(SettingsFilter.matches("  npm  ", node, section))
    }
}
