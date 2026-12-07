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
package dev.ubox.pocketenv.util

/** 按 SDK 分档的能力判断，集中在此避免各处内联数字。 */
object AndroidCompat {
    @JvmStatic
    fun supportsManagedExternalStorage(sdkInt: Int): Boolean = sdkInt >= 30

    @JvmStatic
    fun supportsForegroundServiceType(sdkInt: Int): Boolean = sdkInt >= 29

    @JvmStatic
    fun supportsSpecialForegroundService(sdkInt: Int): Boolean = sdkInt >= 34
}
