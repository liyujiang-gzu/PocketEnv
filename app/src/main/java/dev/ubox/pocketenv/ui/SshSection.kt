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
package dev.ubox.pocketenv.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Handler
import dev.ubox.pocketenv.R
import dev.ubox.pocketenv.activity.SettingsViewModel
import dev.ubox.pocketenv.runtime.TerminalService
import dev.ubox.pocketenv.ui.compose.components.DialogState
import dev.ubox.pocketenv.ui.compose.settings.SettingsUiState
import java.io.IOException
import java.io.RandomAccessFile
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.SocketException
import java.nio.charset.StandardCharsets
import java.util.Collections
import java.util.function.Consumer

/**
 * 设置页「局域网访问」（SSH）逻辑：启停、公钥/密码管理、日志。
 *
 * <p>UI 由 Compose 渲染，本类只更新 [SettingsUiState] 与弹窗状态。
 * SSH 状态数据由宿主检测后通过 [updateStatus] 推入。
 */
class SshSection(
    private val host: SshHost,
    private val state: SettingsUiState,
    private val viewModel: SettingsViewModel,
) {
    private var service: TerminalService? = null
    private var installed = false
    private var keyCount = 0
    private var hasPassword = false

    /** 注入 TerminalService 绑定（连接/断开时调用）。 */
    fun bind(service: TerminalService) {
        this.service = service
        updateUi()
    }

    /** 设置页状态检测完成后推入 SSH 相关状态。 */
    fun updateStatus(
        installed: Boolean,
        keyCount: Int,
        hasPassword: Boolean,
    ) {
        this.installed = installed
        this.keyCount = keyCount
        this.hasPassword = hasPassword
        updateUi()
    }

    private fun updateUi() {
        val running = service != null && service!!.isSshRunning()
        state.sshInstalled = installed
        state.sshRunning = running
        state.sshKeyCount = keyCount
        state.sshHasPassword = hasPassword
        state.sshCommands = lanAddresses()
    }

    private fun commandFor(address: String): String = "ssh root@$address -p ${TerminalService.SSH_PORT}"

    /** Wi-Fi / 以太网 / 热点上的 IPv4 地址，不含蜂窝和 VPN 隧道。 */
    fun lanAddresses(): List<String> {
        val result = ArrayList<String>()
        try {
            for (nif in Collections.list(NetworkInterface.getNetworkInterfaces())) {
                val name = nif.name
                if (!nif.isUp ||
                    nif.isLoopback ||
                    !(
                        name.startsWith("wlan") ||
                            name.startsWith("eth") ||
                            name.startsWith("ap") ||
                            name.startsWith("swlan") ||
                            name.startsWith("rndis") ||
                            name.startsWith("usb")
                    )
                ) {
                    continue
                }
                for (address in Collections.list(nif.inetAddresses)) {
                    if (address is Inet4Address) result.add(address.hostAddress!!)
                }
            }
        } catch (ignored: SocketException) {
            // 没有网络接口时返回空列表
        }
        return result
    }

    fun toggle() {
        if (state.sshBusy) return
        if (!installed) {
            host.runInTerminal(host.activity.getString(R.string.ssh_install_action), "ubox-install apt openssh-server")
            return
        }
        val bound = service ?: return
        state.sshBusy = true
        if (bound.isSshRunning()) {
            viewModel.stopSsh(
                bound,
                onDone = { freed ->
                    state.sshBusy = false
                    updateUi()
                    if (!freed) {
                        host.showSnack(host.activity.getString(R.string.ssh_port_busy, TerminalService.SSH_PORT), true)
                    }
                },
                onError = {
                    state.sshBusy = false
                    updateUi()
                },
            )
            return
        }
        viewModel.startSsh(
            bound,
            onDone = {
                // sshd 启动需要一两秒，之后检查它是否还活着
                state.sshBusy = true
                updateUi()
                Handler(host.activity.mainLooper).postDelayed({
                    state.sshBusy = false
                    updateUi()
                    if (service != null && !service!!.isSshRunning()) {
                        showLog()
                    } else {
                        val warned = host.maybeWarnBatteryOptimization()
                        if (!warned && keyCount == 0 && !hasPassword) {
                            host.showSnack(host.activity.getString(R.string.ssh_started_hint), true)
                        }
                    }
                }, 2500)
            },
            onError = { detail ->
                state.sshBusy = false
                updateUi()
                host.showSnack(host.activity.getString(R.string.ssh_start_failed, detail), true)
            },
        )
    }

    fun copyCommand() {
        val addresses = lanAddresses()
        if (addresses.isEmpty()) {
            host.showSnack(host.activity.getString(R.string.ssh_not_connected))
            return
        }
        val command = commandFor(addresses[0])
        host.activity
            .getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("ssh", command))
        host.showSnack(host.activity.getString(R.string.ssh_copied, command))
    }

    fun addPublicKey() {
        var initial = ""
        val clip = host.activity.getSystemService(ClipboardManager::class.java).primaryClip
        if (clip != null && clip.itemCount > 0) {
            val copied = clip.getItemAt(0).coerceToText(host.activity)
            if (copied != null && copied.toString().trim().matches(Regex("^(ssh-|ecdsa-|sk-)\\S+ \\S+.*"))) {
                initial = copied.toString().trim()
            }
        }
        state.dialog =
            DialogState.Form(
                host.activity.getString(R.string.ssh_add_key_row),
                host.activity.getString(R.string.ssh_add_key_message),
                listOf(DialogState.Field(host.activity.getString(R.string.ssh_public_key_label), initial, false, true)),
                host.activity.getString(R.string.ssh_add),
                null,
                Runnable { dismissDialog() },
                Consumer { values -> savePublicKeys(values[0]) },
            )
    }

    private fun savePublicKeys(text: String) {
        val keys = StringBuilder()
        for (line in text.split("\n")) {
            val trimmed = line.trim()
            if (trimmed.matches(Regex("^(ssh-(ed25519|rsa|dss)|ecdsa-sha2-\\S+|sk-\\S+) \\S+.*"))) {
                keys.append(trimmed).append('\n')
            }
        }
        if (keys.isEmpty()) {
            host.showSnack(host.activity.getString(R.string.ssh_no_key_found), true)
            return
        }
        viewModel.appendAuthorizedKeys(
            keys.toString(),
            onDone = {
                // 添加完成即关闭弹窗
                dismissDialog()
                host.showSnack(host.activity.getString(R.string.ssh_key_added))
                host.refreshStatus()
            },
            onError = { detail ->
                dismissDialog()
                host.showSnack(host.activity.getString(R.string.ssh_key_write_failed, detail), true)
                host.refreshStatus()
            },
        )
    }

    fun setRootPassword() {
        state.dialog =
            DialogState.Form(
                host.activity.getString(R.string.ssh_password_title),
                host.activity.getString(R.string.ssh_password_message),
                listOf(DialogState.Field(host.activity.getString(R.string.ssh_password_label), "", true, false)),
                host.activity.getString(R.string.ssh_save),
                null,
                Runnable { dismissDialog() },
                Consumer { values -> savePassword(values[0]) },
            )
    }

    private fun savePassword(password: String) {
        if (password.length < 6 || password.contains("\n") || password.contains(":")) {
            host.showSnack(host.activity.getString(R.string.ssh_password_too_short), true)
            return
        }
        viewModel.setRootPassword(
            password,
            onDone = { output ->
                // 保存完成即关闭弹窗，避免「已设置」提示后弹窗残留
                dismissDialog()
                if (output.trim().endsWith("ok")) {
                    // chpasswd 已确认成功，密码状态确定，直接同步列表，避免依赖异步状态脚本回读
                    state.sshHasPassword = true
                    host.showSnack(host.activity.getString(R.string.ssh_password_saved), true)
                } else {
                    host.showSnack(host.activity.getString(R.string.ssh_password_failed, output.trim()), true)
                }
                host.refreshStatus()
            },
            onError = { detail ->
                dismissDialog()
                host.showSnack(host.activity.getString(R.string.ssh_password_failed, detail), true)
                host.refreshStatus()
            },
        )
    }

    fun showLog() {
        var log = ""
        if (service != null) {
            val file = service!!.sshLog()
            try {
                RandomAccessFile(file, "r").use { input ->
                    val start = maxOf(0L, input.length() - 8192)
                    val bytes = ByteArray((input.length() - start).toInt())
                    input.seek(start)
                    input.readFully(bytes)
                    log = String(bytes, StandardCharsets.UTF_8)
                }
            } catch (ignored: IOException) {
                log = ""
            }
        }
        state.dialog =
            DialogState.Output(
                host.activity.getString(R.string.ssh_log_title),
                if (log.isEmpty()) host.activity.getString(R.string.ssh_no_log) else log,
                true,
                false,
                Runnable { dismissDialog() },
            )
    }

    private fun dismissDialog() {
        state.dialog = null
    }
}
