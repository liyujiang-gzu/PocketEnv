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
package dev.ubox.pocketenv.activity

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.ubox.pocketenv.data.ProjectRepository
import dev.ubox.pocketenv.ui.compose.project.InstallUiState
import dev.ubox.pocketenv.ui.compose.project.ProjectUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 项目台 ViewModel：承载项目台状态与后台脚本执行，Activity 只做装配与生命周期。
 *
 * <p>MAD 重构（阶段二）：从 ProjectActivity 拆出的状态宿主。持有安装向导 [installUi]
 * 与项目台 [ui]，通过 viewModelScope 协程 + [ProjectRepository] 执行 guest 脚本。
 * 后续将逐步把项目扫描、Agent 检测、Git 操作、安装流程等逻辑迁入。
 */
class ProjectViewModel(
    application: Application,
) : AndroidViewModel(application) {
    private val repository = ProjectRepository(application)

    /** 首次安装/初始化向导状态。 */
    @JvmField
    val installUi = InstallUiState()

    /** 项目台状态。 */
    @JvmField
    val ui = ProjectUiState()

    /**
     * 在后台执行脚本，结束回主线程回调。
     * [name] 仅用于失败日志定位。
     */
    fun runScript(
        name: String,
        command: String,
        timeoutMs: Int,
        onDone: (output: String) -> Unit,
        onError: (error: Exception) -> Unit,
    ) {
        runTask(name, { repository.runScript(command, timeoutMs) }, onDone, onError)
    }

    /**
     * 在后台执行任意任务，结束回主线程回调。
     * 用于需要宿主侧预处理（如模板解压）再执行脚本的场景。
     */
    fun runTask(
        name: String,
        task: () -> String,
        onDone: (result: String) -> Unit,
        onError: (error: Exception) -> Unit,
    ) {
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) { task() }
                onDone(result)
            } catch (error: Exception) {
                Log.e(TAG, "$name failed", error)
                onError(error)
            }
        }
    }

    companion object {
        private const val TAG = "Project"
    }
}
