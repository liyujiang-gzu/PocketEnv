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
package cn.qqtheme.pocketenv.shared.util

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

/** 按 SDK 分档的能力判断与权限适配，集中在此避免各处内联系统版本逻辑；底层复用 AndroidX 适配。 */
object AndroidCompat {
    @JvmStatic
    fun supportsManagedExternalStorage(sdkInt: Int): Boolean = sdkInt >= 30

    @JvmStatic
    fun supportsForegroundServiceType(sdkInt: Int): Boolean = sdkInt >= 29

    @JvmStatic
    fun supportsSpecialForegroundService(sdkInt: Int): Boolean = sdkInt >= 34

    /** 通知权限分水岭：Android 13 (API 33) 起为运行时权限，更低版本无需申请。 */
    @JvmStatic
    fun supportsPostNotifications(sdkInt: Int): Boolean = sdkInt >= Build.VERSION_CODES.TIRAMISU

    /** Android 10 (API 29) 起支持低延迟 Wi-Fi 锁模式。 */
    @JvmStatic
    fun supportsLowLatencyWifi(sdkInt: Int): Boolean = sdkInt >= Build.VERSION_CODES.Q

    /** Android 12 (API 31) 起支持 Material You 动态取色。 */
    @JvmStatic
    fun supportsDynamicColor(sdkInt: Int): Boolean = sdkInt >= Build.VERSION_CODES.S

    /** Android 9 (API 28) 起可用 Application.getProcessName()。 */
    @JvmStatic
    fun supportsGetProcessName(sdkInt: Int): Boolean = sdkInt >= Build.VERSION_CODES.P

    /** Android 9 (API 28) 起长版本号可用 longVersionCode。 */
    @JvmStatic
    fun supportsLongVersionCode(sdkInt: Int): Boolean = sdkInt >= Build.VERSION_CODES.P

    /**
     * 请求「系统通知栏」运行时权限；仅 Android 13 (API 33) 起需要动态申请。
     * 方法内以 [supportsPostNotifications] 守卫，低版本不会触达，故抑制 InlinedApi。
     *
     * @return 是否已发出权限请求；false 表示已授权或低版本无需申请。
     */
    @SuppressLint("InlinedApi")
    @JvmStatic
    fun requestNotificationPermission(
        activity: Activity,
        requestCode: Int,
    ): Boolean {
        if (!supportsPostNotifications(Build.VERSION.SDK_INT)) return false
        if (ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        ActivityCompat.requestPermissions(
            activity,
            arrayOf(Manifest.permission.POST_NOTIFICATIONS),
            requestCode,
        )
        return true
    }

    /** 通知权限是否已授予；Android 13 以下默认已授予。方法内以 [supportsPostNotifications] 守卫，抑制 InlinedApi。 */
    @SuppressLint("InlinedApi")
    @JvmStatic
    fun notificationPermissionGranted(context: Context): Boolean {
        if (!supportsPostNotifications(Build.VERSION.SDK_INT)) return true
        return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    /**
     * 是否已授予「所有文件访问」：API 30 起才需要且可判断，更低版本视为未授予。
     * 方法内以 [supportsManagedExternalStorage] 守卫；Robolectric 下该 API 抛异常按未授予处理。
     */
    @SuppressLint("NewApi")
    @JvmStatic
    fun managedExternalStorageGranted(context: Context): Boolean {
        if (!supportsManagedExternalStorage(Build.VERSION.SDK_INT)) return false
        return try {
            Environment.isExternalStorageManager()
        } catch (error: RuntimeException) {
            false
        }
    }
}
