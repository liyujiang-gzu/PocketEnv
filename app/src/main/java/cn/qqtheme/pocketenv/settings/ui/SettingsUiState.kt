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

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cn.qqtheme.pocketenv.shared.model.AppLanguage
import cn.qqtheme.pocketenv.shared.model.CjkFonts
import cn.qqtheme.pocketenv.shared.model.SkillPacks
import cn.qqtheme.pocketenv.shared.model.ThemeMode
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.model.ToolboxVersions
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState

/**
 * 设置页可观察状态。Activity 负责检测/执行，Compose 只读取这里渲染；
 * 两边都在主线程更新，无需额外同步。
 */
class SettingsUiState {
    /** 应用主题模式：设置页「外观」选择，MainActivity 据此装配主题（默认跟随系统）。 */
    var themeMode by mutableStateOf(ThemeMode.SYSTEM)

    /** 界面语言：设置页「通用」选择（默认跟随系统）。 */
    var language by mutableStateOf(AppLanguage.SYSTEM)

    /** 持久化主题是否已加载完成：splash 据此钳制首帧，避免冷启动主题闪变。 */
    var themeLoaded by mutableStateOf(false)
    var tab by mutableIntStateOf(0)

    /** 设置页内容区滚动状态：随 ui 存活，离开设置页再回来时停在原处。 */
    val scroll = ScrollState(0)

    /** 软件源区：内核 / 发行版 / 当前 APT 源描述。 */
    var kernel by mutableStateOf("")
    var distro by mutableStateOf("")
    var mirror by mutableStateOf("")

    /** Playwright 上次选择的浏览器 id（兼容旧「浏览器_源id」组合）；空表示未选过。 */
    var playwrightBrowserChoice by mutableStateOf("")

    /** Playwright 上次选择的设备名称；空表示未选过。 */
    var playwrightDeviceChoice by mutableStateOf("")

    /** Playwright 无头浏览器安装状态（chromium/firefox/webkit → 是否已下载）。 */
    var playwrightBrowsers by mutableStateOf<Map<String, Boolean>>(emptyMap())

    /** 各软件源当前原始值：上下文菜单据此勾选当前项。 */
    var apt by mutableStateOf("")
    var npm by mutableStateOf("")
    var pypi by mutableStateOf("")
    var go by mutableStateOf("")

    /** Node.js 当前默认版本号（v22.24.0 等），来自 guest 配置或当前生效版本。 */
    var nodeDefaultVersion by mutableStateOf(ToolboxVersions.NODE_DEFAULT_VERSION)

    /** Node.js 当前生效版本号（node -v 去掉前缀 v），未安装为空。 */
    var nodeCurrentVersion by mutableStateOf("")

    /** Python 当前默认版本号（3.12.16 等），来自 guest 配置或当前生效版本。 */
    var pythonDefaultVersion by mutableStateOf(ToolboxVersions.PYTHON_DEFAULT_VERSION)

    /** Python 当前生效版本（python3 --version 输出），未安装为空。 */
    var pythonCurrentVersion by mutableStateOf("")

    /** 工具安装状态：tool.id() -> 是否已安装。 */
    var installed by mutableStateOf<Map<String, Boolean>>(emptyMap())

    /** Agent Skills：当前语言环境下的内置技能包。 */
    var skillPacks by mutableStateOf<List<SkillPacks.Pack>>(emptyList())

    /** Agent Skills：技能包 id -> 是否已安装。 */
    var skillInstalled by mutableStateOf<Map<String, Boolean>>(emptyMap())

    /** 中日韩字体：已安装字体 id -> true（未安装项不出现，与 ui.installed 同语义）。 */
    var fonts by mutableStateOf<Map<String, Boolean>>(emptyMap())

    /** 权限开关。 */
    var notification by mutableStateOf(false)
    var battery by mutableStateOf(false)

    /** 熄屏保活：熄屏后保持 CPU 与网络唤醒。缺键视为开，初始值即默认。 */
    var keepAwake by mutableStateOf(true)
    var ubuntu by mutableStateOf(false)

    /** SSH（网络服务）分区。 */
    var sshInstalled by mutableStateOf(false)
    var sshRunning by mutableStateOf(false)
    var sshBusy by mutableStateOf(false)
    var sshKeyCount by mutableIntStateOf(0)
    var sshHasPassword by mutableStateOf(false)

    /** 可复制到剪贴板的 ssh 命令；空表示当前无可用局域网地址。 */
    var sshCommands by mutableStateOf<List<String>>(emptyList())

    /** 当前弹窗；null 表示无弹窗。 */
    var dialog by mutableStateOf<DialogState?>(null)

