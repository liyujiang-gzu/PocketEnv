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
package dev.ubox.pocketenv.model

import android.content.Context
import dev.ubox.pocketenv.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** MirrorOption 的展示与匹配逻辑（label/dialogLabel/describe/describeByPrefix）。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MirrorOptionTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val tuna =
        MirrorOption(
            "tuna",
            R.string.mirror_tuna,
            "mirrors.tuna.tsinghua.edu.cn",
            "https://mirrors.tuna.tsinghua.edu.cn",
            "mirror",
        )
    private val options = arrayOf(tuna)

    @Test
    fun `标签取本地化文案`() {
        assertEquals(context.getString(R.string.mirror_tuna), tuna.label(context))
    }

    @Test
    fun `弹窗条目为名称换行域名`() {
        assertEquals(
            context.getString(R.string.mirror_tuna) + "\n" + tuna.detail,
            tuna.dialogLabel(context),
        )
    }

    @Test
    fun `describe 按包含匹配域名型源`() {
        assertEquals(
            context.getString(R.string.mirror_tuna) + " · " + tuna.detail,
            MirrorOption.describe(context, options, "https://mirrors.tuna.tsinghua.edu.cn/ubuntu"),
        )
    }

    @Test
    fun `describe 空值回退未知文案`() {
        assertEquals(
            context.getString(R.string.mirror_unknown),
            MirrorOption.describe(context, options, ""),
        )
    }

    @Test
    fun `describe 未匹配返回原值`() {
        assertEquals(
            "https://example.com/x",
            MirrorOption.describe(context, options, "https://example.com/x"),
        )
    }

    @Test
    fun `describeByPrefix 按前缀匹配 URL 型源`() {
        assertEquals(
            context.getString(R.string.mirror_tuna) + " · " + tuna.detail,
            MirrorOption.describeByPrefix(
                context,
                options,
                "https://mirrors.tuna.tsinghua.edu.cn",
                0,
            ),
        )
    }

    @Test
    fun `describeByPrefix 空值回退 fallback`() {
        assertEquals(
            context.getString(R.string.mirror_unknown),
            MirrorOption.describeByPrefix(context, options, "", R.string.mirror_unknown),
        )
    }

    @Test
    fun `describeByPrefix 未匹配返回原值`() {
        assertEquals(
            "https://example.com",
            MirrorOption.describeByPrefix(context, options, "https://example.com", 0),
        )
    }
}
