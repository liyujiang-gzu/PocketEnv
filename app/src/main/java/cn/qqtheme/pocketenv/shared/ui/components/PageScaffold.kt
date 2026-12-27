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

import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import kotlin.OptIn

/** 页面内容默认最大宽度：平板/折叠屏上避免列表与长文被拉得过宽，手机不受影响。 */
val DefaultMaxContentWidth: Dp = 720.dp

/**
 * 二级/一级页面统一骨架：TopAppBar（可选返回或前置入口）+ 状态栏/导航栏 insets。
 *
 * 内容区在宽屏下居中并限制最大宽度（[maxContentWidth]），顶栏仍占满全宽；
 * Scaffold 的 [PaddingValues] 已由骨架自身消费，传给 [content] 的为空值，
 * 调用方无需（也不应）再应用一次。
 *
 * @param onBack 返回入口，优先占据顶栏前置位
 * @param navigationIcon 无返回时的前置入口（如侧边栏），与 [onBack] 互斥
 * @param leadingActions 返回箭头右侧的次级入口（如侧边栏、前进），仅在 [onBack] 存在时生效
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageScaffold(
    title: String,
    /** 富文本标题（可选）；提供时覆盖 [title]，用于标题内局部着色（如脏标记红点）。 */
    titleAnnotated: AnnotatedString? = null,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    navigationIcon: (@Composable () -> Unit)? = null,
    leadingActions: (@Composable RowScope.() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    maxContentWidth: Dp? = DefaultMaxContentWidth,
    /** 顶栏容器透明（无自身底色，布局占位不变）——代码编辑器等与内容色连续的页面用。 */
    topBarTransparent: Boolean = false,
    content: @Composable (PaddingValues) -> Unit,
) {
    Box(modifier = modifier) {
        Scaffold(
            topBar = {
                CenterAlignedTopAppBar(
                    colors =
                        if (topBarTransparent) {
                            TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color.Transparent)
                        } else {
                            TopAppBarDefaults.centerAlignedTopAppBarColors()
                        },
                    title = {
                        // 标题只占一行：超长时先省略，再以跑马灯滚动展示全文。
                        Text(
                            text = titleAnnotated ?: AnnotatedString(title),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.basicMarquee(),
                        )
                    },
                    navigationIcon = {
                        when {
                            onBack != null ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = onBack, modifier = Modifier.testTag(TestTags.BACK)) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = stringResource(R.string.action_back),
                                        )
                                    }
                                    leadingActions?.invoke(this)
                                }
                            navigationIcon != null -> navigationIcon()
                        }
                    },
                    actions = actions,
                )
            },
            bottomBar = bottomBar,
            content = { padding ->
                Box(
                    modifier =
                        Modifier
                            .padding(padding)
                            .consumeWindowInsets(padding)
                            .fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Box(
                        modifier =
                            Modifier
                                .then(
                                    if (maxContentWidth != null) {
                                        Modifier.widthIn(max = maxContentWidth)
                                    } else {
                                        Modifier
                                    },
                                ).fillMaxSize()
                                .testTag(TestTags.PAGE_CONTENT),
                    ) {
                        content(PaddingValues())
                    }
                }
            },
        )
    }
}

@Preview(name = "PageScaffold with back")
@Composable
private fun PageScaffoldPreview() {
    PocketEnvTheme(useDynamicColor = false) {
        PageScaffold(
            title = "Settings",
            onBack = {},
        ) { padding ->
            Column(Modifier.padding(padding).fillMaxSize()) {
                Text("Content", modifier = Modifier.padding(16.dp))
            }
        }
    }
}

@Preview(name = "PageScaffold no back")
@Composable
private fun PageScaffoldNoBackPreview() {
    PocketEnvTheme(useDynamicColor = false) {
        PageScaffold(title = "Projects") { padding ->
            Column(Modifier.padding(padding).fillMaxSize()) {
                Text("Content", modifier = Modifier.padding(16.dp))
            }
        }
    }
}
