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
import dev.ubox.pocketenv.model.Projects
import dev.ubox.pocketenv.model.Toolbox
import dev.ubox.pocketenv.ui.compose.project.AgentLoadState
import dev.ubox.pocketenv.ui.compose.project.InstallUiState
import dev.ubox.pocketenv.ui.compose.project.ProjectUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.ArrayList
import java.util.HashMap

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

    /** 已扫描项目（与 [ui] 同步）。 */
    @JvmField
    val projects: MutableList<Projects.Project> = ArrayList()

    /** 已安装 AI Agent（id → 工具），用于「使用 X 打开」菜单。 */
    @JvmField
    val installedAgents: MutableMap<String, Toolbox.Tool> = HashMap()

    /** AI Agent 检测进度：区分「检测中 / 完成 / 失败」。 */
    @JvmField
    var agentLoadState: AgentLoadState = AgentLoadState.LOADING

    /** 最近一次 Agent 检测失败的错误消息。 */
    @JvmField
    var lastAgentError: String? = null

    /** 检测已安装的 AI Agent 并刷新 [ui]。 */
    fun refreshAgents() {
        agentLoadState = AgentLoadState.LOADING
        ui.agentState = AgentLoadState.LOADING
        val script = StringBuilder()
        for (tool in Toolbox.aiAgents()) script.append(tool.statusCheck()).append('\n')
        runScript(
            "project-agents",
            script.toString(),
            30,
            onDone = { output ->
                installedAgents.clear()
                val installed = Toolbox.parseInstalled(output)
                for (tool in Toolbox.aiAgents()) {
                    if (installed[tool.id()] == true) installedAgents[tool.id()] = tool
                }
                agentLoadState = AgentLoadState.DONE
                ui.installedAgents = ArrayList(installedAgents.values)
                ui.agentState = AgentLoadState.DONE
            },
            onError = { error ->
                // 检测失败与「未安装」不同：保留错误消息，点开项目时提示检测失败
                agentLoadState = AgentLoadState.FAILED
                lastAgentError = error.message
                ui.agentError = lastAgentError
                ui.agentState = AgentLoadState.FAILED
            },
        )
    }

    /** 扫描工作区下的项目并刷新 [ui]。 */
    fun refreshProjects(workspace: String?) {
        ui.loading = true
        ui.scanError = null
        val resolved = Projects.resolveWorkspace(workspace)
        runScript(
            "scan-projects",
            Projects.listingScript(resolved),
            20,
            onDone = { output ->
                projects.clear()
                projects.addAll(Projects.parse(output))
                ui.projects = ArrayList(projects)
                ui.loading = false
            },
            onError = { error ->
                ui.scanError = error.message
                ui.loading = false
            },
        )
    }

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
