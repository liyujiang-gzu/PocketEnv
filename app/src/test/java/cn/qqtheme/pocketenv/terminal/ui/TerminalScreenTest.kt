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
package cn.qqtheme.pocketenv.terminal.ui

import android.graphics.drawable.ColorDrawable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.GitChangeFile
import cn.qqtheme.pocketenv.shared.model.GitChangeKind
import cn.qqtheme.pocketenv.shared.model.GitChanges
import cn.qqtheme.pocketenv.shared.model.GitFileNode
import cn.qqtheme.pocketenv.shared.model.GitOpsStatus
import cn.qqtheme.pocketenv.shared.model.GitOpsTree
import cn.qqtheme.pocketenv.shared.model.GitSearchHit
import cn.qqtheme.pocketenv.shared.model.GitSearchState
import cn.qqtheme.pocketenv.shared.model.GitWorkspaceDir
import cn.qqtheme.pocketenv.shared.model.ThemeMode
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.components.GitDrawerCallbacks
import cn.qqtheme.pocketenv.shared.ui.components.GitDrawerState
import cn.qqtheme.pocketenv.shared.ui.components.SessionItem
import cn.qqtheme.pocketenv.shared.ui.components.SideDrawerContent
import cn.qqtheme.pocketenv.shared.ui.components.gitCommitCountColor
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import com.termux.view.TerminalView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w320dp-h891dp")
class TerminalScreenTest {
    @get:Rule val compose = createComposeRule()

    private class RecordingCallbacks : TerminalCallbacks {
        var back = false
        var drawerChanged: Boolean? = null
        var settings = false
        var openedPro = false
        var extraKey: String? = null
        var switched = -1
        var newSession = 0
        var opens = 0
        var darkTheme: Boolean? = null

        override fun onTerminalThemeChanged(dark: Boolean) {
            darkTheme = dark
        }

        override fun onBack() {
            back = true
        }

        override fun onDrawerChanged(open: Boolean) {
            drawerChanged = open
        }

        override fun onOpenDrawer() {
            opens++
        }

        override fun onOpenSettings() {
            settings = true
        }

        override fun onOpenPro() {
            openedPro = true
        }

        var stoppedSession = -1

        override fun onStopSession(index: Int) {
            stoppedSession = index
        }

        var gitAction: String? = null

        override fun onGitAction(key: String) {
            gitAction = key
        }

        var staged: String? = null

        override fun onGitStage(path: String) {
            staged = path
        }

        var diffed: Pair<String, GitChangeKind>? = null

        override fun onGitDiff(
            path: String,
            kind: GitChangeKind,
        ) {
            diffed = path to kind
        }

        var unstaged: String? = null
        var unstagedOrigin: String? = null

        override fun onGitUnstage(
            path: String,
            originPath: String?,
        ) {
            unstaged = path
            unstagedOrigin = originPath
        }

        var discarded: Pair<String, GitChangeKind>? = null
        var discardedOrigin: String? = null

        override fun onGitDiscard(
            path: String,
            kind: GitChangeKind,
            originPath: String?,
        ) {
            discarded = path to kind
            discardedOrigin = originPath
        }

        var openedFile: String? = null

        override fun onOpenGitFile(path: String) {
            openedFile = path
        }

        var renameRequested: String? = null

        override fun onGitRename(path: String) {
            renameRequested = path
        }

        var deleted: String? = null

        override fun onGitDelete(path: String) {
            deleted = path
        }

        var gitQuery: String? = null

        override fun onGitQueryChange(query: String) {
            gitQuery = query
        }

        var gitSearch: String? = null

        override fun onGitSearch(query: String) {
            gitSearch = query
        }

        var workspaceDir: GitWorkspaceDir? = null

        override fun onGitWorkspaceDir(dir: GitWorkspaceDir) {
            workspaceDir = dir
        }

        override fun onShowKeyboard() {}

        override fun onExtraKey(label: String) {
            extraKey = label
        }

        override fun onSwitchSession(index: Int) {
            switched = index
        }

        override fun onNewSession() {
            newSession++
        }

        var dialogEvent: DialogEvent? = null

        override fun onDialogEvent(event: DialogEvent) {
            dialogEvent = event
        }
    }

    @Test
    fun 额外按键命中区不低于48dp() {
        render(TerminalUiState())

        compose.onNodeWithTag(TestTags.extraKey("ESC")).assertHeightIsAtLeast(48.dp)
        // ROW1 的 ENTER/BKSP/DEL 以键盘符号显示，语义标签随 ROW 定义同步为符号
        compose.onNodeWithTag(TestTags.extraKey("⏎")).assertExists()
        compose.onNodeWithTag(TestTags.extraKey("⌫")).assertExists()
        compose.onNodeWithTag(TestTags.extraKey("⌦")).assertExists()
        // ROW2 的 "/" 与 "-" 为直接输入字符键
        compose.onNodeWithTag(TestTags.extraKey("/")).assertExists()
        compose.onNodeWithTag(TestTags.extraKey("-")).assertExists()
    }

    /** w320dp 下 ROW2 共 9 键 × 48dp 超出屏宽：视口外键的语义 bounds 被裁剪为空（width=0）。 */
    private fun assertSigintInitiallyOffscreen() {
        val bounds = compose.onNodeWithTag(TestTags.extraKey("SIGINT")).fetchSemanticsNode().boundsInRoot
        assertTrue("前置：SIGINT 初始应在屏外（bounds 被视口裁剪为空）", bounds.width == 0f)
    }

