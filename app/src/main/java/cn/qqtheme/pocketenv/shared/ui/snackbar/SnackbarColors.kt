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
import cn.qqtheme.pocketenv.shared.ui.theme.PocketOnSnackbarError
import cn.qqtheme.pocketenv.shared.ui.theme.PocketOnSnackbarSuccess
import cn.qqtheme.pocketenv.shared.ui.theme.PocketOnSnackbarWarning
import cn.qqtheme.pocketenv.shared.ui.theme.PocketOnSurface
import cn.qqtheme.pocketenv.shared.ui.theme.PocketSnackbarError
import cn.qqtheme.pocketenv.shared.ui.theme.PocketSnackbarSuccess
import cn.qqtheme.pocketenv.shared.ui.theme.PocketSnackbarSurface
import cn.qqtheme.pocketenv.shared.ui.theme.PocketSnackbarWarning
import cn.qqtheme.pocketenv.shared.ui.theme.PocketWarning
import cn.qqtheme.pocketenv.shared.ui.theme.pocketCyan

/** 一类提示的三色：容器、正文、操作按钮。 */
data class SnackbarColors(
    val container: Color,
    val content: Color,
    val action: Color,
)

/**
 * 按语义取配色。浮层为深容器浅文字、自持配色，与页面主题无关，故不做明暗分支——
 * 浅色主题下同样成立；动态色开启时仅主色变化，浮层仍保持品牌深色以保证提示可读。
 *
 * <p>色值本身归 `shared/ui/theme/Color.kt` 统一持有，这里只做「语义 → 令牌」映射。
 */
fun snackbarColors(type: SnackbarType): SnackbarColors =
    when (type) {
        SnackbarType.SUCCESS -> SnackbarColors(PocketSnackbarSuccess, PocketOnSnackbarSuccess, PocketOk)
        SnackbarType.WARNING -> SnackbarColors(PocketSnackbarWarning, PocketOnSnackbarWarning, PocketWarning)
        SnackbarType.ERROR -> SnackbarColors(PocketSnackbarError, PocketOnSnackbarError, PocketError)
        SnackbarType.INFO, SnackbarType.LOADING -> SnackbarColors(PocketSnackbarSurface, PocketOnSurface, pocketCyan)
    }
