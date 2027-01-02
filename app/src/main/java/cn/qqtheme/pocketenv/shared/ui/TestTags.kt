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
package cn.qqtheme.pocketenv.shared.ui

/** UI 与 Robolectric 测试共享的稳定标识，避免依赖可见文案。 */
object TestTags {
    const val HUB_MENU = "hub_menu"
    const val HUB_SESSIONS = "hub_sessions"
    const val HUB_WORKSPACE = "hub_workspace"
    const val HUB_CLONE = "hub_clone"
    const val HUB_NEW = "hub_new"
    const val HUB_EMPTY = "hub_empty"
    const val HUB_RETRY_AGENTS = "hub_retry_agents"
    const val HUB_NEW_VERSION = "hub_new_version"

    /** PADE 工作台底部标签栏。 */
    const val HUB_PADE_TABS = "hub_pade_tabs"
    const val HUB_TAB_PROJECT = "hub_tab_project"
    const val HUB_TAB_DISPATCH = "hub_tab_dispatch"
    const val HUB_TAB_TASKS = "hub_tab_tasks"
    const val HUB_TAB_MINE = "hub_tab_mine"

    /** PADE 派活 / 任务 / 我的内容。 */
    const val HUB_PADE_DISPATCH = "hub_pade_dispatch"
    const val HUB_PADE_TASKS = "hub_pade_tasks"
    const val HUB_PADE_MINE = "hub_pade_mine"

    /** PADE 派活表单与事件流。 */
    const val HUB_PADE_PROJECT = "hub_pade_project"
    const val HUB_PADE_AGENT = "hub_pade_agent"
    const val HUB_PADE_TASK = "hub_pade_task"
    const val HUB_PADE_START = "hub_pade_start"
    const val HUB_PADE_STOP = "hub_pade_stop"
    const val HUB_PADE_EVENTS = "hub_pade_events"
    const val HUB_PADE_STEP_PREFIX = "hub_pade_step_"
    const val HUB_PADE_BASE_PREFIX = "hub_pade_base_"
    const val HUB_PADE_SUMMARY = "hub_pade_summary"
    const val HUB_PADE_TASK_FILTER_PREFIX = "hub_pade_task_filter_"
    const val HUB_PADE_TASK_GROUP_PREFIX = "hub_pade_task_group_"
    const val HUB_PADE_TASK_CARD_PREFIX = "hub_pade_task_card_"
    const val HUB_PADE_TASK_DETAIL = "hub_pade_task_detail"
    const val HUB_PADE_TASK_DETAIL_CLOSE = "hub_pade_task_detail_close"
    const val HUB_PADE_TASK_DETAIL_STOP = "hub_pade_task_detail_stop"

    const val INSTALL_NEXT = "install_next"
    const val SOURCE_LOCAL = "install_source_local"
    const val INSTALL_CANCEL = "install_cancel"
    const val INSTALL_CUSTOM_URL = "install_custom_url"
    const val INSTALL_CUSTOM_ERROR = "install_custom_error"
    const val INSTALL_CUSTOM_SHA = "install_custom_sha"
    const val INSTALL_CUSTOM_SHA_ERROR = "install_custom_sha_error"
    const val INSTALL_CUSTOM_SHA_WARNING = "install_custom_sha_warning"
    const val INSTALL_RETRY = "install_retry"
    const val INSTALL_BACK_TO_SOURCE = "install_back_to_source"
    const val INSTALL_PROGRESS = "install_progress"
    const val INSTALL_LOG = "install_log"
    const val INSTALL_DOWNLOAD_INFO = "install_download_info"
    const val INSTALL_SPEED_TEST = "install_speed_test"
    const val INSTALL_MANUAL_SOURCE = "install_manual_source"
    const val INSTALL_START = "install_start"
    const val INSTALL_APT_NEXT = "install_apt_next"
    const val INSTALL_TOOLS_START = "install_tools_start"
    const val INSTALL_TOOLS_SKIP = "install_tools_skip"
    const val INSTALL_TOOLS_CHANGE_APT = "install_tools_change_apt"
    const val INSTALL_ENV_START = "install_env_start"
    const val INSTALL_ENV_SKIP = "install_env_skip"
    const val INSTALL_ENV_NODE = "install_env_node"
    const val INSTALL_ENV_NODE_REQUIRED = "install_env_node_required"
    const val INSTALL_ENV_PYTHON = "install_env_python"
    const val INSTALL_PERM_BATTERY = "install_perm_battery"
    const val INSTALL_PERM_NOTIFICATION = "install_perm_notification"
    const val INSTALL_PERM_STORAGE = "install_perm_storage"
    const val INSTALL_PERM_UBUNTU = "install_perm_ubuntu"
    const val INSTALL_PERM_CONTINUE = "install_perm_continue"

