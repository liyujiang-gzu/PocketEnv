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
package dev.ubox.pocketenv.ui

import android.content.Context
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito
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
    fun 隐私政策正文可读且覆盖四必选() {
        val body = ConsentSection.privacyBody(context)
        assertTrue(body.isNotEmpty())
        val required = listOf("收集范围", "用途", "存储", "共享", "撤回同意")
        for (keyword in required) {
            assertTrue("隐私政策缺少关键词：$keyword", body.contains(keyword))
        }
        assertFalse("隐私政策正文不应是错误提示", body.contains("无法加载"))
    }

    @Test
    fun 用户协议正文可读() {
        val body = ConsentSection.agreementBody(context)
        assertTrue(body.isNotEmpty())
        assertTrue("用户协议缺少标题", body.contains("# 口袋环境（PocketEnv）用户协议"))
        assertFalse("用户协议正文不应是错误提示", body.contains("无法加载"))
    }

    @Test
    fun 隐私政策读取失败返回提示文本() {
        val failing = Mockito.mock(Context::class.java)
        val body = ConsentSection.privacyBody(failing)
        assertTrue("读取失败应返回提示，实际：$body", body.contains("无法加载隐私政策"))
    }

    @Test
    fun 用户协议读取失败返回提示文本() {
        val failing = Mockito.mock(Context::class.java)
        val body = ConsentSection.agreementBody(failing)
        assertTrue("读取失败应返回提示，实际：$body", body.contains("无法加载用户协议"))
    }
}
