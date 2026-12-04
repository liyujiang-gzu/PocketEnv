package dev.ubox.pocketenv.ui.compose.components

/** UI 与 Robolectric 测试共享的稳定标识，避免依赖可见文案。 */
object TestTags {
  const val HUB_MENU = "hub_menu"
  const val HUB_WORKSPACE = "hub_workspace"
  const val HUB_CLONE = "hub_clone"
  const val HUB_NEW = "hub_new"
  const val HUB_EMPTY = "hub_empty"
  const val HUB_RETRY_AGENTS = "hub_retry_agents"

  const val INSTALL_NEXT = "install_next"
  const val INSTALL_CANCEL = "install_cancel"
  const val INSTALL_CUSTOM_URL = "install_custom_url"
  const val INSTALL_CUSTOM_ERROR = "install_custom_error"
  const val INSTALL_CUSTOM_SHA = "install_custom_sha"
  const val INSTALL_CUSTOM_SHA_ERROR = "install_custom_sha_error"
  const val INSTALL_CUSTOM_SHA_WARNING = "install_custom_sha_warning"
  const val INSTALL_RETRY = "install_retry"
  const val INSTALL_BACK_TO_SOURCE = "install_back_to_source"
  const val INSTALL_PROGRESS = "install_progress"
  const val INSTALL_APT_NEXT = "install_apt_next"
  const val INSTALL_TOOLS_START = "install_tools_start"
  const val INSTALL_TOOLS_SKIP = "install_tools_skip"
  const val INSTALL_TOOLS_CHANGE_APT = "install_tools_change_apt"

  const val BACK = "top_back"
  const val LICENSE_EMPTY = "license_empty"
  const val SSH_TOGGLE = "ssh_toggle"
  const val TERMINAL_VIEW = "terminal_view"
  const val TERMINAL_MENU = "terminal_menu"
  const val TERMINAL_DRAWER_OUTSIDE = "terminal_drawer_outside"

  const val DIALOG_CONFIRM = "dialog_confirm"
  const val DIALOG_CANCEL = "dialog_cancel"
  const val DIALOG_INPUT = "dialog_input"

  fun source(index: Int) = "install_source_$index"
  fun aptSource(index: Int) = "install_apt_source_$index"
  fun project(name: String) = "project_$name"
  fun license(index: Int) = "license_$index"
  fun tool(id: String) = "tool_$id"
  fun toolConfig(id: String) = "tool_config_$id"
  fun settingsRow(name: String) = "settings_row_$name"
  fun extraKey(key: String) = "extra_key_${key.trim()}"
  fun sessionSwitch(index: Int) = "session_switch_$index"
  fun dialogItem(index: Int) = "dialog_item_$index"
  fun dialogField(index: Int) = "dialog_field_$index"
}