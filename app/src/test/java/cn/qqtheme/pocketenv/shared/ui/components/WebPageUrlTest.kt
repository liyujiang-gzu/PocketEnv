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
package cn.qqtheme.pocketenv.shared.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 地址栏输入规范化：只放行 http/https，避免把 javascript:/file: 等协议交给 WebView。 */
class WebPageUrlTest {
    @Test
    fun 无协议补全为https() {
        assertEquals("https://example.com", normalizeHttpUrl("example.com"))
        assertEquals("https://example.com/a/b?x=1", normalizeHttpUrl("example.com/a/b?x=1"))
    }

    @Test
    fun 已带协议保持原样() {
        assertEquals("http://example.com", normalizeHttpUrl("http://example.com"))
        assertEquals("HTTPS://example.com", normalizeHttpUrl("HTTPS://example.com"))
    }

    @Test
    fun 空白与空串返回空() {
        assertNull(normalizeHttpUrl(""))
        assertNull(normalizeHttpUrl("   "))
        assertNull(normalizeHttpUrl("example.com/a b"))
    }

    @Test
    fun 非http协议返回空() {
        assertNull(normalizeHttpUrl("ftp://example.com"))
        assertNull(normalizeHttpUrl("file:///android_asset/privacy/privacy.html"))
        assertNull(normalizeHttpUrl("javascript:alert(1)"))
        assertNull(normalizeHttpUrl("mailto:1032694760@qq.com"))
    }

    @Test
    fun 缺少主机返回空() {
        assertNull(normalizeHttpUrl("http://"))
        assertNull(normalizeHttpUrl("https:///path"))
    }

    @Test
    fun 主机端口视为合法地址() {
        assertEquals("https://localhost:8080", normalizeHttpUrl("localhost:8080"))
    }
}
