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
package cn.qqtheme.pocketenv.shared.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.GitChangeKind
import cn.qqtheme.pocketenv.shared.state.ChangeSetMode
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.state.OSSProFeature
import cn.qqtheme.pocketenv.shared.state.Pro
import cn.qqtheme.pocketenv.shared.state.ProFeature
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ComponentsTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun 条目卡片点击回调() {
        var clicks = 0
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                ItemCard(title = "web", subtitle = "Vue 3", onClick = { clicks++ })
            }
        }
        compose.onNodeWithText("web").performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun 分区标题与内容卡片展示() {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                Column {
                    SectionHeader("项目")
                    ContentCard { Text("内容") }
                }
            }
        }
        compose.onNodeWithText("项目").assertIsDisplayed()
        compose.onNodeWithText("内容").assertIsDisplayed()
    }

    @Test
    fun 确认弹窗点击确认后回调() {
        var confirmed = false
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketDialog(
                    DialogState.Confirm(
                        title = "删除项目",
                        message = "不可撤销",
                        confirmLabel = "删除",
                        danger = true,
                    ),
                    onEvent = { event -> if (event is DialogEvent.ConfirmPressed) confirmed = true },
                )
            }
        }
        compose.onNodeWithTag(TestTags.DIALOG_CONFIRM).performClick()
        assertTrue(confirmed)
    }

    @Test
    fun 本地备份弹窗展示元数据并回传逐文件操作() {
        val events = mutableListOf<DialogEvent>()
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketDialog(
                    DialogState.LocalBackups(
                        title = "有 Ubuntu 备份尚未持久化",
                        message = "仅保存在应用专属目录",
                        items =
                            listOf(
                                DialogState.LocalBackupItem(
                                    id = "ubuntu-delta-20260101-120000.tar.gz",
                                    name = "ubuntu-delta-20260101-120000.tar.gz",
                                    category = "Ubuntu 环境备份",
                                    hash = "hash：abc",
                                    time = "时间：2026-01-01 12:00:00",
                                    size = "大小：1.0 MB",
                                ),
                            ),
                        saveLabel = "持久保存",
                        deleteLabel = "删除备份",
                        dismissLabel = "稍后处理",
                    ),
                    onEvent = { events += it },
                )
            }
        }
        compose.onNodeWithText("ubuntu-delta-20260101-120000.tar.gz").assertIsDisplayed()
        compose.onNodeWithText("Ubuntu 环境备份").assertIsDisplayed()
        compose.onNodeWithText("hash：abc").assertIsDisplayed()
        compose.onNodeWithText("时间：2026-01-01 12:00:00").assertIsDisplayed()
        compose.onNodeWithText("大小：1.0 MB").assertIsDisplayed()
        compose.onNodeWithTag(TestTags.localBackupSave("ubuntu-delta-20260101-120000.tar.gz")).performClick()
        compose.onNodeWithTag(TestTags.localBackupDelete("ubuntu-delta-20260101-120000.tar.gz")).performClick()
        compose.onNodeWithText("稍后处理").performClick()
        assertEquals(
            listOf(
                DialogEvent.LocalBackupSaveClicked("ubuntu-delta-20260101-120000.tar.gz"),
                DialogEvent.LocalBackupDeleteClicked("ubuntu-delta-20260101-120000.tar.gz"),
                DialogEvent.Dismiss,
            ),
            events,
        )
    }

    @Test
    fun 恢复备份弹窗展示元数据并回传单选索引() {
        var picked = -1
        var dismissed = false
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketDialog(
                    DialogState.RestoreBackups(
                        title = "选择要恢复的备份",
                        pickerLabel = "从系统文件选择器获取",
                        items =
                            listOf(
                                DialogState.RestoreBackupItem(
                                    name = "ubuntu-delta-20260102-120000.tar.gz",
                                    hash = "SHA-256：hash-new",
                                    time = "时间：2026-01-02 12:00",
                                    size = "大小：200 B",
                                ),
                                DialogState.RestoreBackupItem(
                                    name = "ubuntu-delta-20260101-120000.tar.gz",
                                    hash = "SHA-256：未提供",
                                    time = "时间：2026-01-01 12:00",
                                    size = "大小：100 B",
                                ),
                            ),
                        confirmLabel = "确认恢复",
                    ),
                    onEvent = { event ->
                        when (event) {
                            is DialogEvent.RestoreBackupPicked -> picked = event.index
                            DialogEvent.Dismiss -> dismissed = true
                            else -> Unit
                        }
                    },
                )
            }
        }
        compose.onNodeWithText("从系统文件选择器获取").assertIsDisplayed()
        compose.onNodeWithText("ubuntu-delta-20260102-120000.tar.gz").assertIsDisplayed()
        compose.onNodeWithText("SHA-256：hash-new").assertIsDisplayed()
        compose.onNodeWithText("时间：2026-01-02 12:00").assertIsDisplayed()
        compose.onNodeWithText("大小：200 B").assertIsDisplayed()
        // 首项为系统选择器，备份项从下标 1 开始
        compose.onNodeWithTag(TestTags.restoreBackupItem("ubuntu-delta-20260101-120000.tar.gz")).performClick()
        compose.onNodeWithTag(TestTags.DIALOG_CONFIRM).performClick()
        assertEquals(2, picked)
        compose.onNodeWithTag(TestTags.RESTORE_BACKUP_PICKER).performClick()
        compose.onNodeWithTag(TestTags.DIALOG_CONFIRM).performClick()
        assertEquals(0, picked)
        compose.onNodeWithTag(TestTags.DIALOG_CANCEL).performClick()
        assertTrue(dismissed)
    }

    @Test
    fun 输入弹窗返回输入文本() {
        var value: String? = null
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketDialog(
                    DialogState.Input(
                        title = "克隆项目",
                        hint = "git URL",
                        initial = "",
                        confirmLabel = "克隆",
                        error = null,
                        label = "克隆项目",
                    ),
                    onEvent = { event -> if (event is DialogEvent.InputSubmitted) value = event.value },
                )
            }
        }
        // 输入框带 label（默认取 title），与首装页自定义下载地址一致
        compose.onNode(hasTestTag(TestTags.DIALOG_INPUT) and hasText("克隆项目")).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.DIALOG_INPUT).assertHeightIsEqualTo(44.dp)
        compose.onNodeWithTag(TestTags.DIALOG_INPUT).performTextInput("https://example.com/a.git")
        compose.onNodeWithTag(TestTags.DIALOG_CONFIRM).performClick()
        assertEquals("https://example.com/a.git", value)
    }

    @Test
    fun 输入弹窗清空按钮非空显示点击清空() {
        var value: String? = null
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketDialog(
                    DialogState.Input(
                        title = "克隆项目",
                        hint = "git URL",
                        initial = "",
                        confirmLabel = "克隆",
                        error = null,
                        label = "克隆项目",
                    ),
                    onEvent = { event -> if (event is DialogEvent.InputSubmitted) value = event.value },
                )
            }
        }
        val clearDesc = RuntimeEnvironment.getApplication().getString(R.string.dialog_clear_input)
        // 初始为空：清空图标不显示
        compose.onNodeWithContentDescription(clearDesc).assertDoesNotExist()
        // 输入后：清空图标出现
        compose.onNodeWithTag(TestTags.DIALOG_INPUT).performTextInput("https://example.com/a.git")
        compose.onNodeWithContentDescription(clearDesc).assertIsDisplayed()
        // 点击清空：值被清空，图标随之隐藏
        compose.onNodeWithContentDescription(clearDesc).performClick()
        compose.onNodeWithContentDescription(clearDesc).assertDoesNotExist()
    }

    @Test
    fun 单选弹窗返回选中索引() {
        var picked = -1
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketDialog(
                    DialogState.Choose(
                        title = "选择源",
                        options = listOf("清华", "官方"),
                        selected = 0,
                    ),
                    onEvent = { event -> if (event is DialogEvent.Picked) picked = event.index },
                )
            }
        }
        compose.onNodeWithTag(TestTags.dialogItem(1)).performClick()
        compose.onNodeWithTag(TestTags.DIALOG_CONFIRM).performClick()
        assertEquals(1, picked)
    }

    @Test
    fun 多选框按勾选返回选项id() {
        var selected: List<String>? = null
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketDialog(
                    DialogState.MultiSelect(
                        title = "选择智能体",
                        message = "勾选后注册",
                        options =
                            listOf(
                                DialogState.Choice("opencode", "OpenCode"),
                                DialogState.Choice("claude", "Claude Code"),
                            ),
                        initialSelected = setOf(0, 1),
                        confirmLabel = "应用",
                    ),
                    onEvent = { event -> if (event is DialogEvent.MultiSelectConfirmed) selected = event.selectedIds },
                )
            }
        }
        compose.onNodeWithTag(TestTags.dialogItem(0)).performClick()
        compose.onNodeWithTag(TestTags.DIALOG_CONFIRM).performClick()
        assertEquals(listOf("claude"), selected)
    }

    @Test
    fun 浏览器配置弹窗支持单选安装按钮与设备下拉() {
        var action: String? = null
        var confirmed: Pair<String, String>? = null
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketDialog(
                    DialogState.BrowserConfig(
                        title = "配置 浏览器自动化",
                        options =
                            listOf(
                                DialogState.BrowserOption("chromium", "Chromium", installed = true),
                                DialogState.BrowserOption("firefox", "Firefox", installed = false),
                                DialogState.BrowserOption("webkit", "WebKit", installed = true),
                            ),
                        initialSelected = "chromium",
                        devices = listOf("iPhone 15", "iPhone 15 Pro Max"),
                        initialDevice = "iPhone 15",
                        confirmLabel = "下一步",
                    ),
                    onEvent = { event ->
                        when (event) {
                            is DialogEvent.BrowserActionPressed -> action = event.id
                            is DialogEvent.BrowserConfigConfirmed -> confirmed = event.browserId to event.device
                            else -> Unit
                        }
                    },
                )
            }
        }
        val labelStarts = listOf("Chromium", "Firefox", "WebKit").map { compose.onNodeWithText(it).getBoundsInRoot().left }
        assertEquals("三个浏览器条目的单选与标签应左对齐", 1, labelStarts.distinct().size)
        compose.onNodeWithTag(TestTags.dialogBrowserAction("firefox")).performClick()
        assertEquals("firefox", action)
        compose.onNodeWithTag(TestTags.dialogBrowserDevice()).performClick()
        compose.onNodeWithTag(TestTags.dialogBrowserDeviceOption(1)).performClick()
        compose.onNodeWithTag(TestTags.DIALOG_CONFIRM).performClick()
        assertEquals("chromium" to "iPhone 15 Pro Max", confirmed)
    }

    @Test
    fun 单选弹窗恢复后保留选中项() {
        var picked = -1
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketDialog(
                    DialogState.Choose(
                        title = "选择源",
                        options = listOf("清华", "官方"),
                        selected = 0,
                    ),
                    onEvent = { event -> if (event is DialogEvent.Picked) picked = event.index },
                )
            }
        }
        compose.onNodeWithTag(TestTags.dialogItem(1)).performClick()
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithTag(TestTags.DIALOG_CONFIRM).performClick()
        assertEquals(1, picked)
    }

    @Test
    fun 表单弹窗恢复后保留输入() {
        var values: List<String>? = null
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketDialog(
                    DialogState.Form(
                        title = "Git 署名",
                        fields = listOf(DialogState.Field("名称"), DialogState.Field("邮箱")),
                        confirmLabel = "保存",
                    ),
                    onEvent = { event -> if (event is DialogEvent.FormConfirmed) values = event.values },
                )
            }
        }
        compose.onNodeWithTag(TestTags.dialogField(0)).performTextInput("pocket")
        compose.onNodeWithTag(TestTags.dialogField(1)).performTextInput("dev@example.com")
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithTag(TestTags.DIALOG_CONFIRM).performClick()
        assertEquals(listOf("pocket", "dev@example.com"), values)
    }

    @Test
    fun 表单操作按钮回传当前输入() {
        var values: List<String>? = null
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketDialog(
                    DialogState.Form(
                        title = "Gen Image",
                        fields =
                            listOf(
                                DialogState.Field("地址"),
                                DialogState.Field("Key"),
                                DialogState.Field("模型"),
                            ),
                        confirmLabel = "保存",
                        actions = listOf(DialogState.FormAction(1, "获取模型列表")),
                    ),
                    onEvent = { event -> if (event is DialogEvent.FormActionPressed) values = event.values },
                )
            }
        }
        compose.onNodeWithTag(TestTags.dialogField(0)).performTextInput("https://x")
        compose.onNodeWithTag(TestTags.dialogField(1)).performTextInput("key")
        compose.onNodeWithTag(TestTags.dialogFieldAction(1)).performClick()
        assertEquals(listOf("https://x", "key", ""), values)
    }

    @Test
    fun 表单模型字段可从下拉选择() {
        var values: List<String>? = null
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketDialog(
                    DialogState.Form(
                        title = "Gen Image",
                        fields =
                            listOf(
                                DialogState.Field("模型", options = listOf("gpt-image-2", "gpt-image-1.5")),
                            ),
                        confirmLabel = "保存",
                    ),
                    onEvent = { event -> if (event is DialogEvent.FormConfirmed) values = event.values },
                )
            }
        }
        compose.onNodeWithTag(TestTags.dialogField(0)).performClick()
        compose.onNodeWithTag(TestTags.dialogFieldOption(0, 1)).performClick()
        compose.onNodeWithTag(TestTags.DIALOG_CONFIRM).performClick()
        assertEquals(listOf("gpt-image-1.5"), values)
    }

    @Test
    fun 仅选择下拉字段不可输入且当前项带勾() {
        var values: List<String>? = null
        val selectedDesc = RuntimeEnvironment.getApplication().getString(R.string.dialog_option_selected)
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketDialog(
                    DialogState.Form(
                        title = "Node.js 配置",
                        fields =
                            listOf(
                                DialogState.Field(
                                    "默认版本",
                                    "v24",
                                    options = listOf("v22", "v24"),
                                    selectOnly = true,
                                ),
                            ),
                        confirmLabel = "保存",
                    ),
                    onEvent = { event -> if (event is DialogEvent.FormConfirmed) values = event.values },
                )
            }
        }
        compose
            .onNodeWithTag(TestTags.dialogField(0))
            .assert(SemanticsMatcher.keyNotDefined(androidx.compose.ui.semantics.SemanticsActions.SetText))
            .performClick()
        compose.onAllNodesWithContentDescription(selectedDesc, useUnmergedTree = true).assertCountEquals(1)
        compose.onNodeWithTag(TestTags.dialogFieldOption(0, 0)).performClick()
        compose.onNodeWithTag(TestTags.DIALOG_CONFIRM).performClick()
        assertEquals(listOf("v22"), values)
    }

    @Test
    fun 表单顶部状态行已安装显示勾未安装显示下载() {
        val app = RuntimeEnvironment.getApplication()
        var pressed = 0
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketDialog(
                    DialogState.Form(
                        title = "视频编辑",
                        fields = listOf(DialogState.Field("视频存储路径", "/root/Movies")),
                        confirmLabel = "下一步",
                        status =
                            DialogState.FormStatus(
                                "FFmpeg",
                                installed = false,
                                installedDescription = app.getString(R.string.settings_mcp_ffmpeg_installed),
                                downloadDescription = app.getString(R.string.settings_mcp_ffmpeg_download),
                            ),
                    ),
                    onEvent = { if (it is DialogEvent.FormStatusPressed) pressed++ },
                )
            }
        }
        compose.onNodeWithTag(TestTags.dialogFormStatus()).assertIsDisplayed()
        compose
            .onNodeWithContentDescription(app.getString(R.string.settings_mcp_ffmpeg_download))
            .performClick()
        assertEquals(1, pressed)
    }

    @Test
    fun 表单顶部状态行已安装显示勾() {
        val app = RuntimeEnvironment.getApplication()
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketDialog(
                    DialogState.Form(
                        title = "视频编辑",
                        fields = listOf(DialogState.Field("视频存储路径", "/root/Movies")),
                        confirmLabel = "下一步",
                        status =
                            DialogState.FormStatus(
                                "FFmpeg",
                                installed = true,
                                installedDescription = app.getString(R.string.settings_mcp_ffmpeg_installed),
                                downloadDescription = app.getString(R.string.settings_mcp_ffmpeg_download),
                            ),
                    ),
                    onEvent = {},
                )
            }
        }
        compose
            .onNodeWithContentDescription(app.getString(R.string.settings_mcp_ffmpeg_installed))
            .assertIsDisplayed()
    }

    @Test
    fun 变更弹窗按树渲染且文件行可勾选并回传模式与id() {
        val entries =
            listOf(
                DialogState.ChangeEntry("src/A.kt", 'M', GitChangeKind.STAGED),
                DialogState.ChangeEntry("src/main/B.kt", '?', GitChangeKind.UNTRACKED),
                DialogState.ChangeEntry("C.kt", 'D', GitChangeKind.STAGED),
            )
        var confirmed: DialogEvent.ChangeSetConfirmed? = null
        var diff: DialogEvent.ChangeSetDiffRequested? = null
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketDialog(
                    DialogState.ChangeSet(
                        title = "变更情况",
                        entries = entries,
                        initialSelected = setOf("src/A.kt"),
                        initialMode = ChangeSetMode.COMMIT,
                        textHint = "提交信息",
                    ),
                    onEvent = { event ->
                        if (event is DialogEvent.ChangeSetConfirmed) confirmed = event
                        if (event is DialogEvent.ChangeSetDiffRequested) diff = event
                    },
                )
            }
        }
        compose.onNodeWithTag("changeset_dir_src").assertExists()
        compose.onNodeWithTag("changeset_item_src/A.kt").assertExists()
        compose.onNodeWithTag("changeset_check_src/main/B.kt").performClick()
        assertNull("点勾选框只切换选中，不应触发差异请求", diff)
        compose.onNodeWithText("提交信息").performScrollTo().assertIsDisplayed()

        compose.onNodeWithTag(TestTags.DIALOG_CONFIRM).performClick()
        assertEquals(listOf("src/A.kt", "src/main/B.kt"), confirmed!!.selectedIds)
        assertEquals(ChangeSetMode.COMMIT, confirmed!!.mode)
    }

    @Test
    fun 变更弹窗单子项链压缩为复合目录行() {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketDialog(
                    DialogState.ChangeSet(
                        title = "变更情况",
                        entries =
                            listOf(
                                DialogState.ChangeEntry("src/main/java/com/example/A.kt", 'M', GitChangeKind.STAGED),
                                DialogState.ChangeEntry("src/main/java/com/example/B.kt", 'A', GitChangeKind.STAGED),
                            ),
                        textHint = "提交信息",
                    ),
                    onEvent = {},
                )
            }
        }
        compose.onNodeWithTag("changeset_dir_src/main/java/com/example").assertExists()
        compose.onNodeWithTag("changeset_item_src/main/java/com/example/A.kt").assertExists()
        compose.onNodeWithTag("changeset_item_src/main/java/com/example/B.kt").assertExists()
    }

    @Test
    fun 变更弹窗切回退模式隐藏输入框() {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketDialog(
                    DialogState.ChangeSet(
                        title = "变更情况",
                        entries = listOf(DialogState.ChangeEntry("A.kt", 'M', GitChangeKind.STAGED)),
                        textHint = "提交信息",
                    ),
                    onEvent = {},
                )
            }
        }
        compose.onNodeWithText("提交信息").assertIsDisplayed()
        compose.onNodeWithTag("changeset_mode_discard").performClick()
        compose.onNodeWithText("提交信息").assertDoesNotExist()
    }

    @Test
    fun 变更弹窗所有文件行点击均发差异请求含未跟踪() {
        var diff: DialogEvent.ChangeSetDiffRequested? = null
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketDialog(
                    DialogState.ChangeSet(
                        "变更情况",
                        listOf(
                            DialogState.ChangeEntry("A.kt", 'M', GitChangeKind.STAGED),
                            DialogState.ChangeEntry("B.kt", '?', GitChangeKind.UNTRACKED),
                        ),
                        textHint = "提交信息",
                    ),
                    onEvent = { event ->
                        if (event is DialogEvent.ChangeSetDiffRequested) diff = event
                    },
                )
            }
        }
        compose.onNodeWithTag("changeset_item_A.kt").performClick()
        assertEquals("A.kt", diff!!.id)
        diff = null
        compose.onNodeWithTag("changeset_item_B.kt").performClick()
        assertEquals("未跟踪文件也应可查看差异", "B.kt", diff!!.id)
        assertEquals(GitChangeKind.UNTRACKED, diff!!.kind)
    }

    @Test
    fun 变更弹窗底部说明随模式与勾选数量变化() {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketDialog(
                    DialogState.ChangeSet(
                        "变更情况",
                        listOf(
                            DialogState.ChangeEntry("A.kt", 'M', GitChangeKind.STAGED),
                            DialogState.ChangeEntry("B.kt", 'A', GitChangeKind.STAGED),
                        ),
                        initialSelected = setOf("A.kt"),
                        textHint = "提交信息",
                    ),
                    onEvent = {},
                )
            }
        }
        val context = RuntimeEnvironment.getApplication()
        val summary = { count: Int, commit: Boolean ->
            context.getString(
                if (commit) R.string.terminal_git_changeset_summary_commit else R.string.terminal_git_changeset_summary_discard,
                count,
            )
        }
        compose.onNodeWithTag("changeset_summary").assertTextContains(summary(1, true))
        compose.onNodeWithTag("changeset_check_B.kt").performScrollTo().performClick()
        compose.onNodeWithTag("changeset_summary").assertTextContains(summary(2, true))
        compose.onNodeWithTag("changeset_mode_discard").performScrollTo().performClick()
        compose.onNodeWithTag("changeset_summary").assertTextContains(summary(2, false))
    }

    @Test
    fun 变更弹窗差异请求携带当前勾选模式与文本快照() {
        var diff: DialogEvent.ChangeSetDiffRequested? = null
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketDialog(
                    DialogState.ChangeSet(
                        "变更情况",
                        listOf(DialogState.ChangeEntry("A.kt", 'M', GitChangeKind.STAGED)),
                        textHint = "提交信息",
                    ),
                    onEvent = { event ->
                        if (event is DialogEvent.ChangeSetDiffRequested) diff = event
                    },
                )
            }
        }
        compose.onNodeWithTag("changeset_check_A.kt").performClick()
        compose.onNodeWithTag("changeset_mode_discard").performClick()
        compose.onNodeWithTag("changeset_item_A.kt").performClick()
        assertEquals(setOf("A.kt"), diff!!.selected)
        assertEquals(ChangeSetMode.DISCARD, diff!!.mode)
    }

    @Test
    fun 输出弹窗展示全文且无文字关闭按钮() {
        var dismissed = false
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketDialog(
                    DialogState.Output(
                        title = "日志",
                        text = "line-1\nline-2",
                        monospace = true,
                    ),
                    onEvent = { event -> if (event is DialogEvent.Dismiss) dismissed = true },
                )
            }
        }
        compose.onNodeWithText("line-1\nline-2").assertIsDisplayed()
        // 底部弹窗形态：无文字关闭按钮；关闭路径（返回键/下拽/遮罩）由 BottomSheetDialogTest 钉
        compose.onNodeWithTag(TestTags.DIALOG_CONFIRM).assertDoesNotExist()
        assertFalse(dismissed)
    }

    @Test
    fun 执行中输出弹窗展示终止按钮并回调() {
        var stopped = false
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketDialog(
                    DialogState.Output(
                        title = "构建",
                        text = "执行中…",
                        monospace = true,
                        busy = true,
                        stoppable = true,
                    ),
                    onEvent = { event -> if (event is DialogEvent.StopPressed) stopped = true },
                )
            }
        }
        compose.onNodeWithTag(TestTags.DIALOG_STOP).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.DIALOG_STOP).performClick()
        assertTrue(stopped)
    }

    @Test
    fun 非执行中输出弹窗无终止按钮() {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketDialog(
                    DialogState.Output(
                        title = "日志",
                        text = "done",
                        monospace = true,
                    ),
                    onEvent = {},
                )
            }
        }
        compose.onNodeWithTag(TestTags.DIALOG_STOP).assertDoesNotExist()
    }

    @Test
    fun 输出弹窗带待打开文件时展示打开按钮并回调() {
        var opened = false
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketDialog(
                    DialogState.Output(
                        title = "导出",
                        text = "done",
                        monospace = true,
                        openUri = "content://downloads/demo.tar.gz",
                    ),
                    onEvent = { event -> if (event is DialogEvent.OpenPressed) opened = true },
                )
            }
        }
        compose.onNodeWithTag(TestTags.DIALOG_OPEN).assertIsDisplayed()
        compose.onNodeWithText(RuntimeEnvironment.getApplication().getString(R.string.dialog_open)).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.DIALOG_OPEN).performClick()
        assertTrue(opened)
    }

    @Test
    fun 输出弹窗无待打开文件不展示打开按钮() {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketDialog(
                    DialogState.Output(title = "日志", text = "done", monospace = true),
                    onEvent = {},
                )
            }
        }
        compose.onNodeWithTag(TestTags.DIALOG_OPEN).assertDoesNotExist()
    }

    @Test
    fun 执行中输出弹窗不展示打开按钮() {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketDialog(
                    DialogState.Output(
                        title = "导出",
                        text = "执行中…",
                        monospace = true,
                        busy = true,
                        openUri = "content://downloads/demo.tar.gz",
                    ),
                    onEvent = {},
                )
            }
        }
        // 执行中即使携带 openUri 也不提供「打开」：任务未结束，文件可能尚未发布
        compose.onNodeWithTag(TestTags.DIALOG_OPEN).assertDoesNotExist()
    }

    @Test
    fun 空态展示文案与引导按钮() {
        var clicked = false
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                EmptyState(text = "暂无项目", actionLabel = "新建", onAction = { clicked = true })
            }
        }
        compose.onNodeWithText("暂无项目").assertIsDisplayed()
        compose.onNodeWithText("新建").performClick()
        assertTrue(clicked)
    }

    @Test
    fun 页面骨架标题超长仍保持单行() {
        val longTitle = "这是一个非常非常长的页面标题用于验证不会换行而是滚动展示全文"
        val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PageScaffold(title = longTitle) { Text("内容") }
            }
        }
        compose
            .onNodeWithText(longTitle)
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) {
                it(layouts)
            }
        assertEquals(1, layouts.first().lineCount)
    }

    @Test
    fun 页面骨架展示标题与返回按钮() {
        var back = false
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PageScaffold(title = "设置", onBack = { back = true }) { Text("内容") }
            }
        }
        compose.onNodeWithText("设置").assertIsDisplayed()
        compose.onNodeWithTag(TestTags.BACK).performClick()
        assertTrue(back)
    }

    @Test
    fun 返回箭头右侧紧挨次级入口() {
        val probeTag = "page_scaffold_leading_probe"
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PageScaffold(
                    title = "终端",
                    onBack = {},
                    leadingActions = {
                        IconButton(onClick = {}, modifier = Modifier.testTag(probeTag)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                        }
                    },
                ) { Text("内容") }
            }
        }
        val back = compose.onNodeWithTag(TestTags.BACK).getBoundsInRoot()
        val probe = compose.onNodeWithTag(probeTag).getBoundsInRoot()
        assertTrue("次级入口应在返回箭头右侧", probe.left.value >= back.right.value)
        val gap = probe.left.value - back.right.value
        assertTrue("次级入口应紧挨返回箭头，实际间隔 $gap", gap <= with(compose.density) { 8.dp.toPx() })
    }

    @Test
    fun 顶栏透明参数接线渲染() {
        // 透明是纯视觉属性（containerColor），Robolectric 不断言像素；钉参数接线与渲染不回归
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PageScaffold(title = "透明", onBack = {}, topBarTransparent = true) { Text("内容") }
            }
        }
        compose.onNodeWithText("透明").assertIsDisplayed()
        compose.onNodeWithTag(TestTags.PAGE_CONTENT).assertExists()
    }

    @Test
    fun 顶栏标题水平垂直居中() {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PageScaffold(title = "标题居中", onBack = {}, actions = {}) { Text("内容") }
            }
        }
        compose.onNodeWithText("标题居中").assertIsDisplayed()
        val title = compose.onNodeWithText("标题居中").getBoundsInRoot()
        // PAGE_CONTENT fillMaxSize，宽度即屏宽（免 activity 引用）
        val page = compose.onNodeWithTag(TestTags.PAGE_CONTENT).getBoundsInRoot()
        val screenWidth = page.right.value - page.left.value
        // 水平：标题中心 ≈ 屏宽中心（±5%）
        val titleCenterX = (title.left.value + title.right.value) / 2
        assertTrue(
            "标题中心x($titleCenterX)应接近屏宽中心(${screenWidth / 2f})",
            kotlin.math.abs(titleCenterX - screenWidth / 2f) <= screenWidth * 0.05f,
        )
        // 垂直：M3 顶栏 64dp 高，标题中心应在顶栏内（top 之下、64dp+状态栏余量之内）
        assertTrue("标题应垂直位于顶栏带内", title.top.value >= 0f && title.bottom.value <= 120f)
    }

    @Test
    @Config(qualifiers = "w800dp-h1200dp")
    fun 宽屏下页面内容限宽() {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PageScaffold(title = "设置") { Text("内容") }
            }
        }

        val width =
            compose
                .onNodeWithTag(TestTags.PAGE_CONTENT)
                .fetchSemanticsNode()
                .size.width
        assertEquals(with(compose.density) { DefaultMaxContentWidth.roundToPx() }, width)
    }

    @Test
    fun git图斜线连接相邻泳道并与分支同色() {
        // 分叉：合并提交(泳道0) → |\ → 分支提交(泳道2)
        assertEquals(
            listOf(GitGraphSegment(0, 0, 0), GitGraphSegment(0, 2, 2)) to null,
            gitGraphRow("|\\  "),
        )
        val (branchSegments, branchDot) = gitGraphRow("| * ")
        assertEquals(2, branchDot)
        assertEquals(2, branchSegments.last().toLane)
        assertEquals(2, branchSegments.last().colorLane)

        // 合流：分支提交(泳道2) → |/ → 主线提交(泳道0)
        assertEquals(
            listOf(GitGraphSegment(0, 0, 0), GitGraphSegment(2, 0, 2)) to null,
            gitGraphRow("|/  "),
        )
        assertEquals(
            listOf(GitGraphSegment(0, 0, 0), GitGraphSegment(2, 0, 2), GitGraphSegment(2, 2, 2)) to null,
            gitGraphRow("|/|  "),
        )
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun 窄屏下页面内容占满宽度() {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PageScaffold(title = "设置") { Text("内容") }
            }
        }

        val width =
            compose
                .onNodeWithTag(TestTags.PAGE_CONTENT)
                .fetchSemanticsNode()
                .size.width
        assertEquals(with(compose.density) { 411.dp.roundToPx() }, width)
    }

    @Test
    fun Pro入口激活态不显示PRO徽标且不弹引导() {
        Pro.impl = ProFeature { true }
        try {
            compose.setContent {
                PocketEnvTheme(useDynamicColor = false) {
                    ProEntryCard(feature = "人工审查台", onDownload = {})
                }
            }
            compose.onNodeWithTag("settings_badge_pro", useUnmergedTree = true).assertDoesNotExist()
            compose.onNodeWithText("人工审查台").performClick()
            compose.onNodeWithTag("pro_guide_dialog").assertDoesNotExist()
        } finally {
            Pro.impl = OSSProFeature
        }
    }

    @Test
    fun Pro入口未激活点击弹引导() {
        Pro.impl = OSSProFeature
        try {
            compose.setContent {
                PocketEnvTheme(useDynamicColor = false) {
                    ProEntryCard(feature = "人工审查台", onDownload = {})
                }
            }
            compose.onNodeWithText("人工审查台").performClick()
            compose.onNodeWithTag("pro_guide_dialog").assertExists()
        } finally {
            Pro.impl = OSSProFeature
        }
    }
}