    /** 环境页常用工具里的 Git 卡是否展开；深链进入设置页时自动展开。 */
    var gitSectionExpanded by mutableStateOf(false)

    /** 环境页多版本分组（titleKey）的展开集合；默认全部折叠。 */
    var expandedVersionGroups by mutableStateOf<Set<String>>(emptySet())

    /** 环境/智能页页内搜索关键词；空串表示未搜索。 */
    var toolQuery by mutableStateOf("")

    /** 环境/智能页已展开的分区 titleKey；默认全收起，离开设置页清空。 */
    var expandedSections by mutableStateOf<Set<String>>(emptySet())

    /** 关于页展示文案，由 Activity 按资源与 BuildConfig 组装。 */
    var appVersion by mutableStateOf("")
    var copyright by mutableStateOf("")

    /** 关于页静默检查发现新版本：检查更新按钮右侧显示红点。 */
    var updateAvailable by mutableStateOf(false)
}

/** Git 配置动作 key：ViewModel 与 Compose 共用，避免字面量漂移。 */
internal object GitConfigKeys {
    const val AUTHOR = "author"
    const val BRANCH = "branch"
    const val CREDENTIALS = "credentials"
}

/** 设置页全部交互入口，由 Activity 实现。 */
interface SettingsCallbacks {
    fun onBack()

    fun onSelectTab(index: Int)

    /** 选择应用主题模式（深色/浅色/跟随系统），即时换肤并持久化。 */
    fun onSelectTheme(mode: ThemeMode) = Unit

    /** 选择界面语言（中文 / English / 跟随系统），即时切换并持久化。 */
    fun onSelectLanguage(language: AppLanguage) = Unit

    /** 选择软件源：kind 为 apt/npm/pypi/go，id 为选项标识。 */
    fun onPickMirror(
        kind: String,
        id: String,
    ) = Unit

    /** Linux 发行版上下文菜单动作：key 见 [DistroActions]。 */
    fun onDistroAction(key: String) = Unit

    /** 安装中日韩字体：跳转终端执行 apt 安装。 */
    fun onInstallFont(font: CjkFonts.Font) = Unit

    fun onInstallTool(tool: Toolbox.Tool)

    fun onReinstallTool(tool: Toolbox.Tool)

    /** 按已选下载源安装/重装；sourceId 为 ToolSource.id。 */
    fun onInstallWithSource(
        tool: Toolbox.Tool,
        sourceId: String,
    ) = Unit

    /** 选择「自定义地址」下载源：仍走表单输入。 */
    fun onCustomToolSource(tool: Toolbox.Tool) = Unit

    /** 卸载：keepData 为 true 时保留用户数据。 */
    fun onUninstallTool(
        tool: Toolbox.Tool,
        keepData: Boolean,
    )

    fun onConfigureTool(toolId: String)

    /** 展开/折叠环境页常用工具里的 Git 卡。 */
    fun onGitSectionToggle() = Unit

    /** 页内搜索关键词变化：空串表示清空搜索。 */
    fun onToolQueryChange(query: String) = Unit

    /** 展开/折叠环境/智能页的分区；key 为分区 titleKey。 */
    fun onSectionToggle(key: String) = Unit

    /** 展开/折叠环境页多版本分组；key 为分组的 titleKey。 */
    fun onVersionGroupToggle(key: String) = Unit

    /** 选中 Git 卡内的配置项；key 为稳定标识。 */
    fun onGitConfigAction(key: String) = Unit

    fun onSkillInstall(
        packId: String,
        title: String,
    )

    /** 重装/更新已安装的技能包：按各安装器的更新能力拉起终端执行，无需确认。 */
    fun onSkillUpdate(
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

    /** 万维网服务「配置」：弹出表单编辑监听端口/网站根目录/反向代理，保存写入受管站点配置并重载。 */
    fun onHttpConfig() = Unit

    /** 万维网服务「日志」：查看 nginx 访问与错误日志尾部。 */
    fun onHttpLog() = Unit

    fun onNotification()

    fun onBattery()

    fun onUbuntu()

    /** 切换「保持唤醒」：写 prefs 并通知服务即时生效。 */
    fun onKeepAwakeToggle()

    fun onBackup()

    fun onRestore()

    fun onReset()

    fun onSourceRepo()

    fun onFeedback()

    fun onCheckUpdate()

    /** 了解专业版：社区版在关于页提供入口，应用内打开官网专业版介绍/下载页。 */
    fun onDownloadPro() = Unit

    /** 了解桌面版：社区版在关于页提供入口，应用内打开官网PADE规划页。 */
    fun onDesktopVersion() = Unit

    /** 弹窗用户动作（单向数据流事件侧）：转发给 ViewModel 路由副作用。 */
    fun onDialogEvent(event: DialogEvent)
}