    const val BACK = "top_back"
    const val PAGE_CONTENT = "page_content"
    const val WEB_PAGE = "web_page"
    const val WEB_BACK = "web_back"
    const val WEB_FORWARD = "web_forward"
    const val WEB_MENU = "web_menu"
    const val SNACKBAR_CLOSE = "snackbar_close"
    const val SNACKBAR_MESSAGE = "snackbar_message"
    const val CONTEXT_MENU = "context_menu"
    const val INFO_POPUP = "info_popup"
    const val INFO_POPUP_COUNTDOWN = "info_popup_countdown"
    const val MENU_SCROLL_UP = "menu_scroll_up"
    const val MENU_SCROLL_DOWN = "menu_scroll_down"
    const val SNACKBAR_SCRIM = "snackbar_scrim"
    const val SNACKBAR_LOADING = "snackbar_loading"
    const val DIALOG_OUTPUT_LOG = "dialog_output_log"
    const val BOTTOM_SHEET_CONTENT = "bottom_sheet_content"
    const val SHEET_SCROLL_TOP = "sheet_scroll_top"
    const val SHEET_SCROLL_BOTTOM = "sheet_scroll_bottom"
    const val LICENSE_EMPTY = "license_empty"
    const val SSH_TOGGLE = "ssh_toggle"
    const val FTP_TOGGLE = "ftp_toggle"
    const val FRP_TOGGLE = "frp_toggle"
    const val SETTINGS_SEARCH = "settings_search"
    const val TERMINAL_VIEW = "terminal_view"
    const val TERMINAL_MENU = "terminal_menu"
    const val TERMINAL_DRAWER_OUTSIDE = "terminal_drawer_outside"
    const val TERMINAL_DRAWER_CLOSE = "terminal_drawer_close"
    const val DRAWER_LIST = "drawer_list"
    const val SESSION_NEW = "session_new"
    const val TERMINAL_GIT_SEARCH = "terminal_git_search"
    const val EDITOR_SAVE = "editor_save"
    const val EDITOR_MENU = "editor_menu"
    const val EDITOR_MENU_THEME = "editor_menu_theme"
    const val EDITOR_MENU_LANGUAGE = "editor_menu_language"
    const val EDITOR_MENU_BACK = "editor_menu_back"
    const val EDITOR_TOOLBAR = "editor_toolbar"
    const val EDITOR_TOOL_UNDO = "editor_tool_undo"
    const val EDITOR_TOOL_REDO = "editor_tool_redo"
    const val EDITOR_TOOL_FONT_INCREASE = "editor_tool_font_increase"
    const val EDITOR_TOOL_FONT_DECREASE = "editor_tool_font_decrease"
    const val EDITOR_TOOL_READ_ONLY = "editor_tool_read_only"
    const val EDITOR_SCROLL_TOP = "editor_scroll_top"
    const val EDITOR_SCROLL_BOTTOM = "editor_scroll_bottom"
    const val EDITOR_SYMBOL_BAR = "editor_symbol_bar"

    const val DIALOG_CONFIRM = "dialog_confirm"
    const val DIALOG_CANCEL = "dialog_cancel"
    const val DIALOG_INPUT = "dialog_input"
    const val DIALOG_STOP = "dialog_stop"
    const val DIALOG_OPEN = "dialog_open"

    fun source(index: Int) = "install_source_$index"

    fun speedTest(index: Int) = "install_speed_test_$index"

    fun aptSource(index: Int) = "install_apt_source_$index"

    fun envAgent(id: String) = "install_env_agent_$id"

    fun envTask(id: String) = "install_env_task_$id"

    fun project(name: String) = "project_$name"

    /** 项目条目原「打开方式」菜单按钮 tag：按钮已移除（行尾箭头纯指示），仅用于断言不存在。 */
    fun projectMenu(name: String) = "project_menu_$name"

