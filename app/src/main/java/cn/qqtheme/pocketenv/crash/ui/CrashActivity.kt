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
package cn.qqtheme.pocketenv.crash.ui

import android.content.Intent
import android.os.Bundle
import android.os.Process
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import cn.qqtheme.pocketenv.crash.handler.CrashHandler
import cn.qqtheme.pocketenv.shared.util.Io
import cn.qqtheme.pocketenv.system.host.MainActivity
import cn.qqtheme.pocketenv.system.host.enablePocketEdgeToEdge
import java.io.FileInputStream
import java.io.IOException

/**
 * 崩溃展示页：运行在独立的 `:crash` 进程，主进程崩溃结束后仍可展示日志。
 *
 * <p>提供「重启应用」与「退出」；返回键等同退出。日志由 [CrashHandler] 写入。
 */
class CrashActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enablePocketEdgeToEdge()
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    leave()
                }
            },
        )
        showCrashCompose(readLog(), Runnable { restart() }, Runnable { leave() })
    }

    private fun readLog(): String {
        val file = CrashHandler.logFile(this)
        try {
            FileInputStream(file).use { input ->
                return Io.decodeUtf8(Io.readAllBytes(input))
            }
        } catch (error: IOException) {
            return "无法读取崩溃日志：$error"
        }
    }

    private fun restart() {
        val intent = Intent(this, MainActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        startActivity(intent)
        leave()
    }

    /** 结束崩溃页进程；主进程已在捕获时结束。 */
    private fun leave() {
        finishAndRemoveTask()
        Process.killProcess(Process.myPid())
        System.exit(0)
    }
}
