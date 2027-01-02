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
package cn.qqtheme.pocketenv.project.ui

import android.app.Application
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.viewModelScope
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.runtime.container.Rootfs
import cn.qqtheme.pocketenv.runtime.container.RootfsArchive
import cn.qqtheme.pocketenv.runtime.container.RootfsDownloader
import cn.qqtheme.pocketenv.shared.state.InstallPhase
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

// 项目台安装：rootfs 下载/解压进度与速度估算。按域拆自 ProjectViewModel（扩展函数）。

/** 下载并解压 Ubuntu rootfs；customUrl 非空时优先使用自定义地址。 */
fun ProjectViewModel.install(
    rootfs: Rootfs,
    sourceIndex: Int,
    customUrl: String,
    customSha256: String,
) {
    val app = getApplication<Application>()
    val sourceOrder = installUi.speedTestState.sourceOrder
    installUi.phase = InstallPhase.RUNNING
    installUi.speedTestState.speedTesting = false
    installUi.indeterminate = false
    installUi.status = app.getString(R.string.project_preparing_download)
    installUi.progress = 0f
    lastDone = 0
    lastTimeMs = 0
    lastSpeed = 0
    installUi.downloadDone = 0
    installUi.downloadTotal = -1
    installUi.speedBytes = 0
    installUi.etaSeconds = -1
    viewModelScope.launch {
        try {
            withContext(Dispatchers.IO) {
                val tarball =
                    RootfsDownloader(app).download(
                        sourceIndex,
                        customUrl,
                        customSha256,
                        sourceOrder = sourceOrder,
                        onAttempt = { name ->
                            // 下载源可能回退到下一个镜像：状态文案跟随实际使用的源
                            postToMain {
                                installUi.speedTestState.sourceName = name
                                installUi.status =
                                    if (name.isBlank()) {
                                        app.getString(R.string.project_rootfs_downloading)
                                    } else {
                                        app.getString(R.string.project_rootfs_downloading_from, name)
                                    }
                            }
                        },
                        progress =
                            RootfsDownloader.Progress { done, total ->
                                postToMain {
                                    installUi.progress =
                                        if (total > 0) done.toFloat() / total else 0f
                                    installUi.indeterminate = total <= 0
                                    installUi.downloadDone = done
                                    installUi.downloadTotal = total
                                    updateDownloadSpeed(done)
                                }
                            },
                    )
                rootfs.install(
                    app,
                    tarball,
                    Rootfs.Progress { stage, done, total ->
                        postToMain {
                            installUi.status = stage
                            installUi.progress =
                                if (total > 0) done.toFloat() / total else 0f
                        }
                    },
                )
                if (RootfsArchive(app).export() == null) {
                    SnackbarManager.warning(app.getString(R.string.project_rootfs_export_failed))
                }
            }
            if (!viewModelScope.isActive) return@launch
            try {
                rootfs.markSetupPending()
            } catch (error: IOException) {
                Log.w(ProjectViewModel.TAG, "写入初始化标记失败", error)
            }
            installUi.indeterminate = false
            installUi.progress = 0f
            installUi.status = ""
            installUi.phase = InstallPhase.PERMISSIONS
            onInstalled?.invoke()
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            if (!viewModelScope.isActive) return@launch
            installUi.failedFrom = InstallPhase.SOURCE
            installUi.phase = InstallPhase.FAILED
            installUi.indeterminate = false
            installUi.status = app.getString(R.string.project_install_failed, error.message)
        }
    }
}

/** 根据两次进度回调的字节差与时间差估算下载速度（指数平滑），并换算预计剩余秒数。 */
private fun ProjectViewModel.updateDownloadSpeed(done: Long) {
    val now = SystemClock.elapsedRealtime()
    val delta = now - lastTimeMs
    var speed = lastSpeed
    if (delta > 0 && done >= lastDone) {
        val instant = (done - lastDone) * 1000L / delta
        speed =
            if (lastSpeed == 0L) {
                instant
            } else {
                (lastSpeed * 0.7 + instant * 0.3).toLong()
            }
    }
    lastDone = done
    lastTimeMs = now
    lastSpeed = speed
    installUi.speedBytes = speed
    val total = installUi.downloadTotal
    if (total > 0 && speed > 0) {
        installUi.etaSeconds = (total - done) * 1000L / speed / 1000L
    } else {
        installUi.etaSeconds = -1
    }
}

/** 切回主线程执行（进度回调来自下载/解压工作线程）。 */
private fun ProjectViewModel.postToMain(block: () -> Unit) {
    mainHandler.post(block)
}
