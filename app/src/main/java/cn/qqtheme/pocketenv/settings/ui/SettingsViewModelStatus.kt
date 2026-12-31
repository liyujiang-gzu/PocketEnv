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
package cn.qqtheme.pocketenv.settings.ui

import android.util.Log
import androidx.lifecycle.viewModelScope
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.runtime.container.Rootfs
import cn.qqtheme.pocketenv.shared.model.StatusKeys
import cn.qqtheme.pocketenv.shared.model.ToolboxVersions
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.HashMap

// 设置页状态检测与刷新：guest 状态脚本输出解析，写回 SettingsUiState。按域拆自 SettingsViewModel（扩展函数），状态与弹窗基础设施仍在该类。

/** 状态刷新：后台执行状态检测脚本，解析后更新 UI 状态。 */
fun SettingsViewModel.refreshStatus(): Job {
    return viewModelScope.launch {
        // 环境未安装（首装或重置后）：不跑 proot，避免在空 rootfs 上落骨架并报状态检测失败
        if (!Rootfs(context).isInstalled()) return@launch
        val output =
            try {
                withContext(Dispatchers.IO) { repository.statusScriptOutput() }
            } catch (error: CancellationException) {
                // 页面销毁取消刷新时不得吞掉取消异常再投全局错误提示
                throw error
            } catch (error: Exception) {
                // 阻塞脚本在被取消后仍可能抛出普通异常：协程已非活跃就不再投递全局提示
                if (!isActive) return@launch
                // 检测期间环境被重置：视为已优雅中断，旧检测失败不再报错打扰用户
                if (!Rootfs(context).isInstalled()) return@launch
                Log.e("Settings", "status check failed", error)
                SnackbarManager.error(context.getString(R.string.settings_status_check_failed, error.message))
                return@launch
            }
        applyStatus(output)
    }
}

