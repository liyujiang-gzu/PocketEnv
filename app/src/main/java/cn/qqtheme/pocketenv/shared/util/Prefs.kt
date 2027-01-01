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
package cn.qqtheme.pocketenv.shared.util

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import androidx.datastore.core.DataMigration
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import cn.qqtheme.pocketenv.shared.model.AppLanguage
import cn.qqtheme.pocketenv.shared.model.GenImageConfig
import cn.qqtheme.pocketenv.shared.model.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

private const val TAG = "Prefs"

private const val KEY_CONSENT = "consent_granted"
private const val KEY_SAF = "saf_granted"
private const val KEY_SSH_ENABLED = "ssh_enabled"
private const val KEY_KEEP_AWAKE = "keep_awake"
private const val KEY_WORKSPACE = "workspace"
private const val KEY_THEME_MODE = "theme_mode"
private const val KEY_LANGUAGE = "app_language"
private const val KEY_GEN_IMAGE_BASE = "gen_image_base_url"
private const val KEY_GEN_IMAGE_API_KEY = "gen_image_api_key"
private const val KEY_GEN_IMAGE_MODELS = "gen_image_models"
private const val KEY_MCP_AGENTS_PREFIX = "mcp_agents_"
private const val KEY_MCP_AI_SEARCH_REGION = "mcp_ai_search_region"
private const val KEY_FFMPEG_SKILL_ROOTS = "ffmpeg_skill_roots"
private const val KEY_PLAYWRIGHT_BROWSER = "playwright_browser_choice"
private const val KEY_PLAYWRIGHT_DEVICE = "playwright_device_choice"
private const val KEY_LEGACY_MIGRATED = "legacy_prefs_migrated"

private val K_CONSENT: Preferences.Key<Boolean> = booleanPreferencesKey(KEY_CONSENT)
private val K_SAF: Preferences.Key<Boolean> = booleanPreferencesKey(KEY_SAF)
private val K_SSH_ENABLED: Preferences.Key<Boolean> = booleanPreferencesKey(KEY_SSH_ENABLED)
private val K_KEEP_AWAKE: Preferences.Key<Boolean> = booleanPreferencesKey(KEY_KEEP_AWAKE)
private val K_WORKSPACE: Preferences.Key<String> = stringPreferencesKey(KEY_WORKSPACE)
private val K_THEME_MODE: Preferences.Key<String> = stringPreferencesKey(KEY_THEME_MODE)
private val K_LANGUAGE: Preferences.Key<String> = stringPreferencesKey(KEY_LANGUAGE)
private val K_GEN_IMAGE_BASE: Preferences.Key<String> = stringPreferencesKey(KEY_GEN_IMAGE_BASE)
private val K_GEN_IMAGE_API_KEY: Preferences.Key<String> = stringPreferencesKey(KEY_GEN_IMAGE_API_KEY)
private val K_GEN_IMAGE_MODELS: Preferences.Key<String> = stringPreferencesKey(KEY_GEN_IMAGE_MODELS)
private val K_LEGACY_MIGRATED: Preferences.Key<Boolean> = booleanPreferencesKey(KEY_LEGACY_MIGRATED)
private val K_PLAYWRIGHT_BROWSER: Preferences.Key<String> = stringPreferencesKey(KEY_PLAYWRIGHT_BROWSER)
private val K_PLAYWRIGHT_DEVICE: Preferences.Key<String> = stringPreferencesKey(KEY_PLAYWRIGHT_DEVICE)

// 全局 DataStore 委托：以 Context 为接收者，返回共享的偏好实例（preferencesDataStore 最简写法），
// 底层为 protobuf 文件，而非 SharedPreferences XML；并导入旧 SharedPreferences 数据。
private val Context.prefsDataStore by preferencesDataStore(
    name = "pocketenv",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
    produceMigrations = { context -> listOf(LegacyPrefsMigration(context)) },
)

/**
 * 偏好持久化中枢：基于 Jetpack DataStore（Prefs 版）实现，
 * 存储文件为 protobuf（非 SharedPreferences 的 XML），写入通过
 * [preferencesDataStore] 委托。
 *
 * <p>统一持有各偏好键与 DataStore 实例，各消费方（SafAccess/
 * ConsentSection/SshManager/ProjectViewModel）经本类读写，
 * 不再各自打开 SharedPreferences。
 *
 * <p>DataStore 为异步：所有读写均 suspend，主线程即时读的调用方改协程。
 * 旧版 SharedPreferences 数据由 [LegacyPrefsMigration] 一次性迁移。
 *
 * @param context 应用或组件上下文，仅用于定位偏好文件；
 *   内部改用 applicationContext，避免持有 Activity 造成泄漏。
 */
