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

import android.webkit.WebSettings
import cn.qqtheme.pocketenv.shared.state.OfficialSite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 文档阅读页与内置浏览器页判定：按查询参数 app/embed 区分，与站点隐藏导航脚本口径一致。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WebPageDocUrlTest {
    @Test
    fun 隐私与协议页带app查询参数视为文档页() {
        assertTrue(isAppDocUrl("https://pocketenv.qqtheme.cn/privacy.html?app=1"))
        assertTrue(isAppDocUrl("https://pocketenv.qqtheme.cn/agreement.html?app=1"))
        assertTrue(isAppDocUrl("https://pocketenv.qqtheme.cn/privacy.html?lang=zh&app=1"))
    }

    @Test
    fun 普通网页不带标记视为浏览器页() {
        assertFalse(isAppDocUrl("https://pocketenv.qqtheme.cn/"))
        assertFalse(isAppDocUrl("https://pocketenv.qqtheme.cn/privacy.html"))
        // 子串出现在路径而非查询参数时不应误判
        assertFalse(isAppDocUrl("https://example.com/app=1"))
        assertFalse(isAppDocUrl("https://example.com/?foo=app=1"))
    }

    @Test
    fun 带embed标记的页面按内置浏览器打开() {
        assertTrue(isEmbedBrowserUrl("https://pocketenv.qqtheme.cn/index.html?app=1&embed=1"))
        assertTrue(isEmbedBrowserUrl("https://pocketenv.qqtheme.cn/professional.html?embed=1"))
        assertFalse(isEmbedBrowserUrl("https://pocketenv.qqtheme.cn/privacy.html?app=1"))
        // 子串出现在路径或其它参数值时不应误判
        assertFalse(isEmbedBrowserUrl("https://example.com/embed=1"))
        assertFalse(isEmbedBrowserUrl("https://example.com/?foo=embed=1"))
        // 同时带 app=1 与 embed=1 时以 embed=1 为准，走内置浏览器
        assertFalse(isAppDocUrl("https://pocketenv.qqtheme.cn/index.html?app=1&embed=1"))
        assertTrue(isAppDocUrl("https://pocketenv.qqtheme.cn/privacy.html?app=1"))
    }

    @Test
    fun 隐私与协议页不带embed参数其余站点入口都带() {
        for (raw in listOf(OfficialSite.PRIVACY_URL, OfficialSite.AGREEMENT_URL)) {
            assertFalse(raw, raw.contains("embed=1"))
            assertTrue(raw, raw.contains("app=1"))
        }
        for (raw in listOf(OfficialSite.HOME_URL, OfficialSite.PRO_URL, OfficialSite.DESKTOP_URL)) {
            assertTrue(raw, raw.contains("app=1"))
            assertTrue(raw, raw.contains("embed=1"))
        }
    }

    @Test
    fun 隐私与协议页路径识别() {
        assertTrue(isLegalDocUrl("https://pocketenv.qqtheme.cn/privacy.html?app=1"))
        assertTrue(isLegalDocUrl("https://pocketenv.qqtheme.cn/agreement.html?app=1&embed=1"))
        assertFalse(isLegalDocUrl("https://pocketenv.qqtheme.cn/index.html?app=1&embed=1"))
        assertFalse(isLegalDocUrl("https://example.com/privacy.html"))
        assertFalse(isLegalDocUrl(""))
    }

    @Test
    fun 非法URL安全降级为非文档页() {
        assertFalse(isAppDocUrl(""))
        assertFalse(isAppDocUrl("not a url"))
    }

    @Test
    fun 官网地址按界面深浅与语言补参数() {
        assertEquals(
            "https://pocketenv.qqtheme.cn/?theme=light&lang=zh",
            siteUrl("https://pocketenv.qqtheme.cn", dark = false, lang = "zh"),
        )
        assertEquals(
            "https://pocketenv.qqtheme.cn/privacy.html?app=1&theme=dark&lang=en",
            siteUrl("https://pocketenv.qqtheme.cn/privacy.html?app=1", dark = true, lang = "en"),
        )
    }

    @Test
    fun 关于页三个版本入口都带app与embed主题语言参数() {
        for (raw in listOf(OfficialSite.HOME_URL, OfficialSite.PRO_URL, OfficialSite.DESKTOP_URL)) {
            val url = siteUrl(raw, dark = true, lang = "zh")
            assertTrue(url, url.contains("app=1"))
            assertTrue(url, url.contains("embed=1"))
            assertTrue(url, url.contains("theme=dark"))
            assertTrue(url, url.contains("lang=zh"))
        }
    }

    @Test
    fun 内置浏览器站内导航保留app与embed参数() {
        assertEquals(
            "https://pocketenv.qqtheme.cn/professional.html?theme=light&lang=zh&app=1&embed=1",
            siteUrl(
                "https://pocketenv.qqtheme.cn/professional.html",
                dark = false,
                lang = "zh",
                embedded = true,
                embed = true,
            ),
        )
    }

    @Test
    fun 隐私与协议页移除embed参数回到纯净阅读() {
        assertEquals(
            "https://pocketenv.qqtheme.cn/privacy.html?theme=light&lang=zh&app=1",
            siteUrl(
                "https://pocketenv.qqtheme.cn/privacy.html?app=1&embed=1",
                dark = false,
                lang = "zh",
                embedded = true,
                embed = false,
            ),
        )
    }

    @Test
    fun 已有主题与语言参数被替换而不是叠加() {
        assertEquals(
            "https://pocketenv.qqtheme.cn/agreement.html?app=1&theme=light&lang=zh",
            siteUrl("https://pocketenv.qqtheme.cn/agreement.html?theme=dark&lang=en&app=1", dark = false, lang = "zh"),
        )
    }

    @Test
    fun 内嵌页同域导航补app参数并保留主题语言() {
        // 应用主页内点隐私/协议等子页：保持纯净阅读（app=1），并带上 theme+lang
        assertEquals(
            "https://pocketenv.qqtheme.cn/privacy.html?theme=light&lang=zh&app=1",
            siteUrl("https://pocketenv.qqtheme.cn/privacy.html", dark = false, lang = "zh", embedded = true),
        )
    }

    @Test
    fun 非官网地址与非法地址原样返回() {
        assertEquals("https://example.com/a?b=1", siteUrl("https://example.com/a?b=1", dark = false, lang = "zh"))
        assertEquals("not a url", siteUrl("not a url", dark = true, lang = "en"))
    }

    @Test
    fun 官网地址禁用缓存其余走默认() {
        // 缓存策略按页面开始时的 URL 决定，返回/前进/重定向都走同一判定
        assertEquals(WebSettings.LOAD_NO_CACHE, cacheModeFor("https://pocketenv.qqtheme.cn/privacy.html?app=1&theme=light"))
        assertEquals(WebSettings.LOAD_NO_CACHE, cacheModeFor("https://pocketenv.qqtheme.cn/"))
        assertEquals(WebSettings.LOAD_DEFAULT, cacheModeFor("https://example.com/a"))
        assertEquals(WebSettings.LOAD_DEFAULT, cacheModeFor(""))
    }

    @Test
    fun 主题脚本只改文档主题属性() {
        assertTrue(themeScript(dark = true).contains("data-theme"))
        assertTrue(themeScript(dark = true).contains("'dark'"))
        assertTrue(themeScript(dark = false).contains("'light'"))
    }

    @Test
    fun 官网判定只认自有域名() {
        // 官网静态页要禁缓存，判定不能靠子串，否则被伪造域名绕过
        assertTrue(isOfficialSite("https://pocketenv.qqtheme.cn"))
        assertTrue(isOfficialSite("https://pocketenv.qqtheme.cn/privacy.html?app=1&theme=light"))
        assertTrue(isOfficialSite("https://POCKETENV.QQTHEME.CN/"))
        assertFalse(isOfficialSite("https://example.com"))
        assertFalse(isOfficialSite("https://pocketenv.qqtheme.cn.evil.com/"))
        assertFalse(isOfficialSite(""))
        assertFalse(isOfficialSite("not a url"))
    }
}
