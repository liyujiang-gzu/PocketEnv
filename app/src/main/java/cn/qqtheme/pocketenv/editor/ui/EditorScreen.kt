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
package cn.qqtheme.pocketenv.editor.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.editor.model.EditorDocument
import cn.qqtheme.pocketenv.editor.model.EditorFileError
import cn.qqtheme.pocketenv.editor.model.EditorFileException
import cn.qqtheme.pocketenv.editor.model.EditorLanguage
import cn.qqtheme.pocketenv.editor.model.EditorPreferences
import cn.qqtheme.pocketenv.editor.model.defaultEditorPreferences
import cn.qqtheme.pocketenv.editor.model.toPreferences
import cn.qqtheme.pocketenv.editor.model.toSettings
import cn.qqtheme.pocketenv.editor.repository.EditorRepository
import cn.qqtheme.pocketenv.shared.ui.components.PageScaffold
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.ui.theme.LocalPocketDarkTheme
import cn.qqtheme.pocketenv.shared.ui.theme.LocalPocketWarning
import io.ma7moud3ly.nemo.NemoCodeEditor
import io.ma7moud3ly.nemo.model.CodeState
import io.ma7moud3ly.nemo.model.Language
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 设置连续变化时的合并窗口：双指缩放与连点加减都只落盘一次。 */
private const val PREFERENCE_SAVE_DELAY_MS = 300L

/** 编辑器打开失败：已知错误用资源文案，其余展示异常原因。 */
private data class EditorFailure(
    val error: EditorFileError?,
    val detail: String?,
)

/**
 * 代码编辑器页面：加载 Git 文件树选中的文件，使用 NemoCodeEditor 编辑并保存。
 *
 * <p>文件读写走 [EditorRepository] 直接访问 rootfs（不启动 proot）；保存后清除未保存标记。
 * 返回时若有未保存修改，先弹确认框，避免误触丢失内容。
 */
