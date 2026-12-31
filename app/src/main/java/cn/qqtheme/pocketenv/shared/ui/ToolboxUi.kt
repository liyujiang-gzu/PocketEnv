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

import android.content.Context
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.model.ToolboxVersions

/**
 * 软件安装目录的文案渲染：model 层只存 string key，这里映射到资源 id。
 *
 * <p>与 [MirrorUi] 同一套做法——model 保持纯数据、无 Android 依赖，需要 Context 的
 * 文案在 UI 层解析。未知 key 原样返回，便于尽早发现漏配的资源。
 */
private fun Context.toolboxString(
    key: String,
    vararg args: Any,
): String {
    val res =
        when (key) {
            Toolbox.SECTION_COMMON_KEY -> R.string.section_common
            Toolbox.SECTION_VCS_KEY -> R.string.section_vcs
            Toolbox.SECTION_LANGUAGE_KEY -> R.string.section_language
            Toolbox.SECTION_BUILD_KEY -> R.string.section_build
            Toolbox.SECTION_CLIENT_KEY -> R.string.section_client
            Toolbox.SECTION_NETWORK_KEY -> R.string.ssh_section_title
            Toolbox.SECTION_DB_KEY -> R.string.section_db
            Toolbox.SECTION_DEPLOY_KEY -> R.string.section_deploy
            "group_android_ndk" -> R.string.group_android_ndk
            "group_android_sdk" -> R.string.group_android_sdk
            "group_go" -> R.string.group_go
            "group_mysql" -> R.string.group_mysql
            "group_node" -> R.string.group_node
            "group_openjdk" -> R.string.group_openjdk
            "group_php" -> R.string.group_php
            "group_python" -> R.string.group_python
            "settings_section_agent_os" -> R.string.settings_section_agent_os
            "settings_section_ai_agents" -> R.string.settings_section_ai_agents
            "settings_section_other_agents" -> R.string.settings_section_other_agents
            "settings_section_mcp" -> R.string.settings_section_mcp
            "tool_ai_search_mcp_summary" -> R.string.tool_ai_search_mcp_summary
            "tool_ai_search_mcp_title" -> R.string.tool_ai_search_mcp_title
            "tool_androidndk_summary" -> R.string.tool_androidndk_summary
            "tool_androidndk_title" -> R.string.tool_androidndk_title
            "tool_androidsdk37_summary" -> R.string.tool_androidsdk37_summary
            "tool_androidsdk37_title" -> R.string.tool_androidsdk37_title
            "tool_androidsdk_summary" -> R.string.tool_androidsdk_summary
            "tool_androidsdk_title" -> R.string.tool_androidsdk_title
            "tool_antigravity_summary" -> R.string.tool_antigravity_summary
            "tool_antigravity_title" -> R.string.tool_antigravity_title
            "tool_aster_summary" -> R.string.tool_aster_summary
            "tool_aster_title" -> R.string.tool_aster_title
            "tool_build_summary" -> R.string.tool_build_summary
            "tool_build_title" -> R.string.tool_build_title
            "tool_claude_summary" -> R.string.tool_claude_summary
            "tool_claude_title" -> R.string.tool_claude_title
            "tool_cli_summary" -> R.string.tool_cli_summary
            "tool_cli_title" -> R.string.tool_cli_title
            "tool_codebuddy_summary" -> R.string.tool_codebuddy_summary
            "tool_codebuddy_title" -> R.string.tool_codebuddy_title
            "tool_codex_summary" -> R.string.tool_codex_summary
            "tool_codex_title" -> R.string.tool_codex_title
            "tool_composer_summary" -> R.string.tool_composer_summary
            "tool_composer_title" -> R.string.tool_composer_title
            "tool_copilot_summary" -> R.string.tool_copilot_summary
            "tool_copilot_title" -> R.string.tool_copilot_title
            "tool_pi_summary" -> R.string.tool_pi_summary
            "tool_pi_title" -> R.string.tool_pi_title
            "tool_ffmpeg_skill_summary" -> R.string.tool_ffmpeg_skill_summary
            "tool_ffmpeg_skill_title" -> R.string.tool_ffmpeg_skill_title
            "tool_flutter_summary" -> R.string.tool_flutter_summary
            "tool_flutter_title" -> R.string.tool_flutter_title
            "tool_forgejo_summary" -> R.string.tool_forgejo_summary
            "tool_forgejo_title" -> R.string.tool_forgejo_title
            "tool_gen_image_summary" -> R.string.tool_gen_image_summary
            "tool_gen_image_title" -> R.string.tool_gen_image_title
            "tool_git_summary" -> R.string.tool_git_summary
            "tool_git_title" -> R.string.tool_git_title
            "tool_gitee_summary" -> R.string.tool_gitee_summary
            "tool_gitee_title" -> R.string.tool_gitee_title
            "tool_github_summary" -> R.string.tool_github_summary
            "tool_github_title" -> R.string.tool_github_title
            "tool_gitea_summary" -> R.string.tool_gitea_summary
            "tool_gitea_title" -> R.string.tool_gitea_title
            "tool_grok_summary" -> R.string.tool_grok_summary
            "tool_grok_title" -> R.string.tool_grok_title
            "tool_golang_summary" -> R.string.tool_golang_summary
            "tool_golang_title" -> R.string.tool_golang_title
            "tool_gradle9_summary" -> R.string.tool_gradle9_summary
            "tool_gradle9_title" -> R.string.tool_gradle9_title
            "tool_jdk17_summary" -> R.string.tool_jdk17_summary
            "tool_jdk17_title" -> R.string.tool_jdk17_title
            "tool_jdk21_summary" -> R.string.tool_jdk21_summary
            "tool_jdk21_title" -> R.string.tool_jdk21_title
            "tool_kilo_summary" -> R.string.tool_kilo_summary
            "tool_kilo_title" -> R.string.tool_kilo_title
            "tool_kiro_summary" -> R.string.tool_kiro_summary
            "tool_kiro_title" -> R.string.tool_kiro_title
            "tool_make_summary" -> R.string.tool_make_summary
            "tool_make_title" -> R.string.tool_make_title
            "tool_maven3_summary" -> R.string.tool_maven3_summary
            "tool_maven3_title" -> R.string.tool_maven3_title
            "tool_mingw_summary" -> R.string.tool_mingw_summary
            "tool_mingw_title" -> R.string.tool_mingw_title
            "tool_mysql57_summary" -> R.string.tool_mysql57_summary
            "tool_mysql57_title" -> R.string.tool_mysql57_title
            "tool_mysql_summary" -> R.string.tool_mysql_summary
            "tool_mysql_title" -> R.string.tool_mysql_title
            "tool_neo4j_summary" -> R.string.tool_neo4j_summary
            "tool_neo4j_title" -> R.string.tool_neo4j_title
            "tool_mongodb_summary" -> R.string.tool_mongodb_summary
            "tool_mongodb_title" -> R.string.tool_mongodb_title
            "tool_sys_summary" -> R.string.tool_sys_summary
            "tool_sys_title" -> R.string.tool_sys_title
            "tool_edit_summary" -> R.string.tool_edit_summary
            "tool_edit_title" -> R.string.tool_edit_title
            "tool_dnsmasq_summary" -> R.string.tool_dnsmasq_summary
            "tool_dnsmasq_title" -> R.string.tool_dnsmasq_title
            "tool_mkcert_summary" -> R.string.tool_mkcert_summary
            "tool_mkcert_title" -> R.string.tool_mkcert_title
            "tool_pyinfra_summary" -> R.string.tool_pyinfra_summary
            "tool_pyinfra_title" -> R.string.tool_pyinfra_title
            "tool_ansible_summary" -> R.string.tool_ansible_summary
            "tool_ansible_title" -> R.string.tool_ansible_title
            "tool_woodpecker_summary" -> R.string.tool_woodpecker_summary
            "tool_woodpecker_title" -> R.string.tool_woodpecker_title
            "tool_rehearse_summary" -> R.string.tool_rehearse_summary
            "tool_rehearse_title" -> R.string.tool_rehearse_title
            "tool_actrun_summary" -> R.string.tool_actrun_summary
            "tool_actrun_title" -> R.string.tool_actrun_title
            "tool_ainovel_summary" -> R.string.tool_ainovel_summary
            "tool_ainovel_title" -> R.string.tool_ainovel_title
            "tool_net_summary" -> R.string.tool_net_summary
            "tool_net_title" -> R.string.tool_net_title
            "tool_nginx_summary" -> R.string.tool_nginx_summary
            "tool_nginx_title" -> R.string.tool_nginx_title
            "tool_node_summary" -> R.string.tool_node_summary
            "tool_node_title" -> R.string.tool_node_title
            "tool_node24_summary" -> R.string.tool_node24_summary
            "tool_node24_title" -> R.string.tool_node24_title
            "tool_node26_summary" -> R.string.tool_node26_summary
            "tool_node26_title" -> R.string.tool_node26_title
            "tool_playwright_mcp_summary" -> R.string.tool_playwright_mcp_summary
            "tool_playwright_mcp_title" -> R.string.tool_playwright_mcp_title
            "tool_playwright_summary" -> R.string.tool_playwright_summary
            "tool_playwright_title" -> R.string.tool_playwright_title
            "tool_open_code_review_summary" -> R.string.tool_open_code_review_summary
            "tool_open_code_review_title" -> R.string.tool_open_code_review_title
            "tool_opencode_summary" -> R.string.tool_opencode_summary
            "tool_opencode_title" -> R.string.tool_opencode_title
            "tool_opensearch_summary" -> R.string.tool_opensearch_summary
            "tool_opensearch_title" -> R.string.tool_opensearch_title
            "tool_php_summary" -> R.string.tool_php_summary
            "tool_php_title" -> R.string.tool_php_title
            "tool_postgres_summary" -> R.string.tool_postgres_summary
            "tool_postgres_title" -> R.string.tool_postgres_title
            "tool_python_summary" -> R.string.tool_python_summary
            "tool_python_title" -> R.string.tool_python_title
            "tool_python313_summary" -> R.string.tool_python313_summary
            "tool_python313_title" -> R.string.tool_python313_title
            "tool_python314_summary" -> R.string.tool_python314_summary
            "tool_python314_title" -> R.string.tool_python314_title
            "tool_python315_summary" -> R.string.tool_python315_summary
            "tool_python315_title" -> R.string.tool_python315_title
            "tool_qodercn_summary" -> R.string.tool_qodercn_summary
            "tool_qodercn_title" -> R.string.tool_qodercn_title
            "tool_qodercli_summary" -> R.string.tool_qodercli_summary
            "tool_qodercli_title" -> R.string.tool_qodercli_title
            "tool_trae_summary" -> R.string.tool_trae_summary
            "tool_trae_title" -> R.string.tool_trae_title
            "tool_qwen_summary" -> R.string.tool_qwen_summary
            "tool_qwen_title" -> R.string.tool_qwen_title
            "tool_mimo_summary" -> R.string.tool_mimo_summary
            "tool_mimo_title" -> R.string.tool_mimo_title
            "tool_codewhale_summary" -> R.string.tool_codewhale_summary
            "tool_codewhale_title" -> R.string.tool_codewhale_title
            "tool_dsh_summary" -> R.string.tool_dsh_summary
            "tool_dsh_title" -> R.string.tool_dsh_title
            "tool_redis_summary" -> R.string.tool_redis_summary
            "tool_redis_title" -> R.string.tool_redis_title
            "tool_rust_summary" -> R.string.tool_rust_summary
            "tool_rust_title" -> R.string.tool_rust_title
            "tool_rustfs_summary" -> R.string.tool_rustfs_summary
            "tool_rustfs_title" -> R.string.tool_rustfs_title
            "tool_sculta_3d_summary" -> R.string.tool_sculta_3d_summary
            "tool_sculta_3d_title" -> R.string.tool_sculta_3d_title
            "tool_pnpm_summary" -> R.string.tool_pnpm_summary
            "tool_pnpm_title" -> R.string.tool_pnpm_title
            "tool_uv_summary" -> R.string.tool_uv_summary
            "tool_uv_title" -> R.string.tool_uv_title
            else -> return key
        }
    return if (args.isEmpty()) getString(res) else getString(res, *args)
}

