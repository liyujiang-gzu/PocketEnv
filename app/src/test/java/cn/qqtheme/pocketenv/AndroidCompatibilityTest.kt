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

import cn.qqtheme.pocketenv.shared.util.AndroidCompat
import cn.qqtheme.pocketenv.shared.util.Io
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 各 API 分级能力开关与 UTF-8 解码。 */
class AndroidCompatibilityTest {
    @Test
    fun `管理全部存储权限只在 API30 及以上可用`() {
        assertFalse(AndroidCompat.supportsManagedExternalStorage(29))
        assertTrue(AndroidCompat.supportsManagedExternalStorage(30))
    }

    @Test
    fun `特殊前台服务类型只在 API34 及以上可用`() {
        assertFalse(AndroidCompat.supportsSpecialForegroundService(33))
        assertTrue(AndroidCompat.supportsSpecialForegroundService(34))
    }

    @Test
    fun `三参数前台服务只在 API29 及以上可用`() {
        assertFalse(AndroidCompat.supportsForegroundServiceType(28))
        assertTrue(AndroidCompat.supportsForegroundServiceType(29))
    }

    @Test
    fun `通知权限申请只在 API33 及以上需要`() {
        assertFalse(AndroidCompat.supportsPostNotifications(32))
        assertTrue(AndroidCompat.supportsPostNotifications(33))
    }

    @Test
    fun `低延迟 Wi-Fi 锁模式只在 API29 及以上可用`() {
        assertFalse(AndroidCompat.supportsLowLatencyWifi(28))
        assertTrue(AndroidCompat.supportsLowLatencyWifi(29))
    }

    @Test
    fun `Material You 动态取色只在 API31 及以上可用`() {
        assertFalse(AndroidCompat.supportsDynamicColor(30))
        assertTrue(AndroidCompat.supportsDynamicColor(31))
    }

    @Test
    fun `getProcessName 只在 API28 及以上可用`() {
        assertFalse(AndroidCompat.supportsGetProcessName(27))
        assertTrue(AndroidCompat.supportsGetProcessName(28))
    }

    @Test
    fun `长版本号只在 API28 及以上可用`() {
        assertFalse(AndroidCompat.supportsLongVersionCode(27))
        assertTrue(AndroidCompat.supportsLongVersionCode(28))
    }

    @Test
    fun `UTF8 解码支持中文和所有支持的 Android 版本`() {
        assertEquals(
            "中文",
            Io.decodeUtf8(byteArrayOf(-28, -72, -83, -26, -106, -121)),
        )
    }
}