    /** 项目上下文菜单条目：按项目名与稳定 key 定位。 */
    fun projectMenuItem(
        project: String,
        key: String,
    ) = "project_menu_item_${project}_$key"

    /** 项目上下文菜单二级页返回项：按项目名定位。 */
    fun projectMenuBack(project: String) = "project_menu_back_$project"

    /** 新建项目模板菜单条目：key 为模板标识。 */
    fun newProjectItem(key: String) = "new_project_item_$key"

    fun license(index: Int) = "license_$index"

    fun tool(id: String) = "tool_$id"

    fun versionGroup(key: String) = "version_group_$key"

    fun versionGroupConfig(key: String) = "version_group_config_$key"

    fun toolInstall(id: String) = "tool_install_$id"

    fun toolReinstall(id: String) = "tool_reinstall_$id"

    fun toolUninstall(id: String) = "tool_uninstall_$id"

    fun toolConfig(id: String) = "tool_config_$id"

    /** 专业版工具占位：PRO 徽标点击入口。 */
    fun toolPro(id: String) = "tool_pro_$id"

    fun skill(id: String) = "skill_$id"

    fun skillUpdate(id: String) = "skill_update_$id"

    fun skillUninstall(id: String) = "skill_uninstall_$id"

    fun skillCard(id: String) = "skill_card_$id"

    fun settingsRow(name: String) = "settings_row_$name"

    /** 环境/智能页的折叠分区行：key 为分区 titleKey。 */
    fun settingsSection(key: String) = "settings_section_$key"

    fun extraKey(key: String) = "extra_key_${key.trim()}"

    /** 编辑器底部快捷符号：按两行八列的顺序从 0 编号。 */
    fun editorSymbol(index: Int) = "editor_symbol_$index"

    fun dialogItem(index: Int) = "dialog_item_$index"

    /** 同意弹窗中打开文档详情的链接（按下标定位）。 */
    fun docLink(index: Int) = "dialog_doc_$index"

    /** 菜单（Menu）按稳定 key 定位条目，区别于其他弹窗的下标 tag。 */
    fun dialogItem(key: String) = "dialog_item_${'$'}$key"

    /** 浏览器配置弹窗某行的安装/卸载按钮。 */
    fun dialogBrowserAction(id: String) = "dialog_browser_action_$id"

    /** 浏览器配置弹窗的设备名称下拉框。 */
    fun dialogBrowserDevice() = "dialog_browser_device"

    /** 浏览器配置弹窗设备下拉框的选项。 */
    fun dialogBrowserDeviceOption(index: Int) = "dialog_browser_device_option_$index"

    fun dialogField(index: Int) = "dialog_field_$index"

    fun dialogFieldAction(index: Int) = "dialog_field_action_$index"

    /** 表单顶部状态行（如 FFmpeg 安装状态）。 */
    fun dialogFormStatus() = "dialog_form_status"

    /** 凭据列表行的「编辑」「删除」按钮：按凭据 key 唯一标识，避免多行共用同一 tag。 */
    fun credentialEdit(key: String) = "credential_edit_$key"

    fun credentialDelete(key: String) = "credential_delete_$key"

    /** 历史记录列表行：按提交短 hash 定位。 */
    fun gitLogItem(hash: String) = "git_log_item_$hash"

    /** 历史记录列表行的「撤销」按钮（仅未推送顶行）：按提交短 hash 定位。 */
    fun gitLogUndo(hash: String) = "git_log_undo_$hash"

    fun restoreCopyItem(name: String) = "restore_copy_item_$name"

    fun restoreCopyRestore(name: String) = "restore_copy_restore_$name"

    fun restoreCopyDelete(name: String) = "restore_copy_delete_$name"

    fun restoreBackupItem(name: String) = "restore_backup_item_$name"

    const val RESTORE_BACKUP_PICKER = "restore_backup_picker"

    fun localBackupItem(name: String) = "local_backup_item_$name"

    fun localBackupSave(name: String) = "local_backup_save_$name"

    fun localBackupDelete(name: String) = "local_backup_delete_$name"

    fun dialogFieldOption(
        index: Int,
        optionIndex: Int,
    ) = "dialog_field_option_${index}_$optionIndex"
}