/** 当前界面语言代码（如 zh / en）：工具目录据此显隐语言限定条目。 */
fun Context.toolboxLanguage(): String = resources.configuration.locales[0].language

/** 工具标题：多版本运行时用模型版本号填充资源占位符。 */
fun Toolbox.Tool.title(context: Context): String =
    when (kind()) {
        Toolbox.Kind.NODE -> context.toolboxString(titleKey(), ToolboxVersions.nodeVersion(id()))
        Toolbox.Kind.PYTHON ->
            context.toolboxString(titleKey(), ToolboxVersions.majorMinor(ToolboxVersions.pythonVersion(id())))
        else -> context.toolboxString(titleKey())
    }

/** 工具简介：多版本运行时用模型版本号填充资源占位符。 */
fun Toolbox.Tool.summary(context: Context): String =
    when (kind()) {
        Toolbox.Kind.NODE -> context.toolboxString(summaryKey(), ToolboxVersions.nodeVersion(id()))
        Toolbox.Kind.PYTHON -> context.toolboxString(summaryKey(), ToolboxVersions.pythonVersion(id()))
        else -> context.toolboxString(summaryKey())
    }

/** 分区标题。 */
fun Toolbox.Section.title(context: Context): String = context.toolboxString(titleKey())

/** 多版本分组的标题。 */
fun Toolbox.VersionGroup.title(context: Context): String = context.toolboxString(titleKey())
