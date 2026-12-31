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

import android.content.Context
import cn.qqtheme.pocketenv.settings.ui.LicenseSection
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 许可数据源：清单来自 assets，详情正文按组件名组装。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LicenseSectionTest {
    /** 木兰宽松许可证全文远大于该阈值，用于区分「加载成功」与「加载失败的兜底文案」。 */
    private val appLicenseMinLength = 1000

    private val context: Context = RuntimeEnvironment.getApplication()
    private val section = LicenseSection(context)

    @Test
    fun `首次访问从资产加载许可清单`() {
        assertNull(section.loadError())
        assertFalse(section.components().isEmpty())
        assertTrue(section.components()[0].name.isNotEmpty())
    }

    @Test
    fun `组件详情包含许可与全文`() {
        val first = section.components()[0]

        val body = section.componentBody(first.name)

        assertTrue(body.contains(first.license))
        if (first.licenseFile != null) {
            assertTrue(body.contains(context.getString(R.string.third_party_fulltext_header)))
        }
    }

    @Test
    fun `APP 许可正文来自随包资产`() {
        val body = section.appLicenseBody()

        assertNotNull(body)
        assertTrue(body.length > appLicenseMinLength)
        assertFalse(body.startsWith(context.getString(R.string.settings_app_license_load_failed, "")))
    }

    @Test
    fun `GPL 组件详情展示对应源码链接`() {
        val proot = section.components().first { it.license == "GPL-2.0" }

        val body = section.componentBody(proot.name)

        assertNotNull(proot.sourceUrl)
        assertTrue(body.contains(context.getString(R.string.third_party_source_line)))
        assertTrue(body.contains(proot.sourceUrl!!))
    }

    @Test
    fun `未知组件给出待核实提示`() {
        assertTrue(
            section
                .componentBody("不存在的组件")
                .contains(context.getString(R.string.third_party_unknown_license)),
        )
    }
}
