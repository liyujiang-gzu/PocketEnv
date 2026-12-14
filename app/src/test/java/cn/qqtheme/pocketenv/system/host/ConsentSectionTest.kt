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
package cn.qqtheme.pocketenv.system.host

import android.content.Context
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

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
    fun 隐私政策HTML可读且覆盖四必选() {
        val body = readAsset("privacy/privacy.html")
        assertTrue(body.isNotEmpty())
        val required = listOf("收集范围", "用途", "存储", "共享", "撤回同意")
        for (keyword in required) {
            assertTrue("隐私政策缺少关键词：$keyword", body.contains(keyword))
        }
        assertFalse("隐私政策正文不应是错误提示", body.contains("无法加载"))
    }

    @Test
    fun 用户服务协议HTML可读() {
        val body = readAsset("privacy/agreement.html")
        assertTrue(body.isNotEmpty())
        assertTrue("用户服务协议缺少标题", body.contains("口袋环境（PocketEnv）用户服务协议"))
        assertTrue("用户服务协议应改用「源码许可协议」", body.contains("源码许可协议"))
        assertFalse("用户服务协议正文不应是错误提示", body.contains("无法加载"))
    }

    @Test
    fun 文档URL指向存在的HTML资产() {
        for (url in listOf(ConsentSection.PRIVACY_URL, ConsentSection.AGREEMENT_URL)) {
            assertTrue("URL 应指向内置资产：$url", url.startsWith("file:///android_asset/"))
            val body = readAsset(url.removePrefix("file:///android_asset/"))
            assertTrue("资产内容不应为空：$url", body.isNotBlank())
        }
    }

    private fun readAsset(path: String): String =
        context.assets
            .open(path)
            .bufferedReader()
            .use { it.readText() }
}