@Composable
fun EditorScreen(
    route: EditorRoute,
    context: android.content.Context,
    onBack: () -> Unit,
) {
    val repository = remember(route.guestPath) { EditorRepository(context) }
    var document by remember(route.guestPath) { mutableStateOf<EditorDocument?>(null) }
    var preferences by remember(route.guestPath) { mutableStateOf(EditorPreferences()) }
    var failure by remember(route.guestPath) { mutableStateOf<EditorFailure?>(null) }
    var loading by remember(route.guestPath) { mutableStateOf(true) }
    // 未选过配色时按界面实际深浅取默认值；已选过的配色不受影响
    val darkTheme = LocalPocketDarkTheme.current

    LaunchedEffect(route.guestPath) {
        loading = true
        failure = null
        try {
            preferences = loadPreferencesOrDefault(repository, darkTheme)
            document = withContext(Dispatchers.IO) { repository.read(route.guestPath) }
        } catch (error: EditorFileException) {
            failure = EditorFailure(error.error, null)
        } catch (error: Exception) {
            failure = EditorFailure(null, error.message ?: error.javaClass.simpleName)
        } finally {
            loading = false
        }
    }

    val loaded = document
    if (loading || loaded == null) {
        PageScaffold(
            title = route.title,
            onBack = onBack,
            topBarTransparent = true,
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (loading) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.editor_loading),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    Text(
                        text =
                            failure?.let { editorFailureText(context, it) }
                                ?: context.getString(R.string.editor_error_not_found),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
        return
    }

    EditorContent(
        route = route,
        context = context,
        repository = repository,
        document = loaded,
        preferences = preferences,
        darkTheme = darkTheme,
        onBack = onBack,
    )
}

@Composable
@OptIn(FlowPreview::class)
private fun EditorContent(
    route: EditorRoute,
    context: android.content.Context,
    repository: EditorRepository,
    document: EditorDocument,
    preferences: EditorPreferences,
    darkTheme: Boolean,
    onBack: () -> Unit,
) {
    // 语法方案默认取扩展名推断结果（未匹配即 TEXT），用户可在菜单里临时覆盖。
    var language by remember(document) { mutableStateOf(document.language) }
    // codeState 只在打开文件时创建一次；换语法走 switchedTo，避免 remember 键变化时用旧正文重建。
    var codeState by remember(document) {
        mutableStateOf(CodeState(initialCode = document.text, language = document.language.toNemoLanguage()))
    }
    // 只读是会话级临时态，刻意不持久化：每次打开文件默认只读，工具栏可切回编辑。
    val settings = remember(preferences) { preferences.toSettings(readOnly = true) }
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var discard by remember { mutableStateOf(false) }
    val dirty = codeState.contentChanged
    // 换语言要重建 CodeState（language 是构造参数）；有未保存修改时重建会丢掉脏标记，先拦下。
    val changeLanguage: (EditorLanguage) -> Unit = { picked ->
        when (languageSwitchOutcome(language, picked, codeState.contentChanged)) {
            LanguageSwitch.IGNORE -> Unit
            LanguageSwitch.BLOCKED -> SnackbarManager.error(context.getString(R.string.editor_language_locked))
            LanguageSwitch.APPLY -> {
                language = picked
                codeState = codeState.switchedTo(picked.toNemoLanguage())
            }
        }
    }

    // 设置落盘只有这一条规则：菜单点击与双指缩放都改同一份 EditorSettings，改了就该存。
    // 连续调节用 debounce 合并为一次写入；离开页面前再补写一次，避免落在 300ms 窗口里丢掉。
    LaunchedEffect(settings) {
        snapshotFlow { settings.toPreferences(darkTheme) }
            .drop(1)
            .debounce(PREFERENCE_SAVE_DELAY_MS)
            .collect { persistPreferences(context, repository, it) }
    }
    DisposableEffect(settings) {
        onDispose {
            val current = settings.toPreferences(darkTheme)
            if (current != preferences) persistPreferences(context, repository, current)
        }
    }

    val requestBack = {
        if (codeState.contentChanged) discard = true else onBack()
    }
    BackHandler(onBack = requestBack)

    val save = {
        if (!saving && codeState.contentChanged) {
            saving = true
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        repository.write(route.guestPath, codeState.code, document)
                    }
                    codeState.commitChanges()
                    SnackbarManager.success(context.getString(R.string.editor_saved))
                } catch (error: EditorFileException) {
                    val detail = editorFailureText(context, EditorFailure(error.error, null))
                    SnackbarManager.error(context.getString(R.string.editor_save_failed, detail))
                } catch (error: Exception) {
                    val detail = error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
                    SnackbarManager.error(context.getString(R.string.editor_save_failed, detail))
                } finally {
                    saving = false
                }
            }
        }
    }

    PageScaffold(
        title = if (dirty) "${route.title} •" else route.title,
        onBack = requestBack,
        topBarTransparent = true,
        actions = {
            if (dirty) {
                Text(
                    text = stringResource(R.string.editor_unsaved),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(end = 4.dp),
                )
            }
        },
        maxContentWidth = null,
    ) {
        // 标题栏下方一整条编辑工具栏，编辑器占余下全部高度（PageScaffold 已消费 padding）。
        // 键盘弹出时整列收缩，底部快捷符号栏始终留在键盘上方。
        Column(Modifier.fillMaxSize().imePadding()) {
            // 标题栏与工具栏之间的分隔线（顶栏透明，用一条横线划出标题区边界）
            HorizontalDivider()
            EditorToolbar(
                codeState = codeState,
                settings = settings,
                canSave = dirty && !saving,
                onSave = save,
                language = language,
                onLanguageChange = changeLanguage,
            )
            Box(Modifier.fillMaxWidth().weight(1f)) {
                NemoCodeEditor(
                    state = codeState,
                    settings = settings,
                    modifier = Modifier.fillMaxSize(),
                )
                EditorScrollActions(
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 4.dp, bottom = 4.dp),
                )
            }
            EditorSymbolBar(codeState = codeState, settings = settings)
        }
    }

    if (discard) {
        AlertDialog(
            onDismissRequest = { discard = false },
            title = { Text(stringResource(R.string.editor_discard_title)) },
            text = { Text(stringResource(R.string.editor_discard_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        discard = false
                        onBack()
                    },
                ) {
                    Text(stringResource(R.string.editor_discard_confirm), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { discard = false }) {
                    Text(stringResource(R.string.dialog_cancel), color = LocalPocketWarning.current)
                }
            },
        )
    }
}

/** 偏好读取失败不拦住编辑器，回落到默认值；页面销毁导致的取消必须继续抛出。 */
private suspend fun loadPreferencesOrDefault(
    repository: EditorRepository,
    dark: Boolean,
): EditorPreferences =
    withContext(Dispatchers.IO) {
        try {
            repository.loadPreferences(dark)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            defaultEditorPreferences(dark)
        }
    }