class Prefs(
    context: Context,
) {
    // applicationContext 供主题/语言偏好镜像写 SharedPreferences（attachBaseContext 同步读）；
    // 其余场景不使用，且不保留对入参 Activity 的引用，规避长生命周期泄漏。
    private val appContext: Context = context.applicationContext

    // 只取自 applicationContext，且不保留对入参的引用，规避长生命周期泄漏。
    private val dataStore = appContext.prefsDataStore

    /** 隐私与数据收集同意状态。 */
    val consentGranted: Preferences.Key<Boolean> = K_CONSENT

    /** SAF 授权（ubuntu rootfs 下载）。 */
    val safGranted: Preferences.Key<Boolean> = K_SAF

    /** SSH 服务启停标记（崩溃恢复用）。 */
    val sshEnabled: Preferences.Key<Boolean> = K_SSH_ENABLED

    /** 熄屏保活设置（缺键视为开启）。 */
    val keepAwake: Preferences.Key<Boolean> = K_KEEP_AWAKE

    /** 项目工作区路径。 */
    val workspace: Preferences.Key<String> = K_WORKSPACE

    /** Gen Image 服务地址。 */
    val genImageBase: Preferences.Key<String> = K_GEN_IMAGE_BASE

    /** Gen Image 访问密钥。 */
    val genImageApiKey: Preferences.Key<String> = K_GEN_IMAGE_API_KEY

    /** Gen Image 默认模型。 */
    val genImageModels: Preferences.Key<String> = K_GEN_IMAGE_MODELS

    /** 某连接器上次勾选的智能体 id 集合。 */
    fun mcpAgents(toolId: String): Preferences.Key<Set<String>> = stringSetPreferencesKey(KEY_MCP_AGENTS_PREFIX + toolId)

    /** AI 搜索连接器的区域（"cn"=中国大陆 / "intl"=国际），决定注入 SEARCH_REGION 与否。 */
    fun mcpAiSearchRegion(): Preferences.Key<String> = stringPreferencesKey(KEY_MCP_AI_SEARCH_REGION)

    /** 视频编辑连接器的视频存储路径（注入 FFMPEG_SKILL_ROOTS）。 */
    fun ffmpegSkillRoots(): Preferences.Key<String> = stringPreferencesKey(KEY_FFMPEG_SKILL_ROOTS)

    /** Playwright 上次选择的浏览器（配置弹窗恢复用）。 */
    val playwrightBrowserChoice: Preferences.Key<String> = K_PLAYWRIGHT_BROWSER

    /** Playwright 上次选择的设备名称（配置弹窗恢复用）。 */
    val playwrightDeviceChoice: Preferences.Key<String> = K_PLAYWRIGHT_DEVICE

    /** 读取应用主题模式；缺失或非法值一律回退跟随系统，不抛异常。 */
    suspend fun themeMode(): ThemeMode =
        when (string(K_THEME_MODE)) {
            "LIGHT" -> ThemeMode.LIGHT
            "DARK" -> ThemeMode.DARK
            else -> ThemeMode.SYSTEM
        }

    /** 读取界面语言；缺失或非法值回退跟随系统。 */
    suspend fun language(): AppLanguage = AppLanguage.fromName(string(K_LANGUAGE))

    /** 持久化界面语言，并同步镜像到 SharedPreferences（attachBaseContext 同步读，见 LocaleOverride）。 */
    suspend fun putLanguage(language: AppLanguage) {
        putString(K_LANGUAGE, language.name)
        mirrorLanguageToSp(language)
    }

    /**
     * 交互切换语言：同步写镜像供立即重建 Activity 时 attachBaseContext 读取，
     * 并在进程级作用域落盘 DataStore，避免页面重建/退出取消写请求。
     */
    fun persistLanguage(language: AppLanguage) {
        mirrorLanguageToSp(language)
        updateInBackground(block = { it[K_LANGUAGE] = language.name })
    }

    /** 同步写入界面语言镜像。 */
    fun mirrorLanguageToSp(language: AppLanguage) {
        appContext
            .getSharedPreferences(AppLanguage.MIRROR_SP, Context.MODE_PRIVATE)
            .edit { putString(AppLanguage.MIRROR_KEY, language.name) }
    }

    /** 读取 Playwright 上次选择的浏览器；未选过返回空串。 */
    suspend fun playwrightBrowserChoice(): String = string(K_PLAYWRIGHT_BROWSER).orEmpty()

    /** 持久化 Playwright 上次选择的浏览器。 */
    suspend fun putPlaywrightBrowserChoice(key: String) {
        putString(K_PLAYWRIGHT_BROWSER, key)
    }

    /** 读取 Playwright 上次选择的设备名称；未选过返回空串。 */
    suspend fun playwrightDeviceChoice(): String = string(K_PLAYWRIGHT_DEVICE).orEmpty()

    /** 持久化 Playwright 上次选择的设备名称。 */
    suspend fun putPlaywrightDeviceChoice(device: String) {
        putString(K_PLAYWRIGHT_DEVICE, device)
    }

    /** 持久化应用主题模式，并同步镜像到 SharedPreferences（闪屏在 attachBaseContext 时同步读，见 ThemeOverride）。 */
    suspend fun putThemeMode(mode: ThemeMode) {
        putString(K_THEME_MODE, mode.name)
        mirrorThemeModeToSp(mode)
    }

    /** 把主题模式回填到 SharedPreferences 镜像（老用户 DataStore 已有值而镜像缺失时，由 restorePersistedTheme 调用）。 */
    fun mirrorThemeModeToSp(mode: ThemeMode) {
        appContext
            .getSharedPreferences(ThemeMode.MIRROR_SP, Context.MODE_PRIVATE)
            .edit { putString(ThemeMode.MIRROR_KEY, mode.name) }
        // API 31+ 同步系统侧应用夜间模式，保证冷启动系统闪屏也按偏好解析
        applyApplicationNightMode(appContext, mode)
    }

    /** 读取 Gen Image 配置；未保存的项为空串，便于表单原样预填。 */
    suspend fun genImageConfig(): GenImageConfig {
        val prefs = snapshot()
        return GenImageConfig(
            prefs?.get(K_GEN_IMAGE_BASE),
            prefs?.get(K_GEN_IMAGE_API_KEY),
            prefs?.get(K_GEN_IMAGE_MODELS),
        )
    }

    /** 三项配置单事务写入，避免进程中断后留下混合旧值。 */
    suspend fun putGenImageConfig(config: GenImageConfig) =
        edit {
            it[K_GEN_IMAGE_BASE] = config.baseUrl()
            it[K_GEN_IMAGE_API_KEY] = config.apiKey()
            it[K_GEN_IMAGE_MODELS] = config.models()
        }

    /** 三项配置单事务清除。 */
    suspend fun clearGenImageConfig() =
        edit {
            it.remove(K_GEN_IMAGE_BASE)
            it.remove(K_GEN_IMAGE_API_KEY)
            it.remove(K_GEN_IMAGE_MODELS)
        }

    suspend fun string(key: Preferences.Key<String>): String? = snapshot()?.get(key)

    suspend fun boolean(key: Preferences.Key<Boolean>): Boolean = booleanOrNull(key) ?: false

    suspend fun stringSet(key: Preferences.Key<Set<String>>): Set<String>? = snapshot()?.get(key)

    suspend fun booleanOrNull(key: Preferences.Key<Boolean>): Boolean? = snapshot()?.get(key)

    suspend fun putString(
        key: Preferences.Key<String>,
        value: String,
    ) = edit { it[key] = value }

    suspend fun putBoolean(
        key: Preferences.Key<Boolean>,
        value: Boolean,
    ) = edit { it[key] = value }

    /**
     * 多键写入合并为一次事务，避免逐键提交产生中间状态。
     *
     * @return 是否写入成功；IO 失败只记日志，由调用方决定是否提示用户。
     */
    suspend fun update(block: suspend (MutablePreferences) -> Unit): Boolean =
        withContext(Dispatchers.IO) {
            try {
                dataStore.edit(block)
                true
            } catch (e: IOException) {
                Log.w(TAG, "写入偏好失败", e)
                false
            }
        }

    /**
     * 后台写入偏好：不阻塞调用方，也不随页面销毁取消。
     *
     * <p>页面退出时组合作用域即被取消，用它发起的写请求可能半途夭折；偏好写是毫秒级
     * 操作，交给进程级作用域跑完更可靠。
     *
     * @param onResult 写入结束后回调是否成功，运行在 IO 线程。
     */
    fun updateInBackground(
        block: suspend (MutablePreferences) -> Unit,
        onResult: (Boolean) -> Unit = {},
    ) {
        writeScope.launch { onResult(update(block)) }
    }

    suspend fun putStringSet(
        key: Preferences.Key<Set<String>>,
        value: Set<String>,
    ) = edit { it[key] = value }

    /** 清空全部偏好（测试隔离用）。 */
    suspend fun clear() = edit { it.clear() }

    /**
     * 整份偏好快照：需要多键一致读取时用它，避免逐键各读一次读到混合状态。
     *
     * <p>读失败按「无数据」处理，避免偏好损坏直接击穿调用方；写失败记录后继续。
     */
    suspend fun snapshot(): Preferences? =
        withContext(Dispatchers.IO) {
            try {
                dataStore.data.firstOrNull()
            } catch (e: IOException) {
                Log.w(TAG, "读取偏好失败", e)
                null
            }
        }

    // 写入固定在 IO 调度器执行（见 update）：避免把调用方（如 Main）上下文带入 DataStore
    // 单写 actor，主线程被阻塞时该续体不恢复会占住写槽导致后续写永久挂起。
    // 不关心写入结果的调用方用它，判断成功与否用 update。
    private suspend fun edit(block: suspend (MutablePreferences) -> Unit) {
        update(block)
    }

    private companion object {
        /** 偏好写入的进程级作用域：跨页面存活，避免写请求随页面销毁被取消。 */
        val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}

/**
 * 一次性迁移旧 SharedPreferences 文件到 DataStore。
 *
 * <p>旧版本把偏好分散在 project/command_store/ubox/privacy 四个文件；
 * 部分键名与新键不同（saf_access→saf_granted、privacy_consent_v1→consent_granted），
 * 故逐键显式映射；用标记键保证只导入一次。command_store 的快捷命令功能已移除，
 * 其中旧数据不再迁移，仅随其余旧文件一并清理。
 */
internal class LegacyPrefsMigration(
    private val context: Context,
) : DataMigration<Preferences> {
    override suspend fun shouldMigrate(currentData: Preferences): Boolean = currentData[K_LEGACY_MIGRATED] != true && LEGACY_FILES.any { legacy(it).all.isNotEmpty() }

    override suspend fun migrate(currentData: Preferences): Preferences {
        val target = currentData.toMutablePreferences()
        legacy("project").getString("workspace", null)?.let { target.putIfMissing(K_WORKSPACE, it) }

        val ubox = legacy("ubox")
        ubox.getString("gen_image_base_url", null)?.let { target.putIfMissing(K_GEN_IMAGE_BASE, it) }
        ubox.getString("gen_image_api_key", null)?.let { target.putIfMissing(K_GEN_IMAGE_API_KEY, it) }
        ubox.getString("gen_image_models", null)?.let { target.putIfMissing(K_GEN_IMAGE_MODELS, it) }
        if (ubox.getBoolean("ssh_enabled", false)) target.putIfMissing(K_SSH_ENABLED, true)
        if (ubox.getBoolean("saf_access", false)) target.putIfMissing(K_SAF, true)
        for ((name, value) in ubox.all) {
            @Suppress("UNCHECKED_CAST")
            val ids = value as? Set<String> ?: continue
            if (name.startsWith(KEY_MCP_AGENTS_PREFIX)) {
                target.putIfMissing(stringSetPreferencesKey(name), ids)
            }
        }
        if (legacy("privacy").getBoolean("privacy_consent_v1", false)) target.putIfMissing(K_CONSENT, true)

        target[K_LEGACY_MIGRATED] = true
        return target
    }

    override suspend fun cleanUp() {
        LEGACY_FILES.forEach { legacy(it).edit { clear() } }
    }

    private fun legacy(name: String): SharedPreferences = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    private companion object {
        val LEGACY_FILES = listOf("project", "command_store", "ubox", "privacy")
    }
}

private fun <T> MutablePreferences.putIfMissing(
    key: Preferences.Key<T>,
    value: T,
) {
    if (this[key] == null) this[key] = value
}
