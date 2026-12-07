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

import android.app.Activity
import android.util.Log
import android.widget.Toast
import dev.ubox.pocketenv.R
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future

/** 后台任务的统一入口：共享线程池 + 主线程回调，避免散落各处的裸 new Thread。 */
object Async {
    private const val TAG = "PocketEnv"
    private val EXECUTOR: ExecutorService =
        Executors.newCachedThreadPool { task ->
            Thread(task, "ubox-background").apply { isDaemon = true }
        }

    /**
     * 在共享线程池执行后台任务，返回可用于取消的 Future。
     * 任务运行期间线程名改为 [threadName]，便于日志定位。
     */
    @JvmStatic
    fun background(
        threadName: String,
        task: Runnable,
    ): Future<*> =
        EXECUTOR.submit {
            val current = Thread.currentThread()
            val previous = current.name
            current.name = threadName
            try {
                task.run()
            } catch (error: RuntimeException) {
                Log.e(TAG, "$threadName failed", error)
            } finally {
                current.name = previous
            }
        }

    /**
     * 在后台执行任务，结束后在 UI 线程回调。
     * 异常不会静默：记录日志并交给 onError（默认经 Snackbar 提示，非 Snackable 环境回退 Toast）。
     * Activity 已销毁或正在结束时丢弃回调，避免悬空引用。
     */
    @JvmStatic
    fun <T> run(
        activity: Activity,
        threadName: String,
        task: Task<T>,
        onDone: Callback<T>,
        onError: Callback<Exception>?,
    ): Future<*> =
        background(
            threadName,
            Runnable {
                var result: T
                try {
                    result = task.run()
                } catch (error: Exception) {
                    Log.e(TAG, "$threadName failed", error)
                    val handler: Callback<Exception> =
                        onError ?: Callback { e ->
                            val message = activity.getString(R.string.async_operation_failed, e.message)
                            if (activity is Snackable) {
                                activity.snackbar().show(message, true)
                            } else {
                                Toast.makeText(activity, message, Toast.LENGTH_LONG).show()
                            }
                        }
                    post(activity, Runnable { handler.run(error) })
                    return@Runnable
                }
                post(activity, Runnable { onDone.run(result) })
            },
        )

    /** 无返回值的便捷重载。 */
    @JvmStatic
    fun run(
        activity: Activity,
        threadName: String,
        task: BlockingTask,
        onDone: Runnable,
        onError: Callback<Exception>?,
    ): Future<*> =
        run(
            activity,
            threadName,
            Task {
                task.run()
                null
            },
            Callback { onDone.run() },
            onError,
        )

    /** 回主线程执行；Activity 已销毁或正在结束时直接丢弃。 */
    private fun post(
        activity: Activity,
        action: Runnable,
    ) {
        if (activity.isFinishing || activity.isDestroyed) return
        activity.runOnUiThread {
            if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
            action.run()
        }
    }

    fun interface Task<T> {
        @Throws(Exception::class)
        fun run(): T
    }

    fun interface BlockingTask {
        @Throws(Exception::class)
        fun run()
    }

    fun interface Callback<T> {
        fun run(value: T)
    }
}
