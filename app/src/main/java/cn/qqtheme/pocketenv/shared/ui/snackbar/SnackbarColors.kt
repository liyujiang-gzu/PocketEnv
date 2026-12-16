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
package cn.qqtheme.pocketenv.shared.ui.snackbar

import androidx.compose.ui.graphics.Color
import cn.qqtheme.pocketenv.shared.ui.theme.PocketError
import cn.qqtheme.pocketenv.shared.ui.theme.PocketOk
import cn.qqtheme.pocketenv.shared.ui.theme.PocketOnSurface
import cn.qqtheme.pocketenv.shared.ui.theme.PocketSnackbarSurface
import cn.qqtheme.pocketenv.shared.ui.theme.PocketWarning
import cn.qqtheme.pocketenv.shared.ui.theme.pocketCyan

/** 一类提示的三色：容器、正文、操作按钮。 */
data class SnackbarColors(
    val container: Color,
    val content: Color,
    val action: Color,
)

/** 语义色的深色容器：比页面卡片高一层，靠色相而非亮度区分类型。 */
private val SuccessContainer = Color(0xFF17421B)
private val WarningContainer = Color(0xFF3E2A00)
private val ErrorContainer = Color(0xFF4A1416)

/**
 * 按语义取配色。应用主题深色-only（见 `PocketEnvTheme`），故不做明暗分支；
 * 动态色开启时仅主色变化，浮层仍保持品牌深色以保证提示可读。
 */
fun snackbarColors(type: SnackbarType): SnackbarColors =
    when (type) {
        SnackbarType.SUCCESS -> SnackbarColors(SuccessContainer, Color(0xFFB9F6CA), PocketOk)
        SnackbarType.WARNING -> SnackbarColors(WarningContainer, Color(0xFFFFE0B2), PocketWarning)
        SnackbarType.ERROR -> SnackbarColors(ErrorContainer, Color(0xFFFFDAD6), PocketError)
        SnackbarType.INFO -> SnackbarColors(PocketSnackbarSurface, PocketOnSurface, pocketCyan)
    }
