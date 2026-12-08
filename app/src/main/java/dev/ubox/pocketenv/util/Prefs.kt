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
package dev.ubox.pocketenv.util

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.firstOrNull

// 全局 DataStore 委托：以 Context 为接收者，返回共享的偏好实例。
private val Context.prefsDataStore by preferencesDataStore(name = "pocketenv")

/**
 * 偏好持久化中枢：SharedPreferences 替换为 DataStore（Preferences 版）。
 *
 * <p>统一持有各偏好键与 DataStore 实例，各消费方（[CommandStore]/
 * SafAccess/ConsentSection/SshManager/ProjectViewModel）经本类读写，
 * 不再各自打开 SharedPreferences。
 *
 * <p>DataStore 为异步：所有读写均 suspend，主线程即时读的调用方改协程。
 *
 * @param context 应用或组件上下文，仅用于定位偏好文件；
 *   内部改用 applicationContext，避免持有 Activity 造成泄漏。
 */
class Prefs(
    context: Context,
) {
    // 只取自 applicationContext，且不保留对入参的引用，规避长生命周期泄漏。
    private val dataStore = context.applicationContext.prefsDataStore

    /** 快捷命令 JSON（[CommandStore] 编码格式）。 */
    val commandJson: Preferences.Key<String> = stringPreferencesKey(KEY_COMMANDS)

    /** 隐私与数据收集同意状态。 */
    val consentGranted: Preferences.Key<Boolean> = booleanPreferencesKey(KEY_CONSENT)

    /** SAF 授权（ubuntu rootfs 下载）。 */
    val safGranted: Preferences.Key<Boolean> = booleanPreferencesKey(KEY_SAF)

    /** SSH 服务启停标记（崩溃恢复用）。 */
    val sshEnabled: Preferences.Key<Boolean> = booleanPreferencesKey(KEY_SSH_ENABLED)

    /** 项目工作区路径。 */
    val workspace: Preferences.Key<String> = stringPreferencesKey(KEY_WORKSPACE)

    /** Gen Image 服务地址。 */
    val genImageBase: Preferences.Key<String> = stringPreferencesKey(KEY_GEN_IMAGE_BASE)

    /** Gen Image 访问密钥。 */
    val genImageApiKey: Preferences.Key<String> = stringPreferencesKey(KEY_GEN_IMAGE_API_KEY)

    /** Gen Image 默认模型。 */
    val genImageModels: Preferences.Key<String> = stringPreferencesKey(KEY_GEN_IMAGE_MODELS)

    /** 某连接器上次勾选的智能体 id 集合。 */
    fun mcpAgents(toolId: String): Preferences.Key<Set<String>> = stringSetPreferencesKey(KEY_MCP_AGENTS_PREFIX + toolId)

    suspend fun string(key: Preferences.Key<String>): String? {
        val prefs = dataStore.data.firstOrNull() ?: return null
        return prefs[key] as? String
    }

    suspend fun boolean(key: Preferences.Key<Boolean>): Boolean {
        val prefs = dataStore.data.firstOrNull() ?: return false
        return prefs[key] as? Boolean ?: false
    }

    suspend fun stringSet(key: Preferences.Key<Set<String>>): Set<String>? {
        val prefs = dataStore.data.firstOrNull() ?: return null
        return prefs[key] as? Set<String>
    }

    suspend fun putString(
        key: Preferences.Key<String>,
        value: String,
    ) {
        dataStore.edit { it[key] = value }
    }

    suspend fun putBoolean(
        key: Preferences.Key<Boolean>,
        value: Boolean,
    ) {
        dataStore.edit { it[key] = value }
    }

    suspend fun putStringSet(
        key: Preferences.Key<Set<String>>,
        value: Set<String>,
    ) {
        dataStore.edit { it[key] = value }
    }

    suspend fun remove(key: Preferences.Key<*>) {
        dataStore.edit { it.remove(key) }
    }

    /** 清空全部偏好（测试隔离用）。 */
    suspend fun clear() {
        dataStore.edit { it.clear() }
    }

    companion object {
        private const val KEY_COMMANDS = "commands"
        private const val KEY_CONSENT = "consent_granted"
        private const val KEY_SAF = "saf_granted"
        private const val KEY_SSH_ENABLED = "ssh_enabled"
        private const val KEY_WORKSPACE = "workspace"
        private const val KEY_GEN_IMAGE_BASE = "gen_image_base_url"
        private const val KEY_GEN_IMAGE_API_KEY = "gen_image_api_key"
        private const val KEY_GEN_IMAGE_MODELS = "gen_image_models"
        private const val KEY_MCP_AGENTS_PREFIX = "mcp_agents_"
    }
}