/** 写入编辑器偏好：repository 在进程级作用域完成，失败时提示用户。 */
private fun persistPreferences(
    context: android.content.Context,
    repository: EditorRepository,
    preferences: EditorPreferences,
) {
    repository.savePreferences(preferences) { saved ->
        if (!saved) SnackbarManager.error(context.getString(R.string.editor_menu_save_failed))
    }
}

/** 已知错误映射到本地化文案；未知错误带出异常原因。 */
private fun editorFailureText(
    context: android.content.Context,
    failure: EditorFailure,
): String =
    when (failure.error) {
        EditorFileError.OUTSIDE_ROOTFS -> context.getString(R.string.editor_error_outside)
        EditorFileError.NOT_FOUND -> context.getString(R.string.editor_error_not_found)
        EditorFileError.NOT_REGULAR -> context.getString(R.string.editor_error_not_regular)
        EditorFileError.TOO_LARGE -> context.getString(R.string.editor_error_too_large)
        EditorFileError.NOT_UTF8 -> context.getString(R.string.editor_error_not_utf8)
        EditorFileError.IO_ERROR -> context.getString(R.string.editor_error_io)
        null -> failure.detail.orEmpty().ifBlank { context.getString(R.string.editor_error_unknown) }
    }

/** 语法切换的三种结果：同方案忽略、有未保存修改阻止、其余应用。 */
internal enum class LanguageSwitch { IGNORE, BLOCKED, APPLY }

/** 判定一次语法切换是否安全；阻止分支保护未保存修改不被重建 CodeState 清掉。 */
internal fun languageSwitchOutcome(
    current: EditorLanguage,
    picked: EditorLanguage,
    dirty: Boolean,
): LanguageSwitch =
    when {
        picked == current -> LanguageSwitch.IGNORE
        dirty -> LanguageSwitch.BLOCKED
        else -> LanguageSwitch.APPLY
    }

/**
 * 换语法时重建 [CodeState]：以当前正文为基线。
 *
 * <p>不能用打开文件时的 `document.text`：保存后正文已前进，旧正文会把编辑器拉回保存前，
 * 再次保存就会覆盖磁盘上的新内容。
 */
internal fun CodeState.switchedTo(language: Language): CodeState = CodeState(initialCode = code, language = language)

/** 本地 [EditorLanguage] 到 Nemo [Language] 的唯一映射出口；升级/替换编辑器时只改这里。 */
private fun EditorLanguage.toNemoLanguage(): Language =
    when (this) {
        EditorLanguage.KOTLIN -> Language.KOTLIN
        EditorLanguage.JAVA -> Language.JAVA
        EditorLanguage.PYTHON -> Language.PYTHON
        EditorLanguage.MICRO_PYTHON -> Language.MICRO_PYTHON
        EditorLanguage.JAVASCRIPT -> Language.JAVASCRIPT
        EditorLanguage.REACT_JSX -> Language.REACT_JSX
        EditorLanguage.TYPESCRIPT -> Language.TYPESCRIPT
        EditorLanguage.REACT_TSX -> Language.REACT_TSX
        EditorLanguage.HTML -> Language.HTML
        EditorLanguage.CSS -> Language.CSS
        EditorLanguage.JSON -> Language.JSON
        EditorLanguage.XML -> Language.XML
        EditorLanguage.MARKDOWN -> Language.MARKDOWN
        EditorLanguage.C -> Language.C
        EditorLanguage.C_HEADER -> Language.C_HEADER
        EditorLanguage.CPP -> Language.CPP
        EditorLanguage.RUST -> Language.RUST
        EditorLanguage.GO -> Language.GO
        EditorLanguage.SWIFT -> Language.SWIFT
        EditorLanguage.DART -> Language.DART
        EditorLanguage.PHP -> Language.PHP
        EditorLanguage.RUBY -> Language.RUBY
        EditorLanguage.SHELL -> Language.SHELL
        EditorLanguage.SQL -> Language.SQL
        EditorLanguage.YAML -> Language.YAML
        EditorLanguage.TOML -> Language.TOML
        EditorLanguage.GRADLE -> Language.GRADLE
        EditorLanguage.TEXT -> Language.TEXT
        EditorLanguage.BLANK -> Language.BLANK
    }
