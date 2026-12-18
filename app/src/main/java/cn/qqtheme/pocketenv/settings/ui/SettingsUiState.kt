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

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cn.qqtheme.pocketenv.shared.model.SkillPacks
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState

/**
 * 设置页可观察状态。Activity 负责检测/执行，Compose 只读取这里渲染；
 * 两边都在主线程更新，无需额外同步。
 */
class SettingsUiState {
    var tab by mutableIntStateOf(0)
    var status by mutableStateOf("")

    /** 软件源区：内核 / 发行版 / 当前 APT 源描述。 */
    var kernel by mutableStateOf("")
    var distro by mutableStateOf("")
    var mirror by mutableStateOf("")

    /** 工具安装状态：tool.id() -> 是否已安装。 */
    var installed by mutableStateOf<Map<String, Boolean>>(emptyMap())

    /** Agent Skills：当前语言环境下的内置技能包。 */
    var skillPacks by mutableStateOf<List<SkillPacks.Pack>>(emptyList())

    /** Agent Skills：技能包 id -> 是否已安装。 */
    var skillInstalled by mutableStateOf<Map<String, Boolean>>(emptyMap())

    /** 权限与数据开关。 */
    var notification by mutableStateOf(false)
    var battery by mutableStateOf(false)
    var storage by mutableStateOf(false)
    var ubuntu by mutableStateOf(false)

    /** SSH（局域网访问）分区。 */
    var sshInstalled by mutableStateOf(false)
    var sshRunning by mutableStateOf(false)
    var sshBusy by mutableStateOf(false)
    var sshKeyCount by mutableIntStateOf(0)
    var sshHasPassword by mutableStateOf(false)

    /** 可复制到剪贴板的 ssh 命令；空表示当前无可用局域网地址。 */
    var sshCommands by mutableStateOf<List<String>>(emptyList())

    /** 当前弹窗；null 表示无弹窗。 */
    var dialog by mutableStateOf<DialogState?>(null)

    /** Git 配置上下文菜单是否展开（锚定在环境页 Git 卡片的「配置」按钮）。 */
    var gitConfigMenuOpen by mutableStateOf(false)

    /** 关于页展示文案，由 Activity 按资源与 BuildConfig 组装。 */
    var appVersion by mutableStateOf("")
    var copyright by mutableStateOf("")
}

/** Git 配置上下文菜单动作 key：ViewModel 与 Compose 共用，避免字面量漂移。 */
internal object GitConfigMenuKeys {
    const val AUTHOR = "author"
    const val BRANCH = "branch"
    const val CREDENTIALS = "credentials"
}

/** 设置页全部交互入口，由 Activity 实现。 */
interface SettingsCallbacks {
    fun onBack()

    fun onSelectTab(index: Int)

    fun onChooseMirror()

    fun onInstallTool(tool: Toolbox.Tool)

    fun onReinstallTool(tool: Toolbox.Tool)

    fun onUninstallTool(tool: Toolbox.Tool)

    fun onConfigureTool(toolId: String)

    /** 关闭 Git 配置上下文菜单（点击外部或返回键）。 */
    fun onGitConfigMenuDismiss() = Unit

    /** 选中 Git 配置上下文菜单项；key 为稳定标识。 */
    fun onGitConfigMenuAction(key: String) = Unit

    fun onSkillInstall(
        packId: String,
        title: String,
    )

    fun onSkillUninstall(
        packId: String,
        title: String,
    )

    fun onSshToggle()

    fun onSshCopy()

    fun onSshAddKey()

    fun onSshSetPassword()

    fun onSshLog()

    fun onNotification()

    fun onBattery()

    fun onStorage()

    fun onUbuntu()

    fun onBackup()

    fun onRestore()

    fun onReset()

    fun onSourceRepo()

    fun onFeedback()

    fun onCheckUpdate()

    /** 弹窗用户动作（单向数据流事件侧）：转发给 ViewModel 路由副作用。 */
    fun onDialogEvent(event: DialogEvent)
}
