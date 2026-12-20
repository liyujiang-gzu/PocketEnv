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
package cn.qqtheme.pocketenv.editor.ui

import android.view.View
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 底部滚动捷径：增量计算，以及非 Compose 宿主上的安全降级。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EditorScrollActionsTest {
    @Test
    fun `回顶回底的滚动增量`() {
        assertEquals(-120f, scrollDeltaTo(current = 120f, max = 900f, toEnd = false), 0f)
        assertEquals(780f, scrollDeltaTo(current = 120f, max = 900f, toEnd = true), 0f)
        assertEquals(0f, scrollDeltaTo(current = 0f, max = 0f, toEnd = true), 0f)
        assertEquals(0f, scrollDeltaTo(current = 0f, max = 0f, toEnd = false), 0f)
    }

    @Test
    fun `非 Compose 宿主取不到语义树时安全降级`() {
        val plainView = View(RuntimeEnvironment.getApplication())

        assertNull(findSemanticsOwner(plainView))
    }
}
