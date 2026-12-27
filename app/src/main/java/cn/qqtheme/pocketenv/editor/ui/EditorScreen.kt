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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.editor.editor.SoraCodeEditor
import cn.qqtheme.pocketenv.editor.language.EditorLanguages
import cn.qqtheme.pocketenv.editor.model.EditorColorSchema
import cn.qqtheme.pocketenv.editor.model.EditorDocument
import cn.qqtheme.pocketenv.editor.model.EditorFileError
import cn.qqtheme.pocketenv.editor.model.EditorFileException
import cn.qqtheme.pocketenv.editor.model.EditorPreferences
import cn.qqtheme.pocketenv.editor.model.defaultEditorPreferences
import cn.qqtheme.pocketenv.editor.repository.EditorRepository
import cn.qqtheme.pocketenv.shared.ui.components.PageScaffold
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.ui.theme.LocalPocketDarkTheme
import cn.qqtheme.pocketenv.shared.ui.theme.LocalPocketWarning
import io.github.rosemoe.sora.widget.CodeEditor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 编辑器打开失败：已知错误用资源文案，其余展示异常原因。 */
private data class EditorFailure(
    val error: EditorFileError?,
    val detail: String?,
)

/**
 * 代码编辑器页面：加载 Git 文件树选中的文件，使用 SoraCodeEditor 编辑并保存。
 *
 * <p>文件读写走 [EditorRepository] 直接访问 rootfs（不启动 proot）；保存后清除未保存标记。
 * 返回时若有未保存修改，先弹确认框，避免误触丢失内容。
 * 语法/配色/软换行等切换只改编辑器配置，正文与脏标记原样保留。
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
    // 未选过配色时按界面实际深浅取默认值；切换主题模式时由下方效应回退到匹配的默认配色
    val darkTheme = LocalPocketDarkTheme.current

    LaunchedEffect(route.guestPath) {
        loading = true
        failure = null
        try {
            // 缺口语法（JSON/TOML/Gradle）由资产补齐，必须先于编辑器构建完成注册，否则回退纯文本
            EditorLanguages.loadGapGrammars(context)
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
        onBack = onBack,
    )
}

@Composable
private fun EditorContent(
    route: EditorRoute,
    context: android.content.Context,
    repository: EditorRepository,
    document: EditorDocument,
    preferences: EditorPreferences,
    onBack: () -> Unit,
) {
    // 语法方案默认取扩展名推断结果（未匹配即 TEXT），用户可在菜单里临时覆盖；切换只换 tokenizer。
    var language by remember(document) { mutableStateOf(document.language) }
    // 只读是会话级临时态，刻意不持久化：每次打开文件默认只读，工具栏可切回编辑。
    var readOnly by remember { mutableStateOf(true) }
    var dirty by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var discard by remember { mutableStateOf(false) }
    // 脏基线：最后加载/保存的干净正文；保存成功后推进，脏标记随之归零。
    var savedText by remember(document) { mutableStateOf(document.text) }
    // sora 编辑器实例由 SoraCodeEditor 交出，供工具栏撤销/重做、符号插入、滚动与保存取正文。
    var codeEditor by remember { mutableStateOf<CodeEditor?>(null) }
    // 内容修订号：编辑/撤销/重做后自增，触发工具栏重组以刷新 canUndo/canRedo（sora 撤销栈非 Compose 状态）。
    var revision by remember { mutableStateOf(0) }
    // 偏好随菜单/开关变化本地演进并落盘；初始值来自持久化。
    var currentPreferences by remember(preferences) { mutableStateOf(preferences) }
    val scope = rememberCoroutineScope()

    val applyPreferences: (EditorPreferences) -> Unit = { prefs ->
        val safe = prefs.normalized()
        currentPreferences = safe
        persistPreferences(context, repository, safe)
    }

    // 主题模式切换后，不匹配当前深浅的配色回退到该模式默认并落盘；
    // 基于最新 currentPreferences，避免用打开文件时的旧快照覆盖本次会话改过的字号等偏好
    val darkTheme = LocalPocketDarkTheme.current
    LaunchedEffect(darkTheme) {
        if (currentPreferences.colorSchema.dark != darkTheme) {
            applyPreferences(currentPreferences.copy(colorSchema = EditorColorSchema.defaultFor(darkTheme)))
        }
    }

    val requestBack = {
        if (dirty) discard = true else onBack()
    }
    BackHandler(onBack = requestBack)

    val save = {
        if (!saving && dirty) {
            saving = true
            scope.launch {
                try {
                    val text = codeEditor?.text?.toString() ?: document.text
                    withContext(Dispatchers.IO) {
                        repository.write(route.guestPath, text, document)
                    }
                    // 基线推进到已写盘的快照；若写盘期间用户继续编辑，dirty 应仍为脏。
                    savedText = text
                    dirty = (codeEditor?.text?.toString() ?: text) != savedText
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

    val dirtyTitle =
        buildAnnotatedString {
            append(route.title)
            if (dirty) {
                withStyle(SpanStyle(color = MaterialTheme.colorScheme.error)) { append(" •") }
            }
        }
    PageScaffold(
        title = route.title,
        titleAnnotated = dirtyTitle,
        onBack = requestBack,
        topBarTransparent = true,
        actions = {
            if (dirty) {
                Text(
                    text = stringResource(R.string.editor_unsaved),
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalPocketWarning.current,
                    modifier = Modifier.padding(end = 4.dp),
                )
            }
        },
        maxContentWidth = null,
    ) {
        // 标题栏下方一整条编辑工具栏，编辑器占余下全部高度（PageScaffold 已消费 padding）。
        // 键盘弹出时整列收缩，底部快捷符号栏始终留在键盘上方。
        Column(Modifier.fillMaxSize().imePadding()) {
            HorizontalDivider()
            EditorToolbar(
                editor = codeEditor,
                readOnly = readOnly,
                onReadOnlyChange = { readOnly = it },
                canSave = dirty && !saving,
                onSave = save,
                revision = revision,
                preferences = currentPreferences,
                onPreferencesChange = applyPreferences,
                language = language,
                onLanguageChange = { language = it },
                onContentEdited = {
                    // sora undo/redo 也会触发 ContentListener（内部 Content.insert/delete 派发）；
                    // 此回调是防御性兜底：撤销/重做后重算脏标记并刷新撤销栈，双重触发无副作用。
                    dirty = codeEditor?.text?.toString() != savedText
                    revision++
                },
            )
            Box(Modifier.fillMaxWidth().weight(1f)) {
                SoraCodeEditor(
                    document = document,
                    language = language,
                    preferences = currentPreferences,
                    readOnly = readOnly,
                    baseline = savedText,
                    onDirtyChange = { newDirty ->
                        dirty = newDirty
                        revision++
                    },
                    onEditorReady = { codeEditor = it },
                    modifier = Modifier.fillMaxSize(),
                )
                EditorScrollActions(
                    editor = codeEditor,
                    modifier =
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 4.dp, bottom = 4.dp),
                )
            }
            EditorSymbolBar(editor = codeEditor, readOnly = readOnly)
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
