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
package cn.qqtheme.pocketenv.shared.state

import android.content.Context
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ConsentSectionTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Before
    fun resetConsent() {
        runBlocking { ConsentSection.setConsentGranted(context, false) }
    }

    @Test
    fun 未同意时needsConsent为true() {
        assertTrue(ConsentSection.needsConsent())
        assertFalse(ConsentSection.consentGranted())
    }

    @Test
    fun 同意后不再需要() {
        runBlocking { ConsentSection.setConsentGranted(context, true) }
        assertFalse(ConsentSection.needsConsent())
        assertTrue(ConsentSection.consentGranted())
    }

    @Test
    fun 官网隐私政策覆盖四必选() {
        val body = siteHtml("privacy.html")
        val required = listOf("收集范围", "用途", "存储", "共享", "撤回同意")
        for (keyword in required) {
            assertTrue("隐私政策缺少关键词：$keyword", body.contains(keyword))
        }
        assertFalse("隐私政策正文不应是错误提示", body.contains("无法加载"))
    }

    @Test
    fun 官网用户服务协议可读() {
        val body = siteHtml("agreement.html")
        assertTrue("用户服务协议缺少标题", body.contains("口袋环境（PocketEnv）用户服务协议"))
        assertTrue("用户服务协议应改用「源码许可协议」", body.contains("源码许可协议"))
        assertFalse("用户服务协议正文不应是错误提示", body.contains("无法加载"))
    }

    @Test
    fun 文档URL指向官网隐私与协议页() {
        assertEquals("https://pocketenv.qqtheme.cn/privacy.html?app=1", ConsentSection.PRIVACY_URL)
        assertEquals("https://pocketenv.qqtheme.cn/agreement.html?app=1", ConsentSection.AGREEMENT_URL)
    }

    /**
     * 读取官网正文的部署静态页：隐私政策与用户服务协议正文由 Vue 组件经 SSG
     * 预渲染进构建产物 `site/dist/<name>`（即部署到 https://pocketenv.qqtheme.cn/ 的
     * 静态页），单测据此断言正文必需内容，与 App 内加载的
     * [ConsentSection.PRIVACY_URL] / [ConsentSection.AGREEMENT_URL] 一致。
     *
     * 单测工作目录是模块目录（`app/`），逐级向上找 `site/dist/<name>`，避免写死相对层级；
     * 运行前需先构建 site（`cd site && npm run build`）。
     */
    private fun siteHtml(name: String): String {
        var dir: File? = File(requireNotNull(System.getProperty("user.dir")) { "缺少 user.dir" }).absoluteFile
        while (dir != null) {
            val file = File(dir, "site/dist/$name")
            if (file.isFile) return file.readText()
            dir = dir.parentFile
        }
        throw AssertionError("找不到 site/dist/$name，单测工作目录应位于仓库内；请先构建 site（cd site && npm run build）")
    }
}
