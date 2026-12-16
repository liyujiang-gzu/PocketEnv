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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.editor.model.EditorDocument
import cn.qqtheme.pocketenv.editor.model.EditorFileError
import cn.qqtheme.pocketenv.editor.model.EditorFileException
import cn.qqtheme.pocketenv.editor.model.EditorLanguage
import cn.qqtheme.pocketenv.editor.model.EditorPreferences
import cn.qqtheme.pocketenv.editor.model.toPreferences
import cn.qqtheme.pocketenv.editor.model.toSettings
import cn.qqtheme.pocketenv.editor.repository.EditorRepository
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.components.PageScaffold
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import io.ma7moud3ly.nemo.NemoCodeEditor
import io.ma7moud3ly.nemo.model.CodeState
import io.ma7moud3ly.nemo.model.Language
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

    LaunchedEffect(route.guestPath) {
        loading = true
        failure = null
        try {
            // 偏好读取失败不该拦住编辑器：回落到默认值继续打开文件。
            preferences =
                withContext(Dispatchers.IO) {
                    runCatching { repository.loadPreferences() }.getOrDefault(EditorPreferences())
                }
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
    val codeState =
        remember(document) {
            CodeState(initialCode = document.text, language = document.language.toNemoLanguage())
        }
    val settings = remember(preferences) { preferences.toSettings() }
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var discard by remember { mutableStateOf(false) }
    val dirty = codeState.contentChanged

    // 偏好写入交给 repository 的后台作用域：不随本页销毁被取消，失败时提示用户。
    val persistPreferences: () -> Unit = {
        repository.savePreferences(settings.toPreferences()) { saved ->
            if (!saved) SnackbarManager.error(context.getString(R.string.editor_menu_save_failed))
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
        actions = {
            if (dirty) {
                Text(
                    text = stringResource(R.string.editor_unsaved),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(end = 4.dp),
                )
            }
            IconButton(
                onClick = save,
                enabled = dirty && !saving,
                modifier = Modifier.testTag(TestTags.EDITOR_SAVE),
            ) {
                Icon(Icons.Default.Save, contentDescription = stringResource(R.string.editor_save))
            }
            EditorMenu(
                codeState = codeState,
                settings = settings,
                onChanged = persistPreferences,
            )
        },
        maxContentWidth = null,
    ) {
        NemoCodeEditor(
            state = codeState,
            settings = settings,
            modifier = Modifier.fillMaxSize().imePadding(),
        )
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
                    Text(stringResource(R.string.dialog_cancel), color = MaterialTheme.colorScheme.error)
                }
            },
        )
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

/** 本地 [EditorLanguage] 到 Nemo [Language] 的唯一映射出口；升级/替换编辑器时只改这里。 */
private fun EditorLanguage.toNemoLanguage(): Language =
    when (this) {
        EditorLanguage.KOTLIN -> Language.KOTLIN
        EditorLanguage.JAVA -> Language.JAVA
        EditorLanguage.PYTHON -> Language.PYTHON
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
    }
