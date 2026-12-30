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
package cn.qqtheme.pocketenv

import android.content.Context
import androidx.core.content.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import cn.qqtheme.pocketenv.shared.model.GenImageConfig
import cn.qqtheme.pocketenv.shared.model.ThemeMode
import cn.qqtheme.pocketenv.shared.util.LegacyPrefsMigration
import cn.qqtheme.pocketenv.shared.util.Prefs
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Prefs 的读写往返与旧 SharedPreferences 迁移映射。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PrefsRobolectricTest {
    private val app = RuntimeEnvironment.getApplication()
    private val prefs = Prefs(app)

    @Before
    fun clear() =
        runBlocking {
            prefs.clear()
            LEGACY_FILES.forEach { legacy(it).edit { clear() } }
        }

    @After
    fun cleanLegacy() {
        LEGACY_FILES.forEach { legacy(it).edit { clear() } }
    }

    @Test
    fun `gen-image 三项配置写读往返`() =
        runBlocking {
            prefs.putGenImageConfig(GenImageConfig("https://api.example.com/", "sk-1", "m1"))

            val saved = prefs.genImageConfig()
            assertEquals("https://api.example.com", saved.baseUrl())
            assertEquals("sk-1", saved.apiKey())
            assertEquals("m1", saved.models())

            prefs.clearGenImageConfig()
            assertEquals("", prefs.genImageConfig().baseUrl())
            assertNull(prefs.string(prefs.genImageApiKey))
        }

    @Test
    fun `MCP 勾选按连接器隔离`() =
        runBlocking {
            prefs.putStringSet(prefs.mcpAgents("gen-image"), setOf("claude", "codex"))
            prefs.putStringSet(prefs.mcpAgents("mysql"), setOf("antigravity"))

            assertEquals(setOf("claude", "codex"), prefs.stringSet(prefs.mcpAgents("gen-image")))
            assertEquals(setOf("antigravity"), prefs.stringSet(prefs.mcpAgents("mysql")))
            assertNull(prefs.stringSet(prefs.mcpAgents("missing")))
        }

    @Test
    fun `旧 SharedPreferences 迁移到 DataStore 键`() =
        runBlocking {
            legacy("project").edit { putString("workspace", "~/legacy") }
            legacy("ubox").edit {
                putString("gen_image_base_url", "https://legacy.example.com")
                putString("gen_image_api_key", "sk-old")
                putString("gen_image_models", "old-model")
                putBoolean("ssh_enabled", true)
                putBoolean("saf_access", true)
                putStringSet("mcp_agents_gen-image", setOf("claude"))
            }
            legacy("privacy").edit { putBoolean("privacy_consent_v1", true) }

            val migration = LegacyPrefsMigration(app)
            assertTrue(migration.shouldMigrate(emptyPreferences()))

            val migrated = migration.migrate(emptyPreferences())
            assertEquals("~/legacy", migrated[prefs.workspace])
            assertEquals("https://legacy.example.com", migrated[prefs.genImageBase])
            assertEquals("sk-old", migrated[prefs.genImageApiKey])
            assertEquals("old-model", migrated[prefs.genImageModels])
            assertEquals(true, migrated[prefs.sshEnabled])
            assertEquals(true, migrated[prefs.safGranted])
            assertEquals(true, migrated[prefs.consentGranted])
            assertEquals(setOf("claude"), migrated[prefs.mcpAgents("gen-image")])

            // 标记已写入后不应再次迁移；清理旧文件后标记缺失也不会复活旧值。
            assertFalse(migration.shouldMigrate(migrated))
            migration.cleanUp()
            LEGACY_FILES.forEach { assertTrue(legacy(it).all.isEmpty()) }
        }

    @Test
    fun `主题模式写读往返`() =
        runBlocking {
            prefs.putThemeMode(ThemeMode.DARK)
            assertEquals(ThemeMode.DARK, prefs.themeMode())
            prefs.putThemeMode(ThemeMode.LIGHT)
            assertEquals(ThemeMode.LIGHT, prefs.themeMode())
        }

    @Test
    fun `非法主题值回退跟随系统`() =
        runBlocking {
            prefs.putString(stringPreferencesKey("theme_mode"), "BOGUS")
            assertEquals(ThemeMode.SYSTEM, prefs.themeMode())
        }

    private fun legacy(name: String) = app.getSharedPreferences(name, Context.MODE_PRIVATE)

    private companion object {
        val LEGACY_FILES = listOf("project", "command_store", "ubox", "privacy")
    }
}
