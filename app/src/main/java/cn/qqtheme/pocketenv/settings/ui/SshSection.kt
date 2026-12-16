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

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Handler
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.api.SshApi
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarType
import java.io.IOException
import java.io.RandomAccessFile
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.SocketException
import java.nio.charset.StandardCharsets
import java.util.Collections

/**
 * 设置页「局域网访问」（SSH）逻辑：启停、公钥/密码管理、日志。
 *
 * <p>UI 由 Compose 渲染，本类只更新 [SettingsUiState] 与弹窗状态。
 * SSH 静态状态（installed/keys/password）由 ViewModel 状态检测写入；
 * 依赖 service 的 running 与命令列表由 [bind] 在 service 绑定时刷新。
 */
class SshSection(
    private val host: SshHost,
    private val state: SettingsUiState,
    private val viewModel: SettingsViewModel,
) {
    private var service: SshApi? = null

    /** 注入 TerminalService 绑定（连接/断开时调用），刷新 running 与命令列表。 */
    fun bind(service: SshApi) {
        this.service = service
        updateUi()
    }

    /** 刷新依赖 service 的 SSH 字段：running 与命令列表（installed/keys/password 由 ViewModel 状态检测写）。 */
    private fun updateUi() {
        state.sshRunning = service != null && service!!.isSshRunning()
        state.sshCommands = lanAddresses()
    }

    private fun commandFor(address: String): String = "ssh root@$address -p ${SshApi.SSH_PORT}"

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
        if (!state.sshInstalled) {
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
                        host.showSnack(host.activity.getString(R.string.ssh_port_busy, SshApi.SSH_PORT), SnackbarType.WARNING)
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
                        if (!warned && state.sshKeyCount == 0 && !state.sshHasPassword) {
                            host.showSnack(host.activity.getString(R.string.ssh_started_hint), SnackbarType.WARNING)
                        }
                    }
                }, 2500)
            },
            onError = { detail ->
                state.sshBusy = false
                updateUi()
                host.showSnack(host.activity.getString(R.string.ssh_start_failed, detail), SnackbarType.ERROR)
            },
        )
    }

    fun copyCommand() {
        val addresses = lanAddresses()
        if (addresses.isEmpty()) {
            host.showSnack(host.activity.getString(R.string.ssh_not_connected), SnackbarType.WARNING)
            return
        }
        val command = commandFor(addresses[0])
        host.activity
            .getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("ssh", command))
        host.showSnack(host.activity.getString(R.string.ssh_copied, command), SnackbarType.SUCCESS)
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
        viewModel.showDialog(
            DialogState.Form(
                host.activity.getString(R.string.ssh_add_key_row),
                host.activity.getString(R.string.ssh_add_key_message),
                listOf(DialogState.Field(host.activity.getString(R.string.ssh_public_key_label), initial, false, true)),
                host.activity.getString(R.string.ssh_add),
            ),
        ) { event ->
            if (event is DialogEvent.FormConfirmed) {
                viewModel.clearDialog()
                savePublicKeys(event.values[0])
            }
        }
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
            host.showSnack(host.activity.getString(R.string.ssh_no_key_found), SnackbarType.WARNING)
            return
        }
        viewModel.appendAuthorizedKeys(
            keys.toString(),
            onDone = {
                // 添加完成即关闭弹窗
                dismissDialog()
                host.showSnack(host.activity.getString(R.string.ssh_key_added), SnackbarType.SUCCESS)
                host.refreshStatus()
            },
            onError = { detail ->
                dismissDialog()
                host.showSnack(host.activity.getString(R.string.ssh_key_write_failed, detail), SnackbarType.ERROR)
                host.refreshStatus()
            },
        )
    }

    fun setRootPassword() {
        viewModel.showDialog(
            DialogState.Form(
                host.activity.getString(R.string.ssh_password_title),
                host.activity.getString(R.string.ssh_password_message),
                listOf(DialogState.Field(host.activity.getString(R.string.ssh_password_label), "", true, false)),
                host.activity.getString(R.string.ssh_save),
            ),
        ) { event ->
            if (event is DialogEvent.FormConfirmed) {
                viewModel.clearDialog()
                savePassword(event.values[0])
            }
        }
    }

    private fun savePassword(password: String) {
        if (password.length < 6 || password.contains("\n") || password.contains(":")) {
            host.showSnack(host.activity.getString(R.string.ssh_password_too_short), SnackbarType.WARNING)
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
                    host.showSnack(host.activity.getString(R.string.ssh_password_saved), SnackbarType.SUCCESS)
                } else {
                    host.showSnack(host.activity.getString(R.string.ssh_password_failed, output.trim()), SnackbarType.ERROR)
                }
                host.refreshStatus()
            },
            onError = { detail ->
                dismissDialog()
                host.showSnack(host.activity.getString(R.string.ssh_password_failed, detail), SnackbarType.ERROR)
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
        viewModel.showDialog(
            DialogState.Output(
                host.activity.getString(R.string.ssh_log_title),
                if (log.isEmpty()) host.activity.getString(R.string.ssh_no_log) else log,
                true,
                false,
            ),
        )
    }

    private fun dismissDialog() {
        viewModel.clearDialog()
    }
}