    @Test
    fun 快捷键行纯水平拖动可滚动() {
        render(TerminalUiState())
        assertSigintInitiallyOffscreen()

        // 向左拖查看右端内容（SIGINT）：horizontalScroll 基础能力
        compose.onNodeWithTag(TestTags.extraKey("HOME")).performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(x = -30f, y = 0f)) }
            up()
        }
        compose.waitForIdle()

        compose.onNodeWithTag(TestTags.extraKey("SIGINT")).assertIsDisplayed()
    }

    @Test
    fun 快捷键行斜向拖动仍可水平滚动() {
        render(TerminalUiState())
        assertSigintInitiallyOffscreen()

        // 真实手指几乎不可能纯水平：横向主导但带少量纵向分量（超出 touchSlop）也必须能滚
        compose.onNodeWithTag(TestTags.extraKey("HOME")).performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(x = -30f, y = -3f)) }
            up()
        }
        compose.waitForIdle()

        compose.onNodeWithTag(TestTags.extraKey("SIGINT")).assertIsDisplayed()
    }

    @Test
    fun 历史记录列表整行可点击并回传提交hash() {
        val callbacks = RecordingCallbacks()
        val state =
            TerminalUiState().copy(
                dialog =
                    DialogState.GitLogList(
                        title = "历史记录",
                        items =
                            listOf(
                                DialogState.GitLogItem("abc1234", "修复登录", "abc1234 · 2026-12-18 · alice"),
                            ),
                        emptyLabel = "暂无提交历史",
                    ),
            )
        render(state, callbacks)

        compose.onNodeWithTag(TestTags.gitLogItem("abc1234")).assertIsDisplayed().assertHasClickAction()
        compose.onNodeWithText("修复登录").assertIsDisplayed()
        compose.onNodeWithTag(TestTags.gitLogItem("abc1234")).performClick()
        assertEquals(DialogEvent.GitLogItemClicked("abc1234"), callbacks.dialogEvent)
        // 底部弹窗形态：无文字关闭按钮，关闭路径由 BottomSheetDialogTest 钉
        compose.onNodeWithTag(TestTags.DIALOG_CANCEL).assertDoesNotExist()
    }

    @Test
    fun 未推送顶行显示撤销按钮且点击回传事件() {
        val callbacks = RecordingCallbacks()
        val state =
            TerminalUiState().copy(
                dialog =
                    DialogState.GitLogList(
                        title = "历史记录",
                        items =
                            listOf(
                                DialogState.GitLogItem("abc1234", "修复登录", "abc1234 · 2026-12-18 · alice", undoable = true),
                                DialogState.GitLogItem("def5678", "特性", "def5678 · 2026-12-17 · bob"),
                            ),
                        emptyLabel = "暂无提交历史",
                        undoLabel = "撤销",
                    ),
            )
        render(state, callbacks)

        compose.onNodeWithTag(TestTags.gitLogUndo("abc1234")).assertIsDisplayed().assertHasClickAction()
        compose.onNodeWithTag(TestTags.gitLogUndo("def5678")).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.gitLogUndo("abc1234")).performClick()
        assertEquals(DialogEvent.GitLogUndoClicked("abc1234"), callbacks.dialogEvent)
    }

    @Test
    fun 浅色主题下终端画布为白色() {
        val view = TerminalView(RuntimeEnvironment.getApplication(), null)
        compose.setContent {
            PocketEnvTheme(themeMode = ThemeMode.LIGHT) {
                TerminalScreen(state = TerminalUiState(), callbacks = RecordingCallbacks(), terminalView = view)
            }
        }
        compose.waitForIdle()

        assertEquals(TerminalBackgroundLight.toArgb(), (view.background as ColorDrawable).color)
    }

    @Test
    fun 深色主题下终端画布为深黑() {
        val view = TerminalView(RuntimeEnvironment.getApplication(), null)
        compose.setContent {
            PocketEnvTheme(themeMode = ThemeMode.DARK) {
                TerminalScreen(state = TerminalUiState(), callbacks = RecordingCallbacks(), terminalView = view)
            }
        }
        compose.waitForIdle()

        assertEquals(TerminalBackgroundDark.toArgb(), (view.background as ColorDrawable).color)
    }

    @Test
    fun 主题切换把解析深浅回传给终端控制器() {
        var mode by mutableStateOf(ThemeMode.LIGHT)
        val callbacks = RecordingCallbacks()
        val view = TerminalView(RuntimeEnvironment.getApplication(), null)
        compose.setContent {
            PocketEnvTheme(themeMode = mode) {
                TerminalScreen(state = TerminalUiState(), callbacks = callbacks, terminalView = view)
            }
        }
        compose.waitForIdle()

        assertEquals(false, callbacks.darkTheme)

        mode = ThemeMode.DARK
        compose.waitForIdle()

        assertEquals(true, callbacks.darkTheme)
    }

    private fun render(
        state: TerminalUiState,
        callbacks: TerminalCallbacks = RecordingCallbacks(),
    ) {
        val terminalView = TerminalView(RuntimeEnvironment.getApplication(), null)
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                TerminalScreen(state = state, callbacks = callbacks, terminalView = terminalView)
            }
        }
    }

    /** 渲染由外部状态驱动的终端页：模拟宿主回写搜索状态等单向数据流。 */
    private fun renderLive(
        ui: MutableState<TerminalUiState>,
        callbacks: TerminalCallbacks,
    ) {
        val terminalView = TerminalView(RuntimeEnvironment.getApplication(), null)
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                TerminalScreen(state = ui.value, callbacks = callbacks, terminalView = terminalView)
            }
        }
    }

    private fun statusTree(
        paths: List<String>,
        porcelain: String,
    ): List<GitFileNode> = GitOpsTree.buildTree(paths, GitOpsStatus.parseFileStatuses(porcelain))

    /** 渲染统一抽屉的 Git 分组内容（无会话），便于按需约束可用高度模拟短屏或 IME 收缩。 */
    private fun renderGitDrawer(
        state: GitDrawerState,
        callbacks: TerminalCallbacks,
        height: Dp = 300.dp,
    ) {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                Box(Modifier.size(280.dp, height)) {
                    SideDrawerContent(
                        sessions = emptyList(),
                        git = state,
                        gitCallbacks =
                            GitDrawerCallbacks(
                                onAction = callbacks::onGitAction,
                                onStage = callbacks::onGitStage,
                                onUnstage = callbacks::onGitUnstage,
                                onDiscard = callbacks::onGitDiscard,
                                onRename = callbacks::onGitRename,
                                onDelete = callbacks::onGitDelete,
                                onQueryChange = callbacks::onGitQueryChange,
                                onSearch = callbacks::onGitSearch,
                                onOpenFile = callbacks::onOpenGitFile,
                            ),
                        onClose = {},
                        onNewSession = {},
                        onSwitchSession = {},
                    )
                }
            }
        }
    }

    @Test
    fun 抽屉按会话与Git两个分组展示且不再有页签() {
        val callbacks = RecordingCallbacks()
        val state =
            TerminalUiState(
                drawerOpen = true,
                sessions = listOf(SessionItem("1. bash", running = true, current = false)),
                repoRoot = "/root/work/demo",
                repoFiles = GitOpsTree.buildTree(listOf("README.md")),
            )
        render(state, callbacks)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()

        val app = RuntimeEnvironment.getApplication()
        // 会话分组在前、Git 分组在后，两组标题同时可见；页签已移除
        compose.onNodeWithText(app.getString(R.string.terminal_drawer_title)).assertIsDisplayed()
        compose.onNodeWithText(app.getString(R.string.terminal_menu_git)).assertIsDisplayed()
        compose.onNodeWithText("1. bash").assertIsDisplayed()
        compose.onNodeWithTag("drawer_tab_sessions").assertDoesNotExist()
        compose.onNodeWithTag("drawer_tab_git").assertDoesNotExist()
    }

    @Test
    fun 会话条目长按弹出结束会话菜单并按行触发回调() {
        val callbacks = RecordingCallbacks()
        val state =
            TerminalUiState(
                drawerOpen = true,
                sessions =
                    listOf(
                        SessionItem("1. bash", running = true, current = true),
                        SessionItem("2. build", running = true, current = false),
                    ),
            )
        render(state, callbacks)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()
        val app = RuntimeEnvironment.getApplication()

        // 非当前行：长按弹出菜单，确认菜单项并按行下发结束回调
        compose.onNodeWithTag("session_row_1").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithTag("session_menu_stop").assertExists()
        compose.onNodeWithText(app.getString(R.string.terminal_menu_stop_session)).performClick()
        assertEquals(1, callbacks.stoppedSession)

        // 当前行：同样支持长按结束自身
        compose.onNodeWithTag("session_row_0").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithTag("session_menu_stop").assertExists()
        compose.onNodeWithText(app.getString(R.string.terminal_menu_stop_session)).performClick()
        assertEquals(0, callbacks.stoppedSession)
    }

    @Test
    fun 会话分组信息图标弹长按提示() {
        render(
            TerminalUiState(
                drawerOpen = true,
                sessions = listOf(SessionItem("1. bash", running = true, current = false)),
            ),
            RecordingCallbacks(),
        )
        compose.waitForIdle()
        val app = RuntimeEnvironment.getApplication()

        compose.onNodeWithTag("session_action_hint").assertIsDisplayed().performClick()
        compose.onNodeWithText(app.getString(R.string.terminal_hint_long_press_menu)).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.INFO_POPUP).assertIsDisplayed()
    }

    @Test
    fun 终端溢出菜单提供结束会话但不提供源码控制重启与退出() {
        render(TerminalUiState())
        compose.onNodeWithTag(TestTags.TERMINAL_MENU).performClick()
        compose.waitForIdle()

        val app = RuntimeEnvironment.getApplication()
        for (label in listOf(R.string.terminal_menu_git, R.string.terminal_menu_restart, R.string.terminal_menu_exit)) {
            compose
                .onNode(hasText(app.getString(label)) and hasAnyAncestor(isPopup()))
                .assertDoesNotExist()
        }
        compose.onNodeWithText(app.getString(R.string.menu_settings)).assertIsDisplayed()
        compose.onNodeWithText(app.getString(R.string.terminal_menu_keyboard)).assertIsDisplayed()
    }

    @Test
    fun 溢出菜单入口存在() {
        render(TerminalUiState())

        compose.onNodeWithTag(TestTags.TERMINAL_MENU).assertIsDisplayed()
    }

    @Test
    fun Git抽屉展开时显示工具栏与文件树() {
        val state =
            TerminalUiState(
                drawerOpen = true,
                repoRoot = "/root/work/demo",
                repoFiles = GitOpsTree.buildTree(listOf("src/main.kt", "README.md"), GitOpsStatus.parseFileStatuses("A  src/main.kt\u0000")),
                repoChanges = GitChanges(staged = listOf(GitChangeFile("src/main.kt", 'A'))),
            )
        render(state, RecordingCallbacks())
        compose.waitForIdle()

        compose.onNodeWithTag(TestTags.TERMINAL_DRAWER_CLOSE).assertIsDisplayed()
        for (key in listOf("commit", "pull", "push", "log")) {
            compose.onNodeWithTag("git_action_$key").assertExists()
        }
        // 搜索栏总是显示，不再被提交栏替换
        compose.onNodeWithTag(TestTags.TERMINAL_GIT_SEARCH).assertIsDisplayed()
        compose.onNodeWithTag("git_file_src").assertIsDisplayed()
        compose.onNodeWithTag("git_file_README.md").assertIsDisplayed()
    }

    @Test
    fun Git文件树压缩单子项目录链且唯一子项为文件时不压缩() {
        val state =
            TerminalUiState(
                drawerOpen = true,
                repoRoot = "/root/work/demo-compact",
                repoFiles =
                    statusTree(
                        listOf(
                            "src/main/java/com/example/A.kt",
                            "src/main/java/com/example/B.kt",
                            "lib/Only.kt",
                        ),
                        " M src/main/java/com/example/A.kt\u0000",
                    ),
            )
        render(state, RecordingCallbacks())
        compose.waitForIdle()

        // 目录链压缩为一行，标签与状态圆点沿用最深目录路径
        compose.onNodeWithTag("git_file_src").assertDoesNotExist()
        compose.onNodeWithTag("git_file_src/main/java/com/example").assertIsDisplayed().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("git_dir_status_dot_src/main/java/com/example", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("git_file_src/main/java/com/example/A.kt").assertIsDisplayed()
        compose.onNodeWithTag("git_file_src/main/java/com/example/B.kt").assertIsDisplayed()

        // 唯一子项是文件：保留目录行，文件默认折叠
        compose.onNodeWithTag("git_file_lib").assertIsDisplayed()
        compose.onNodeWithTag("git_file_lib/Only.kt").assertDoesNotExist()
        compose.onNodeWithTag("git_file_lib").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("git_file_lib/Only.kt").assertIsDisplayed()
    }

    @Test
    fun Git抽屉提供专业版审查台入口并弹了解专业版引导() {
        val app = RuntimeEnvironment.getApplication()
        val callbacks = RecordingCallbacks()
        val state =
            TerminalUiState(
                drawerOpen = true,
                repoRoot = "/root/work/demo-pro",
                repoFiles = GitOpsTree.buildTree(listOf("README.md")),
            )
        render(state, callbacks)
        compose.waitForIdle()

        compose.onNodeWithTag("git_pro_review").assertIsDisplayed().performClick()
        compose.onNodeWithText(app.getString(R.string.pro_guide_title)).assertIsDisplayed()
        compose
            .onNodeWithTag("pro_guide_download")
            .assertIsDisplayed()
            .assert(hasText(app.getString(R.string.settings_download_pro)))
            .performClick()
        assertTrue("抽屉专业版入口应回调宿主打开内置专业版页", callbacks.openedPro)
    }

    @Test
    fun Git分组标题信息图标弹出字母对照并可关闭() {
        val state =
            TerminalUiState(
                drawerOpen = true,
                repoRoot = "/root/work/demo-legend",
                repoFiles = GitOpsTree.buildTree(listOf("README.md")),
            )
        render(state, RecordingCallbacks())
        compose.waitForIdle()
        val app = RuntimeEnvironment.getApplication()
        compose.onNodeWithTag("git_action_legend").assertIsDisplayed().performClick()
        compose.onNodeWithText(app.getString(R.string.terminal_git_legend_title)).assertIsDisplayed()
        compose.onNodeWithText(app.getString(R.string.terminal_git_word_modified)).assertIsDisplayed()
        compose.onNodeWithText(app.getString(R.string.terminal_git_status_modified)).assertIsDisplayed()
        compose.onNodeWithText(app.getString(R.string.terminal_git_word_untracked)).assertIsDisplayed()
        compose.onNodeWithText(app.getString(R.string.terminal_git_word_ignored)).assertIsDisplayed()
        compose.onNodeWithText(app.getString(R.string.terminal_git_word_unmerged)).assertIsDisplayed()
        compose.onNodeWithText(app.getString(R.string.terminal_hint_long_press_menu)).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.INFO_POPUP).assertIsDisplayed()
    }

    @Test
    fun 图例弹层展示目录状态圆点() {
        val state =
            TerminalUiState(
                drawerOpen = true,
                repoRoot = "/root/work/demo-legend-dir",
                repoFiles = GitOpsTree.buildTree(listOf("README.md")),
            )
        render(state, RecordingCallbacks())
        compose.waitForIdle()
        val app = RuntimeEnvironment.getApplication()
        compose.onNodeWithTag("git_action_legend").assertIsDisplayed().performClick()
        compose.onNodeWithTag("git_legend_dir_clean", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("git_legend_dir_modified", useUnmergedTree = true).assertExists()
        val dirLabel = app.getString(R.string.terminal_git_legend_directories)
        compose
            .onAllNodes(hasText(dirLabel, substring = true))
            .assertCountEquals(2)
        // 圆点图例排在 Ignored 之后，各自带无变动 / 已修改说明
        val ignored = compose.onNodeWithText(app.getString(R.string.terminal_git_word_ignored)).getBoundsInRoot()
        listOf("git_legend_dir_clean", "git_legend_dir_modified").forEach { tag ->
            val dot = compose.onNodeWithTag(tag, useUnmergedTree = true).getBoundsInRoot()
            assertTrue("$tag 应排在 Ignored 之后", dot.top > ignored.top)
        }
        listOf(
            R.string.terminal_git_status_clean,
            R.string.terminal_git_status_modified,
        ).forEach { res ->
            compose.onNodeWithText(dirLabel + " · " + app.getString(res)).assertIsDisplayed()
        }
    }

    @Test
    fun 目录行修改与无变动状态改用圆点() {
        val state =
            TerminalUiState(
                drawerOpen = true,
                repoRoot = "/root/work/demo-dir-dot",
                repoFiles =
                    statusTree(
                        listOf("src/main.kt", "clean/keep.txt"),
                        " M src/main.kt\u0000",
                    ),
            )
        render(state, RecordingCallbacks())
        compose.waitForIdle()

        compose.onNodeWithTag("git_dir_status_dot_src", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("git_dir_status_dot_clean", useUnmergedTree = true).assertExists()
        // 圆点替代字母：目录行内不再出现 M / H 字母
        compose
            .onAllNodes(hasText("M") and hasAnyAncestor(hasTestTag("git_file_src")), useUnmergedTree = true)
            .assertCountEquals(0)
        compose
            .onAllNodes(hasText("H") and hasAnyAncestor(hasTestTag("git_file_clean")), useUnmergedTree = true)
            .assertCountEquals(0)
    }

    @Test
    fun 目录行其他状态保留字母() {
        val state =
            TerminalUiState(
                drawerOpen = true,
                repoRoot = "/root/work/demo-dir-letter",
                repoFiles = statusTree(listOf("docs/new.txt"), "?? docs/new.txt\u0000"),
            )
        render(state, RecordingCallbacks())
        compose.waitForIdle()

        compose
            .onAllNodes(hasText("?") and hasAnyAncestor(hasTestTag("git_file_docs")), useUnmergedTree = true)
            .assertCountEquals(1)
        compose.onNodeWithTag("git_dir_status_dot_docs").assertDoesNotExist()
    }

    @Test
    fun Git分组标题刷新图标触发刷新回调() {
        val callbacks = RecordingCallbacks()
        val state =
            TerminalUiState(
                drawerOpen = true,
                repoRoot = "/root/work/demo-refresh",
                repoFiles = GitOpsTree.buildTree(listOf("README.md")),
            )
        render(state, callbacks)
        compose.waitForIdle()
        compose.onNodeWithTag("git_action_refresh").assertIsDisplayed().performClick()
        assertEquals("refresh", callbacks.gitAction)
    }

    @Test
    fun Git分组标题齿轮图标跳转Git设置() {
        val callbacks = RecordingCallbacks()
        val state =
            TerminalUiState(
                drawerOpen = true,
                repoRoot = "/root/work/demo-settings",
                repoFiles = GitOpsTree.buildTree(listOf("README.md")),
            )
        render(state, callbacks)
        compose.waitForIdle()
        compose.onNodeWithTag("git_action_settings").assertIsDisplayed().performClick()
        assertEquals("settings", callbacks.gitAction)
    }

    @Test
    fun Git文件树展示完整路径状态且不显示分组列表() {
        val state =
            TerminalUiState(
                drawerOpen = true,
                repoRoot = "/root/work/demo-status",
                repoFiles =
                    statusTree(
                        listOf("src/main.kt", "README.md", "notes.md", "build/out.log", "clean.txt"),
                        "A  src/main.kt\u0000D  README.md\u0000?? notes.md\u0000!! build/out.log\u0000",
                    ),
                repoChanges = GitChanges(staged = listOf(GitChangeFile("src/main.kt", 'A'))),
            )
        render(state, RecordingCallbacks())
        compose.waitForIdle()

        compose.onNodeWithTag("git_changes_list").assertDoesNotExist()
        compose.onNodeWithTag("git_changes_group_staged").assertDoesNotExist()

        val app = RuntimeEnvironment.getApplication()

        fun scrollTo(path: String) {
            compose.onNodeWithTag(TestTags.DRAWER_LIST).performScrollToNode(hasTestTag("git_file_$path"))
            compose.waitForIdle()
        }

        fun rowText(path: String): String {
            scrollTo(path)
            return compose
                .onNodeWithTag("git_file_$path")
                .fetchSemanticsNode()
                .config[SemanticsProperties.ContentDescription]
                .joinToString()
        }

        scrollTo("src")
        compose.onNodeWithTag("git_file_src").performClick()
        compose.waitForIdle()
        assertTrue(rowText("src/main.kt").contains(app.getString(R.string.terminal_git_status_added)))
        assertTrue(rowText("src/main.kt").contains("src/main.kt"))
        scrollTo("src")
        compose.onNodeWithTag("git_file_src").performClick()
        compose.waitForIdle()

        scrollTo("build")
        compose.onNodeWithTag("git_file_build").performClick()
        compose.waitForIdle()
        assertTrue(rowText("build/out.log").contains(app.getString(R.string.terminal_git_status_ignored)))
        scrollTo("build")
        compose.onNodeWithTag("git_file_build").performClick()
        compose.waitForIdle()

        assertTrue(rowText("README.md").contains(app.getString(R.string.terminal_git_status_deleted)))
        assertTrue(rowText("notes.md").contains(app.getString(R.string.terminal_git_status_untracked)))
        // 干净文件显示 H（无变动），目录聚合子树最强状态
        assertTrue(rowText("clean.txt").contains(app.getString(R.string.terminal_git_status_clean)))
        assertTrue(rowText("clean.txt").contains("clean.txt"))
        assertTrue(rowText("src").contains(app.getString(R.string.terminal_git_status_added)))
        assertTrue(rowText("src").contains("src"))
        assertTrue(rowText("build").contains(app.getString(R.string.terminal_git_status_ignored)))
    }

    @Test
    fun Git改动文件长按菜单提供暂存取消暂存放弃并携带旧路径() {
        val callbacks = RecordingCallbacks()
        val state =
            TerminalUiState(
                drawerOpen = true,
                repoRoot = "/root/work/demo-menu-actions",
                repoStatusKnown = true,
                repoFiles =
                    statusTree(
                        listOf("README.md", "src/main.kt"),
                        " M README.md\u0000R  src/main.kt\u0000src/old.kt\u0000",
                    ),
            )
        render(state, callbacks)
        compose.waitForIdle()
        compose.onNodeWithTag("git_file_src").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("git_file_README.md").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithTag("git_menu_stage_README.md").assertExists()
        compose.onNodeWithTag("git_menu_unstage_README.md").assertDoesNotExist()
        compose.onNodeWithTag("git_menu_discard_README.md").assertExists()
        compose.onNodeWithTag("git_menu_rename_README.md").assertExists()
        compose.onNodeWithTag("git_menu_delete_README.md").assertExists()
        compose.onNodeWithTag("git_menu_stage_README.md").performClick()
        compose.waitForIdle()
        assertEquals("README.md", callbacks.staged)

        compose.onNodeWithTag("git_file_README.md").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithTag("git_menu_discard_README.md").performClick()
        compose.waitForIdle()
        assertEquals("README.md" to GitChangeKind.UNSTAGED, callbacks.discarded)
        assertEquals(null, callbacks.discardedOrigin)

        compose.onNodeWithTag("git_file_src/main.kt").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithTag("git_menu_unstage_src/main.kt").assertExists()
        compose.onNodeWithTag("git_menu_stage_src/main.kt").assertDoesNotExist()
        compose.onNodeWithTag("git_menu_discard_src/main.kt").assertExists()
        compose.onNodeWithTag("git_menu_rename_src/main.kt").assertExists()
        compose.onNodeWithTag("git_menu_delete_src/main.kt").assertExists()
        compose.onNodeWithTag("git_menu_unstage_src/main.kt").performClick()
        compose.waitForIdle()
        assertEquals("src/main.kt", callbacks.unstaged)
        assertEquals("src/old.kt", callbacks.unstagedOrigin)

        compose.onNodeWithTag("git_file_src/main.kt").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithTag("git_menu_discard_src/main.kt").performClick()
        compose.waitForIdle()
        assertEquals("src/main.kt" to GitChangeKind.STAGED, callbacks.discarded)
        assertEquals("src/old.kt", callbacks.discardedOrigin)

        compose.onNodeWithTag("git_file_src/main.kt").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithTag("git_menu_rename_src/main.kt").performClick()
        compose.waitForIdle()
        assertEquals("src/main.kt", callbacks.renameRequested)

        compose.onNodeWithTag("git_file_src/main.kt").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithTag("git_menu_delete_src/main.kt").performClick()
        compose.waitForIdle()
        assertEquals("src/main.kt", callbacks.deleted)
    }

    @Test
    fun Git未跟踪与忽略条目均支持重命名删除() {
        val callbacks = RecordingCallbacks()
        val state =
            TerminalUiState(
                drawerOpen = true,
                repoRoot = "/root/work/demo-menu-untracked",
                repoStatusKnown = true,
                repoFiles =
                    statusTree(
                        listOf("notes.md", "build/out.log"),
                        "?? notes.md\u0000!! build/out.log\u0000",
                    ),
            )
        render(state, callbacks)
        compose.waitForIdle()
        compose.onNodeWithTag("git_file_build").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("git_file_notes.md").performTouchInput { longClick() }
        compose.waitForIdle()
        for (action in listOf("stage", "discard", "rename", "delete")) {
            compose.onNodeWithTag("git_menu_${action}_notes.md").assertExists()
        }
        compose.onNodeWithTag("git_menu_rename_notes.md").performClick()
        assertEquals("notes.md", callbacks.renameRequested)

        compose.onNodeWithTag("git_file_notes.md").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithTag("git_menu_delete_notes.md").performClick()
        assertEquals("notes.md", callbacks.deleted)

        // 目录行同样支持重命名/删除
        compose.onNodeWithTag("git_file_build").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithTag("git_menu_rename_build").assertExists()
        compose.onNodeWithTag("git_menu_delete_build").assertExists()
        compose.onNodeWithTag("git_menu_delete_build").performClick()
        assertEquals("build", callbacks.deleted)

        // 纯忽略文件不再弹空菜单：可重命名/删除，但不提供暂存类动作
        compose.onNodeWithTag("git_file_build/out.log").performTouchInput { longClick() }
        compose.waitForIdle()
        for (action in listOf("stage", "unstage", "discard")) {
            compose.onNodeWithTag("git_menu_${action}_build/out.log").assertDoesNotExist()
        }
        for (action in listOf("rename", "delete")) {
            compose.onNodeWithTag("git_menu_${action}_build/out.log").assertExists()
        }
    }

    @Test
    fun Git状态未知时不弹出长按菜单() {
        val callbacks = RecordingCallbacks()
        val state =
            TerminalUiState(
                drawerOpen = true,
                repoRoot = "/root/work/demo-status-unknown",
                repoStatusKnown = false,
                repoFiles = GitOpsTree.buildTree(listOf("notes.md", "ignored.log")),
            )
        render(state, callbacks)
        compose.waitForIdle()

        compose.onNodeWithTag("git_file_notes.md").performTouchInput { longClick() }
        compose.waitForIdle()
        for (action in listOf("stage", "unstage", "discard", "rename", "delete")) {
            compose.onNodeWithTag("git_menu_${action}_notes.md").assertDoesNotExist()
        }
    }

    @Test
    fun Git删除状态文件长按菜单不提供删除而保留重命名() {
        val callbacks = RecordingCallbacks()
        val state =
            TerminalUiState(
                drawerOpen = true,
                repoRoot = "/root/work/demo-staged-delete",
                repoStatusKnown = true,
                repoFiles =
                    statusTree(
                        listOf("gone.txt", "both.txt", "unstaged-gone.txt"),
                        "D  gone.txt\u0000D  both.txt\u0000?? both.txt\u0000 D unstaged-gone.txt\u0000",
                    ),
            )
        render(state, callbacks)
        compose.waitForIdle()

        val app = RuntimeEnvironment.getApplication()
        val both =
            compose
                .onNodeWithTag("git_file_both.txt")
                .fetchSemanticsNode()
                .config[SemanticsProperties.ContentDescription]
                .joinToString()
        assertTrue(both.contains(app.getString(R.string.terminal_git_status_deleted)))

        compose.onNodeWithTag("git_file_gone.txt").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithTag("git_menu_unstage_gone.txt").assertExists()
        compose.onNodeWithTag("git_menu_discard_gone.txt").assertExists()
        compose.onNodeWithTag("git_menu_rename_gone.txt").assertExists()
        compose.onNodeWithTag("git_menu_delete_gone.txt").assertDoesNotExist()
        compose.onNodeWithTag("git_menu_unstage_gone.txt").performClick()
        compose.waitForIdle()
        assertEquals("gone.txt", callbacks.unstaged)

        compose.onNodeWithTag("git_file_both.txt").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithTag("git_menu_unstage_both.txt").assertExists()
        compose.onNodeWithTag("git_menu_discard_both.txt").assertExists()
        compose.onNodeWithTag("git_menu_stage_both.txt").assertDoesNotExist()
        compose.onNodeWithTag("git_menu_rename_both.txt").assertExists()
        compose.onNodeWithTag("git_menu_delete_both.txt").assertDoesNotExist()
        compose.onNodeWithTag("git_menu_discard_both.txt").performClick()
        compose.waitForIdle()
        assertEquals("both.txt" to GitChangeKind.STAGED, callbacks.discarded)

        compose.onNodeWithTag("git_file_unstaged-gone.txt").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithTag("git_menu_stage_unstaged-gone.txt").assertExists()
        compose.onNodeWithTag("git_menu_discard_unstaged-gone.txt").assertExists()
        compose.onNodeWithTag("git_menu_rename_unstaged-gone.txt").assertExists()
        compose.onNodeWithTag("git_menu_delete_unstaged-gone.txt").assertDoesNotExist()
    }

    @Test
    fun Git暂存删除与同名忽略合并后仍提供重命名() {
        val callbacks = RecordingCallbacks()
        val state =
            TerminalUiState(
                drawerOpen = true,
                repoRoot = "/root/work/demo-staged-delete-ignored",
                repoStatusKnown = true,
                repoFiles =
                    statusTree(
                        listOf("build/out.log"),
                        "D  build/out.log\u0000!! build/out.log\u0000",
                    ),
            )
        render(state, callbacks)
        compose.waitForIdle()
        compose.onNodeWithTag("git_file_build").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("git_file_build/out.log").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithTag("git_menu_unstage_build/out.log").assertExists()
        compose.onNodeWithTag("git_menu_discard_build/out.log").assertExists()
        compose.onNodeWithTag("git_menu_stage_build/out.log").assertDoesNotExist()
        compose.onNodeWithTag("git_menu_rename_build/out.log").assertExists()
        compose.onNodeWithTag("git_menu_delete_build/out.log").assertDoesNotExist()
        compose.onNodeWithTag("git_menu_unstage_build/out.log").performClick()
        compose.waitForIdle()
        assertEquals("build/out.log", callbacks.unstaged)
    }

    @Test
    fun Git干净已跟踪文件长按菜单提供重命名删除() {
        val callbacks = RecordingCallbacks()
        val state =
            TerminalUiState(
                drawerOpen = true,
                repoRoot = "/root/work/demo-menu-clean",
                repoStatusKnown = true,
                repoFiles = statusTree(listOf("clean.txt"), ""),
            )
        render(state, callbacks)
        compose.waitForIdle()

        compose.onNodeWithTag("git_file_clean.txt").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithTag("git_menu_rename_clean.txt").assertExists()
        compose.onNodeWithTag("git_menu_delete_clean.txt").assertExists()
        compose.onNodeWithTag("git_menu_stage_clean.txt").assertDoesNotExist()
        compose.onNodeWithTag("git_menu_unstage_clean.txt").assertDoesNotExist()
        compose.onNodeWithTag("git_menu_discard_clean.txt").assertDoesNotExist()
        compose.onNodeWithTag("git_menu_rename_clean.txt").performClick()
        compose.waitForIdle()
        assertEquals("clean.txt", callbacks.renameRequested)

        compose.onNodeWithTag("git_file_clean.txt").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithTag("git_menu_delete_clean.txt").performClick()
        compose.waitForIdle()
        assertEquals("clean.txt", callbacks.deleted)
    }

    @Test
    fun Git提交计数非零时使用警告色() {
        val warning = Color(0xFFFFB74D)
        val normal = Color(0xFF112233)
        assertEquals("有变更用警告色", warning, gitCommitCountColor(1, warning, normal))
        assertEquals("有变更用警告色", warning, gitCommitCountColor(3, warning, normal))
        assertEquals("无变更用默认色", normal, gitCommitCountColor(0, warning, normal))
    }

    @Test
    fun Git工具栏提交按钮点击触发提交动作() {
        val callbacks = RecordingCallbacks()
        val state =
            TerminalUiState(
                drawerOpen = true,
                repoRoot = "/root/work/demo-commit-bar",
                repoFiles = GitOpsTree.buildTree(listOf("src/main.kt"), GitOpsStatus.parseFileStatuses("A  src/main.kt\u0000")),
                repoChanges = GitChanges(staged = listOf(GitChangeFile("src/main.kt", 'A'))),
            )
        render(state, callbacks)
        compose.waitForIdle()
        val app = RuntimeEnvironment.getApplication()

        // 数字是「暂存数/变更数」
        compose.onNodeWithText(app.getString(R.string.terminal_git_commit_count, 1, 1)).assertIsDisplayed()
        compose.onNodeWithTag("git_action_commit").assertIsDisplayed().performClick()
        assertEquals("commit", callbacks.gitAction)
    }

    @Test
    fun Git修改状态文件菜单可查看差异() {
        val callbacks = RecordingCallbacks()
        val state =
            TerminalUiState(
                drawerOpen = true,
                repoRoot = "/root/work/demo-diff",
                repoFiles = GitOpsTree.buildTree(listOf("src/main.kt"), GitOpsStatus.parseFileStatuses(" M src/main.kt\u0000")),
                repoChanges = GitChanges(unstaged = listOf(GitChangeFile("src/main.kt", 'M'))),
                repoStatusKnown = true,
            )
        render(state, callbacks)
        compose.waitForIdle()
        compose.onNodeWithTag("git_file_src").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("git_file_src/main.kt").performTouchInput { longClick() }
        compose.waitForIdle()

        compose.onNodeWithTag("git_menu_diff_src/main.kt").assertIsDisplayed().performClick()
        assertEquals("src/main.kt" to GitChangeKind.UNSTAGED, callbacks.diffed)
    }

    @Test
    fun Git仅有未暂存变动时提交按钮可用且计数为零暂存() {
        val state =
            TerminalUiState(
                drawerOpen = true,
                repoRoot = "/root/work/demo-unstaged",
                repoFiles = GitOpsTree.buildTree(listOf("src/main.kt"), GitOpsStatus.parseFileStatuses(" M src/main.kt\u0000")),
                repoChanges = GitChanges(unstaged = listOf(GitChangeFile("src/main.kt", 'M'))),
            )
        render(state, RecordingCallbacks())
        compose.waitForIdle()
        val app = RuntimeEnvironment.getApplication()

        // 0/1：未暂存文件可在提交弹窗里勾选后一起提交，按钮不禁用
        compose.onNodeWithText(app.getString(R.string.terminal_git_commit_count, 0, 1)).assertIsDisplayed()
        compose.onNodeWithTag("git_action_commit").assertIsEnabled()
        compose.onNodeWithTag(TestTags.TERMINAL_GIT_SEARCH).assertIsDisplayed()
        compose.onNodeWithTag("git_file_src").assertIsDisplayed()
    }

    @Test
    fun Git文件树全部无变动时提交按钮禁用() {
        val state =
            TerminalUiState(
                drawerOpen = true,
                repoRoot = "/root/work/demo-clean",
                repoFiles = GitOpsTree.buildTree(listOf("src/main.kt"), GitOpsStatus.parseFileStatuses("")),
                repoChanges = GitChanges(),
            )
        render(state, RecordingCallbacks())
        compose.waitForIdle()
        val app = RuntimeEnvironment.getApplication()

        compose.onNodeWithText(app.getString(R.string.terminal_git_commit_count, 0, 0)).assertIsDisplayed()
        compose.onNodeWithTag("git_action_commit").assertIsNotEnabled()
        compose.onNodeWithTag(TestTags.TERMINAL_GIT_SEARCH).assertIsDisplayed()
        compose.onNodeWithTag("git_file_src").assertIsDisplayed()
    }

    @Test
    fun Git无受版本管理文件时列出工作区目录并可点击切换() {
        val callbacks = RecordingCallbacks()
        val state =
            TerminalUiState(
                drawerOpen = true,
                repoRoot = null,
                repoWorkspaceDirs =
                    listOf(
                        GitWorkspaceDir("alpha", "/root/work/alpha"),
                        GitWorkspaceDir("beta", "/root/work/beta"),
                    ),
            )
        render(state, callbacks)
        compose.waitForIdle()

        compose.onNodeWithTag("git_workspace_dir_alpha").assertIsDisplayed()
        compose.onNodeWithTag("git_workspace_dir_beta").assertIsDisplayed()
        compose.onNodeWithTag("git_workspace_dir_beta").performClick()
        compose.waitForIdle()
        assertEquals("beta", callbacks.workspaceDir?.name)
        assertEquals("/root/work/beta", callbacks.workspaceDir?.path)
    }

    @Test
    fun Git空仓库文件树为空时列出工作区目录() {
        val state =
            TerminalUiState(
                drawerOpen = true,
                repoRoot = "/root/work/empty",
                repoWorkspaceDirs = listOf(GitWorkspaceDir("alpha", "/root/work/alpha")),
            )
        render(state, RecordingCallbacks())
        compose.waitForIdle()

        compose.onNodeWithTag("git_workspace_dir_alpha").assertIsDisplayed()
        compose
            .onNodeWithText(RuntimeEnvironment.getApplication().getString(R.string.terminal_git_empty_hint))
            .assertDoesNotExist()
    }

    @Test
    fun Git短屏300dp聚焦搜索时保留搜索框与结果区高度() = assertShortScreenSearchLayout(300.dp)

    @Test
    fun Git短屏340dp聚焦搜索时保留搜索框与结果区高度() = assertShortScreenSearchLayout(340.dp)

    private fun assertShortScreenSearchLayout(height: Dp) {
        val state =
            GitDrawerState(
                repoRoot = "/root/work/demo-short-search",
                files = GitOpsTree.buildTree(listOf("src/main.kt")),
                changes = GitChanges(unstaged = listOf(GitChangeFile("README.md", 'M'))),
            )
        renderGitDrawer(state, RecordingCallbacks(), height = height)
        compose.waitForIdle()

        compose.onNodeWithTag(TestTags.TERMINAL_GIT_SEARCH).performClick()
        compose.waitForIdle()

        val density =
            RuntimeEnvironment
                .getApplication()
                .resources.displayMetrics.density
        val searchHeight =
            compose
                .onNodeWithTag(TestTags.TERMINAL_GIT_SEARCH)
                .fetchSemanticsNode()
                .boundsInRoot.height
        assertTrue("$height 搜索框高度应不小于 44dp，实际 $searchHeight", searchHeight >= 44f * density)
        val fileHeight =
            compose
                .onNodeWithTag("git_file_src")
                .fetchSemanticsNode()
                .boundsInRoot.height
        assertTrue("$height 文件结果区应保留至少 48dp，实际 $fileHeight", fileHeight >= 48f * density)
        compose.onNodeWithTag("git_commit_message").assertDoesNotExist()
    }

    @Test
    fun Git紧凑高度仍展示提交拉取推送与历史操作() {
        val state =
            GitDrawerState(
                repoRoot = "/root/work/demo-short-actions",
                files = GitOpsTree.buildTree(listOf("src/main.kt")),
            )
        renderGitDrawer(state, RecordingCallbacks(), height = 300.dp)
        compose.waitForIdle()

        for (key in listOf("commit", "pull", "push", "log")) {
            compose.onNodeWithTag("git_action_$key").assertIsDisplayed()
        }
    }

    @Test
    fun Git工具栏与搜索框暴露本地化标签() {
        val state =
            TerminalUiState(
                drawerOpen = true,
                repoRoot = "/root/work/demo-semantics",
                repoFiles = GitOpsTree.buildTree(listOf("src/main.kt"), GitOpsStatus.parseFileStatuses("A  src/main.kt\u0000")),
                repoChanges = GitChanges(staged = listOf(GitChangeFile("src/main.kt", 'A'))),
            )
        render(state, RecordingCallbacks())
        compose.waitForIdle()

        val app = RuntimeEnvironment.getApplication()
        compose.onNodeWithTag("git_changes_group_staged").assertDoesNotExist()
        compose.onNodeWithText(app.getString(R.string.terminal_git_commit_count, 1, 1)).assertExists()
        // 搜索栏总是显示
        compose.onNodeWithText(app.getString(R.string.terminal_git_search_label)).assertExists()
        compose.onNodeWithTag(TestTags.TERMINAL_GIT_SEARCH).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(app.getString(R.string.terminal_git_search_hint)).assertExists()
    }

    @Test
    fun Git搜索框暴露本地化标签() {
        val state =
            TerminalUiState(
                drawerOpen = true,
                repoRoot = "/root/work/demo-search-semantics",
                repoFiles = GitOpsTree.buildTree(listOf("src/main.kt")),
            )
        render(state, RecordingCallbacks())
        compose.waitForIdle()

        val app = RuntimeEnvironment.getApplication()
        compose.onNodeWithText(app.getString(R.string.terminal_git_search_label)).assertExists()
        compose.onNodeWithText(app.getString(R.string.terminal_git_commit_hint)).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.TERMINAL_GIT_SEARCH).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(app.getString(R.string.terminal_git_search_hint)).assertExists()
    }

    @Test
    fun Git长按菜单操作满足最小触控目标() {
        val state =
            TerminalUiState(
                drawerOpen = true,
                repoRoot = "/root/work/demo-touch",
                repoStatusKnown = true,
                repoFiles = statusTree(listOf("README.md"), " M README.md"),
            )
        render(state, RecordingCallbacks())
        compose.waitForIdle()

        compose.onNodeWithTag("git_file_README.md").performTouchInput { longClick() }
        compose.waitForIdle()

        val density =
            RuntimeEnvironment
                .getApplication()
                .resources.displayMetrics.density
        val minTouch = 48f * density
        for (action in listOf("stage", "discard", "rename", "delete")) {
            val touch =
                compose
                    .onNodeWithTag("git_menu_${action}_README.md")
                    .fetchSemanticsNode()
                    .touchBoundsInRoot
            assertTrue("$action 触控目标不足：${touch.width}×${touch.height}", touch.width >= minTouch && touch.height >= minTouch)
        }
    }

    @Test
    fun Git忙碌时菜单操作与提交按钮禁用() {
        val state =
            TerminalUiState(
                drawerOpen = true,
                repoRoot = "/root/work/demo-busy",
                repoStatusKnown = true,
                repoFiles = statusTree(listOf("src/main.kt"), "A  src/main.kt"),
                repoChanges = GitChanges(staged = listOf(GitChangeFile("src/main.kt", 'A'))),
                repoBusy = true,
            )
        render(state, RecordingCallbacks())
        compose.waitForIdle()

        compose.onNodeWithTag("git_action_commit").assertIsNotEnabled()
        compose.onNodeWithTag("git_file_src").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("git_file_src/main.kt").performTouchInput { longClick() }
        compose.waitForIdle()
        for (action in listOf("unstage", "discard", "rename", "delete")) {
            compose.onNodeWithTag("git_menu_${action}_src/main.kt").assertIsNotEnabled()
        }
    }

    @Test
    fun 点击Git文件树文件触发打开() {
        val callbacks = RecordingCallbacks()
        val state =
            TerminalUiState(
                drawerOpen = true,
                repoRoot = "/root/work/demo",
                repoFiles = GitOpsTree.buildTree(listOf("src/main.kt", "README.md")),
            )
        render(state, callbacks)
        compose.waitForIdle()

        compose.onNodeWithTag("git_file_README.md").performClick()
        assertEquals("README.md", callbacks.openedFile)
    }

    @Test
    fun 点击Git文件树右侧箭头同样打开文件() {
        val callbacks = RecordingCallbacks()
        val state =
            TerminalUiState(
                drawerOpen = true,
                repoRoot = "/root/work/demo-arrow",
                repoFiles = GitOpsTree.buildTree(listOf("README.md")),
            )
        render(state, callbacks)
        compose.waitForIdle()

        compose.onNodeWithTag("git_file_open_README.md").performClick()
        assertEquals("README.md", callbacks.openedFile)
    }

    @Test
    fun 长按Git文件树目录提供重命名删除() {
        val callbacks = RecordingCallbacks()
        val state =
            TerminalUiState(
                drawerOpen = true,
                repoRoot = "/root/work/demo-dir-menu",
                repoStatusKnown = true,
                repoFiles = statusTree(listOf("src/main.kt"), "A  src/main.kt"),
            )
        render(state, callbacks)
        compose.waitForIdle()

        compose.onNodeWithTag("git_file_src").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithTag("git_menu_rename_src").assertExists()
        compose.onNodeWithTag("git_menu_delete_src").assertExists()
        compose.onNodeWithTag("git_menu_stage_src").assertDoesNotExist()
        compose.onNodeWithTag("git_menu_rename_src").performClick()
        assertEquals("src", callbacks.renameRequested)
    }

    @Test
    fun 点击Git文件树目录只展开不打开() {
        val callbacks = RecordingCallbacks()
        val state =
            TerminalUiState(
                drawerOpen = true,
                repoRoot = "/root/work/demo",
                repoFiles = GitOpsTree.buildTree(listOf("src/main.kt")),
            )
        render(state, callbacks)
        compose.waitForIdle()

        compose.onNodeWithTag("git_file_src/main.kt").assertDoesNotExist()
        compose.onNodeWithTag("git_file_src").performClick()
        assertEquals(null, callbacks.openedFile)
        compose.onNodeWithTag("git_file_src/main.kt").assertIsDisplayed()
    }

    @Test
    fun Git文件树展开状态在离开页面后保留() {
        val state =
            TerminalUiState(
                drawerOpen = true,
                repoRoot = "/root/work/remember-expansion",
                repoFiles = GitOpsTree.buildTree(listOf("src/main.kt")),
            )
        // 组合随页面切换销毁重建：模拟跳转代码编辑器后返回
        val visible = mutableStateOf(true)
        val terminalView = TerminalView(RuntimeEnvironment.getApplication(), null)
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                if (visible.value) {
                    TerminalScreen(state = state, callbacks = RecordingCallbacks(), terminalView = terminalView)
                }
            }
        }
        compose.onNodeWithTag("git_file_src").performClick()
        compose.onNodeWithTag("git_file_src/main.kt").assertIsDisplayed()

        visible.value = false
        compose.waitForIdle()
        visible.value = true
        compose.waitForIdle()

        compose.onNodeWithTag(TestTags.TERMINAL_DRAWER_CLOSE).assertIsDisplayed()
        compose.onNodeWithTag("git_file_src/main.kt").assertIsDisplayed()
    }

    @Test
    fun Git搜索输入即过滤文件树() {
        val ui =
            mutableStateOf(
                TerminalUiState(
                    drawerOpen = true,
                    repoRoot = "/root/work/search-filter",
                    repoFiles = GitOpsTree.buildTree(listOf("src/main.kt", "README.md")),
                ),
            )
        val live =
            object : TerminalCallbacks by RecordingCallbacks() {
                override fun onGitQueryChange(query: String) {
                    ui.value = ui.value.copy(gitSearch = ui.value.gitSearch.withQuery(query))
                }
            }
        renderLive(ui, live)

        compose.onNodeWithTag(TestTags.TERMINAL_GIT_SEARCH).performTextInput("main")
        compose.waitForIdle()

        compose.onNodeWithTag("git_file_src/main.kt").assertIsDisplayed()
        compose.onNodeWithTag("git_file_README.md").assertDoesNotExist()
    }

    @Test
    fun Git搜索停顿后自动执行内容搜索() {
        val ui =
            mutableStateOf(
                TerminalUiState(
                    drawerOpen = true,
                    repoRoot = "/root/work/search-debounce",
                    repoFiles = GitOpsTree.buildTree(listOf("src/main.kt")),
                ),
            )
        val searches = mutableListOf<String>()
        val live =
            object : TerminalCallbacks by RecordingCallbacks() {
                override fun onGitQueryChange(query: String) {
                    ui.value = ui.value.copy(gitSearch = ui.value.gitSearch.withQuery(query))
                }

                override fun onGitSearch(query: String) {
                    searches.add(query)
                }
            }
        renderLive(ui, live)

        compose.onNodeWithTag(TestTags.TERMINAL_GIT_SEARCH).performTextInput("hello")
        compose.waitForIdle()
        assertTrue("停顿前不应触发搜索", searches.isEmpty())

        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        assertEquals(listOf("hello"), searches)
    }

    @Test
    fun Git搜索失败后不自动重试() {
        val ui =
            mutableStateOf(
                TerminalUiState(
                    drawerOpen = true,
                    repoRoot = "/root/work/search-failure",
                    repoFiles = GitOpsTree.buildTree(listOf("src/main.kt")),
                ),
            )
        var calls = 0
        val live =
            object : TerminalCallbacks by RecordingCallbacks() {
                override fun onGitQueryChange(query: String) {
                    ui.value = ui.value.copy(gitSearch = ui.value.gitSearch.withQuery(query))
                }

                override fun onGitSearch(query: String) {
                    calls++
                    // 模拟宿主开始搜索（与 ViewModel 一致：searched 立即置为当前关键字）
                    ui.value = ui.value.copy(gitSearch = ui.value.gitSearch.copy(query = query, searched = query, searching = true))
                }
            }
        renderLive(ui, live)

        compose.onNodeWithTag(TestTags.TERMINAL_GIT_SEARCH).performTextInput("fail")
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        assertEquals(1, calls)

        // 模拟搜索失败：宿主回退 searched，关键字不变
        compose.runOnIdle {
            ui.value = ui.value.copy(gitSearch = ui.value.gitSearch.copy(searched = null, searching = false))
        }
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()
        assertEquals("失败后不应自动重试", 1, calls)
    }

    @Test
    fun Git搜索命中展示并可打开文件() {
        val callbacks = RecordingCallbacks()
        val state =
            TerminalUiState(
                drawerOpen = true,
                repoRoot = "/root/work/search-hits",
                repoFiles = GitOpsTree.buildTree(listOf("src/main.kt")),
                gitSearch = GitSearchState(query = "hello", searched = "hello", hits = listOf(GitSearchHit("src/main.kt", 3, "val hello = 1"))),
            )
        render(state, callbacks)
        compose.waitForIdle()

        compose.onNodeWithTag("git_hit_src/main.kt:3").assertIsDisplayed()
        compose.onNodeWithTag("git_hit_src/main.kt:3").performClick()
        assertEquals("src/main.kt", callbacks.openedFile)
    }

    @Test
    fun Git搜索无命中展示提示() {
        val state =
            TerminalUiState(
                drawerOpen = true,
                repoRoot = "/root/work/search-empty",
                repoFiles = GitOpsTree.buildTree(listOf("src/main.kt")),
                gitSearch = GitSearchState(query = "nope", searched = "nope"),
            )
        render(state)
        compose.waitForIdle()

        compose.onNodeWithText(RuntimeEnvironment.getApplication().getString(R.string.terminal_git_search_empty)).assertIsDisplayed()
    }

    @Test
    fun 水平侧滑打开抽屉() {
        var opens = 0
        val callbacks =
            object : TerminalCallbacks by RecordingCallbacks() {
                override fun onOpenDrawer() {
                    opens++
                }
            }
        render(TerminalUiState(), callbacks)
        compose.waitForIdle()

        compose.onRoot().performTouchInput {
            swipe(
                start = Offset(width * 0.05f, height * 0.5f),
                end = Offset(width * 0.8f, height * 0.5f),
            )
        }
        compose.waitForIdle()
        assertEquals(1, opens)
    }

    @Test
    fun 斜向滑动不打开抽屉() {
        var opens = 0
        val callbacks =
            object : TerminalCallbacks by RecordingCallbacks() {
                override fun onOpenDrawer() {
                    opens++
                }
            }
        render(TerminalUiState(), callbacks)
        compose.waitForIdle()

        compose.onRoot().performTouchInput {
            swipe(
                start = Offset(width * 0.05f, height * 0.3f),
                end = Offset(width * 0.8f, height * 0.9f),
            )
        }
        compose.waitForIdle()
        assertEquals(0, opens)
    }

    @Test
    fun 左滑关闭已展开的抽屉() {
        val callbacks = RecordingCallbacks()
        val state = TerminalUiState(drawerOpen = true)
        render(state, callbacks)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()

        compose.onRoot().performTouchInput {
            swipe(
                start = Offset(width * 0.8f, height * 0.5f),
                end = Offset(width * 0.05f, height * 0.5f),
            )
        }
        compose.waitForIdle()
        assertEquals(false, callbacks.drawerChanged)
    }

    @Test
    fun 点击抽屉外侧区域关闭抽屉() {
        val callbacks = RecordingCallbacks()
        val state = TerminalUiState(drawerOpen = true)
        render(state, callbacks)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()

        compose.onNodeWithTag(TestTags.TERMINAL_DRAWER_OUTSIDE).performTouchInput { click() }
        compose.waitForIdle()
        assertEquals(false, callbacks.drawerChanged)
    }

    @Test
    fun 抽屉展开展示会话并标记当前会话() {
        val callbacks = RecordingCallbacks()
        val state =
            TerminalUiState(
                drawerOpen = true,
                sessions =
                    listOf(
                        SessionItem("1. bash", running = true, current = true),
                        SessionItem("2. node", running = true, current = false),
                    ),
            )
        render(state, callbacks)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()

        compose.onNodeWithText("2. node").assertIsDisplayed().assertHasClickAction()
        val app = RuntimeEnvironment.getApplication()
        compose
            .onNodeWithText("1. bash")
            .assertIsDisplayed()
            .assertHasNoClickAction()
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.StateDescription,
                    app.getString(R.string.terminal_session_running),
                ),
            )
        val current = app.getString(R.string.terminal_current)
        compose.onNodeWithText(current).assertIsDisplayed()
        // 点击非当前会话整行即切换
        compose.onNodeWithText("2. node").performClick()
        compose.waitForIdle()
        assertEquals(1, callbacks.switched)
    }

    @Test
    fun 会话抽屉标题新建会话触发回调() {
        val callbacks = RecordingCallbacks()
        render(TerminalUiState(drawerOpen = true), callbacks)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()

        compose.onNodeWithTag(TestTags.SESSION_NEW).assertIsDisplayed().performClick()
        assertEquals(1, callbacks.newSession)
    }

    @Test
    fun 抽屉关闭按钮触发收起() {
        val callbacks = RecordingCallbacks()
        render(TerminalUiState(drawerOpen = true), callbacks)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()

        compose.onNodeWithTag(TestTags.TERMINAL_DRAWER_CLOSE).performClick()
        assertEquals(false, callbacks.drawerChanged)
    }

    @Test
    fun 无会话时抽屉展示空态() {
        render(TerminalUiState(drawerOpen = true))
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()

        val empty =
            RuntimeEnvironment
                .getApplication()
                .getString(R.string.terminal_no_sessions)
        compose.onNodeWithText(empty).assertIsDisplayed()
    }

    @Test
    fun 无会话时顶栏纯打开抽屉不新建会话() {
        val callbacks = RecordingCallbacks()
        render(TerminalUiState(), callbacks)
        compose.waitForIdle()

        val app = RuntimeEnvironment.getApplication()
        compose
            .onNodeWithContentDescription(app.getString(R.string.drawer_open))
            .assertIsDisplayed()
            .performClick()
        compose.waitForIdle()
        assertEquals(1, callbacks.opens)
        assertEquals(0, callbacks.newSession)
    }

    @Test
    fun 已退出会话标记退出状态语义() {
        val state =
            TerminalUiState(
                drawerOpen = true,
                sessions = listOf(SessionItem("1. bash", running = false, current = false)),
            )
        render(state)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()

        val app = RuntimeEnvironment.getApplication()
        compose
            .onNodeWithText(app.getString(R.string.terminal_session_exited, "1. bash"))
            .assertIsDisplayed()
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.StateDescription,
                    app.getString(R.string.terminal_session_exited_state),
                ),
            )
    }
}