/** 解析状态脚本输出并刷新 UI。 */
private fun SettingsViewModel.applyStatus(output: String) {
    val result = HashMap<String, Boolean>()
    val skills = HashMap<String, Boolean>()
    val fonts = HashMap<String, Boolean>()
    val browsers = HashMap<String, Boolean>()
    var mirror = ""
    var npmRegistry = ""
    var pypiMirror = ""
    var goProxy = ""
    var kernel = ""
    var distro = ""
    var nodeDefault = ""
    var nodeActive = ""
    var pythonDefault = ""
    var pythonActive = ""
    var keys = 0
    for (line in output.split("\n")) {
        // npm 源行是空格分隔（URL 含 =），单独处理
        if (line.startsWith(StatusKeys.NPMREG + " ")) {
            npmRegistry = line.substring(StatusKeys.NPMREG.length + 1).trim()
            continue
        }
        if (line.startsWith(StatusKeys.NODE_DEFAULT + " ")) {
            nodeDefault = line.substring(StatusKeys.NODE_DEFAULT.length + 1).trim()
            continue
        }
        if (line.startsWith(StatusKeys.NODE_ACTIVE + " ")) {
            nodeActive = line.substring(StatusKeys.NODE_ACTIVE.length + 1).trim().removePrefix("v")
            continue
        }
        if (line.startsWith(StatusKeys.PYTHON_DEFAULT + " ")) {
            pythonDefault = line.substring(StatusKeys.PYTHON_DEFAULT.length + 1).trim()
            continue
        }
        if (line.startsWith(StatusKeys.PYTHON_ACTIVE + " ")) {
            pythonActive = line.substring(StatusKeys.PYTHON_ACTIVE.length + 1).trim()
            continue
        }
        // PyPI 源行同样空格分隔
        if (line.startsWith(StatusKeys.PYPI + " ")) {
            pypiMirror = line.substring(StatusKeys.PYPI.length + 1).trim()
            continue
        }
        // GO 源行同样空格分隔
        if (line.startsWith(StatusKeys.GOPROXY + " ")) {
            goProxy = line.substring(StatusKeys.GOPROXY.length + 1).trim()
            continue
        }
        // 内核/发行版信息行同样空格分隔（值含空格，如 "Linux 6.8.0"、"Ubuntu 24.04.5 LTS"）
        if (line.startsWith(StatusKeys.KERNEL + " ")) {
            kernel = line.substring(StatusKeys.KERNEL.length + 1).trim()
            continue
        }
        if (line.startsWith(StatusKeys.DISTRO + " ")) {
            distro = line.substring(StatusKeys.DISTRO.length + 1).trim()
            continue
        }
        val split = line.indexOf('=')
        if (split <= 0) continue
        val key = line.substring(0, split)
        val value = line.substring(split + 1).trim()
        when {
            key == StatusKeys.MIRROR -> mirror = value
            key == StatusKeys.SSHKEYS -> keys = parseInt(value)
            key.startsWith(StatusKeys.SKILL_PREFIX) ->
                skills[key.substring(StatusKeys.SKILL_PREFIX.length)] = value == "1"
            // 与 ui.installed 同语义：只保留已安装项，避免「有键即已装」的误读
            key.startsWith(StatusKeys.FONT_PREFIX) ->
                if (value == "1") fonts[key.substring(StatusKeys.FONT_PREFIX.length)] = true
            // Playwright 无头浏览器：只保留已下载项，供配置弹窗区分勾选与下载入口
            key.startsWith(StatusKeys.PW_PREFIX) ->
                if (value == "1") browsers[key.substring(StatusKeys.PW_PREFIX.length)] = true
            else -> result[key] = value == "1"
        }
    }
    ui.kernel = if (kernel.isEmpty()) context.getString(R.string.settings_reading) else kernel
    ui.distro = if (distro.isEmpty()) context.getString(R.string.settings_reading) else distro
    ui.skillInstalled = skills
    ui.fonts = fonts
    ui.playwrightBrowsers = browsers
    ui.nodeCurrentVersion = nodeActive
    ui.nodeDefaultVersion = nodeActive.ifBlank { nodeDefault }.ifBlank { ToolboxVersions.NODE_DEFAULT_VERSION }
    val pythonActiveVersion = pythonActive.removePrefix("Python ").trim()
    ui.pythonCurrentVersion = pythonActive
    ui.pythonDefaultVersion = pythonActiveVersion.ifBlank { pythonDefault }.ifBlank { ToolboxVersions.PYTHON_DEFAULT_VERSION }
    applyStatus(result, mirror, npmRegistry, pypiMirror, goProxy, keys)
}

/** 按解析结果刷新各分区。 */
fun SettingsViewModel.applyStatus(
    result: Map<String, Boolean>,
    mirror: String,
    npmRegistry: String,
    pypiMirror: String,
    goProxy: String,
    keys: Int,
) {
    val installed = HashMap<String, Boolean>()
    result.forEach { (id, yes) ->
        if (yes == true) installed[id] = true
    }
    ui.installed = installed
    currentMirror = mirror
    currentNpm = npmRegistry
    currentPypi = pypiMirror
    currentGo = goProxy
    ui.mirror = describeMirror(mirror)
    ui.apt = mirror
    ui.npm = npmRegistry
    ui.pypi = pypiMirror
    ui.go = goProxy
    // SSH 三个不依赖 service 的字段直接写 State；sshRunning/sshCommands 由 SshSection.bind 在 service 绑定时刷新
    ui.sshInstalled = result["sshd"] == true
    ui.sshKeyCount = keys
    ui.sshHasPassword = result["sshpw"] == true
}

internal fun SettingsViewModel.isInstalled(id: String): Boolean = ui.installed[id] == true

/**
 * 任意可用的 Node.js 都满足依赖判断：以当前 `node -v` 可输出为准，
 * 不要求匹配设置页默认的 Node 22；同时兼容各版本安装目录已就绪但状态尚未刷新。
 */
internal fun SettingsViewModel.hasNodeRuntime(): Boolean = ui.nodeCurrentVersion.isNotBlank() || ToolboxVersions.NODE.any { isInstalled(it.id) }

private fun SettingsViewModel.parseInt(value: String): Int =
    try {
        value.split("\\s+".toRegex())[0].toInt()
    } catch (error: NumberFormatException) {
        0
    }
