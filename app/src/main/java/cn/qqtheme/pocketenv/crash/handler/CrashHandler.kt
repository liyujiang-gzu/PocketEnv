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
package cn.qqtheme.pocketenv.crash.handler

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.util.Log
import cn.qqtheme.pocketenv.crash.ui.CrashActivity
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.PrintWriter
import java.io.StringWriter
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import cn.qqtheme.pocketenv.shared.util.AndroidCompat

/**
 * 未捕获异常处理器：把崩溃现场写入应用私有目录，再拉起独立进程的崩溃页展示。
 *
 * <p>只接管主进程；崩溃页所在 `:crash` 进程不安装，避免崩溃页自身出错时递归。
 * 日志写在 `files/crash/last_crash.log`，崩溃页读取后可选重启或退出。
 */
class CrashHandler private constructor(
    private val appContext: Context,
    private val previous: Thread.UncaughtExceptionHandler?,
) : Thread.UncaughtExceptionHandler {
    override fun uncaughtException(
        thread: Thread,
        ex: Throwable,
    ) {
        var launched = false
        try {
            write(thread, ex)
            launchCrashActivity()
            launched = true
        } catch (t: Throwable) {
            Log.e(TAG, "崩溃处理失败，交回原处理器", t)
        }
        if (!launched && previous != null) {
            previous.uncaughtException(thread, ex)
            return
        }
        // 崩溃页在 :crash 进程，主进程可安全结束；不结束会留下半死状态
        Process.killProcess(Process.myPid())
        System.exit(10)
    }

    private fun write(
        thread: Thread,
        ex: Throwable,
    ) {
        val file = logFile(appContext)
        val dir = file.parentFile
        if (dir != null && !dir.exists() && !dir.mkdirs()) {
            throw IOException("无法创建崩溃日志目录: $dir")
        }
        val bytes = (header() + format(thread, ex)).toByteArray(StandardCharsets.UTF_8)
        FileOutputStream(file).use { out ->
            out.write(bytes)
            out.flush()
        }
    }

    private fun launchCrashActivity() {
        val intent = Intent(appContext, CrashActivity::class.java)
        intent.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK
                or Intent.FLAG_ACTIVITY_CLEAR_TASK
                or Intent.FLAG_ACTIVITY_NO_ANIMATION,
        )
        appContext.startActivity(intent)
    }

    /** 设备、系统与应用版本等环境信息，便于定位非代码问题。 */
    @Suppress("DEPRECATION")
    @SuppressLint("NewApi, InlinedApi")
    private fun header(): String {
        var version = "unknown"
        var code = 0L
        try {
            val info: PackageInfo =
                appContext.packageManager.getPackageInfo(appContext.packageName, 0)
            version = info.versionName ?: "unknown"
            code =
                if (AndroidCompat.supportsLongVersionCode(Build.VERSION.SDK_INT)) {
                    info.longVersionCode
                } else {
                    info.versionCode.toLong()
                }
        } catch (ignored: PackageManager.NameNotFoundException) {
            // 读取版本失败不影响崩溃信息主体
        }
        return "时间: " + SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()) + "\n" +
            "设备: " + Build.MANUFACTURER + " " + Build.MODEL + "\n" +
            "系统: Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")\n" +
            "应用: " + appContext.packageName + " " + version + " (" + code + ")\n" +
            "进程: " + processName(appContext) + "\n"
    }

    companion object {
        private const val TAG = "PocketEnvCrash"
        private const val CRASH_DIR = "crash"
        private const val CRASH_FILE = "last_crash.log"
        private const val CRASH_PROCESS_SUFFIX = ":crash"

        /** 安装到当前进程；重复安装或位于崩溃页进程时直接跳过。 */
        @JvmStatic
        fun install(app: Application) {
            if (isCrashProcess(app)) return

            val old = Thread.getDefaultUncaughtExceptionHandler()
            val pkg = app.packageName
            if (old != null && old.javaClass.name.startsWith(pkg)) {
                Log.e(TAG, "已经安装过崩溃捕获，跳过")
                return
            }
            if (old != null && !old.javaClass.name.startsWith("com.android.internal.os")) {
                Log.w(TAG, "检测到其他 UncaughtExceptionHandler，本处理器将接管，原处理器不再被调用")
            }
            Thread.setDefaultUncaughtExceptionHandler(CrashHandler(app, old))
            Log.i(TAG, "崩溃捕获已安装")
        }

        /** 崩溃日志文件；崩溃页用同一路径读取。 */
        @JvmStatic
        fun logFile(context: Context): File = File(File(context.filesDir, CRASH_DIR), CRASH_FILE)

        /** 线程与堆栈信息；抽成包内静态方法便于单测。 */
        @JvmStatic
        fun format(
            thread: Thread,
            ex: Throwable,
        ): String {
            val sw = StringWriter()
            val pw = PrintWriter(sw)
            pw.println("线程: " + thread.name)
            pw.println("异常: " + ex)
            pw.println()
            ex.printStackTrace(pw)
            pw.flush()
            return sw.toString()
        }

        private fun isCrashProcess(context: Context): Boolean = processName(context).endsWith(CRASH_PROCESS_SUFFIX)

        /**
         * 当前进程名。API 28+ 用系统 API；更低版本读 `/proc/self/cmdline`，
         * 避免依赖隐藏 API。
         */
        @SuppressLint("NewApi, InlinedApi")
        private fun processName(context: Context): String {
            if (AndroidCompat.supportsGetProcessName(Build.VERSION.SDK_INT)) {
                return Application.getProcessName()
            }
            try {
                FileInputStream("/proc/self/cmdline").use { input ->
                    val buf = ByteArray(256)
                    val n = input.read(buf)
                    if (n > 0) {
                        var end = 0
                        while (end < n && buf[end] != 0.toByte()) end++
                        return String(buf, 0, end, StandardCharsets.UTF_8)
                    }
                }
            } catch (ignored: IOException) {
                // 读取失败时回退到包名，仅影响日志中的进程字段
            }
            return context.packageName
        }
    }
}
