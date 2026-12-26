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
package cn.qqtheme.pocketenv.settings.ui

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.CjkFonts
import cn.qqtheme.pocketenv.shared.model.MirrorOption
import cn.qqtheme.pocketenv.shared.model.ToolSource
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.ui.components.AnchoredDropdownMenu
import cn.qqtheme.pocketenv.shared.ui.label

/** Linux 发行版上下文菜单动作：key 与对应 guest 命令。 */
internal object DistroActions {
    const val UPDATE_INDEX = "update_index"
    const val SECURITY_UPGRADE = "security_upgrade"
    const val CLEAN_ORPHANS = "clean_orphans"
    const val CROSS_VERSION_UPGRADE = "cross_version_upgrade"

    /** 更新包索引（-y 自动确认，非交互）。 */
    const val UPDATE_INDEX_COMMAND = "apt-get update -y"

    /** 仅升级安全补丁：确保安装 unattended-upgrades 后执行安全源升级。 */
    const val SECURITY_UPGRADE_COMMAND =
        "apt-get update -y && apt-get install -y unattended-upgrades && unattended-upgrade -d"

    /** 清理孤儿依赖：-y 自动确认后移除不再被依赖的包。 */
    const val CLEAN_ORPHANS_COMMAND = "apt-get autoremove --purge -y"

    /** 跨 LTS 大版本升级：调用 guest 助手脚本 ubox-release-upgrade（先升干净再 do-release-upgrade）。 */
    const val CROSS_VERSION_UPGRADE_COMMAND = "ubox-release-upgrade"
}

/** 设置页软件源类别：菜单选项与当前值都按类别取用。 */
internal object MirrorKinds {
    const val APT = "apt"
    const val NPM = "npm"
    const val PYPI = "pypi"
    const val GO = "go"

    fun of(toolId: String): String? =
        when (toolId) {
            "node" -> NPM
            "python" -> PYPI
            "golang" -> GO
            else -> null
        }
}

/** npm 源（registry）：切换走 ubox-npm-registry。 */
internal val NPM_REGISTRIES =
    arrayOf(
        MirrorOption("official", "mirror_official", "https://registry.npmjs.org", "https://registry.npmjs.org", "npm-registry"),
        MirrorOption("aliyun", "mirror_npm_alibaba", "https://registry.npmmirror.com", "https://registry.npmmirror.com", "npm-registry"),
        MirrorOption("tencent", "mirror_tencent", "https://mirrors.cloud.tencent.com/npm", "https://mirrors.cloud.tencent.com/npm", "npm-registry"),
        MirrorOption("huawei", "mirror_npm_huawei", "https://repo.huaweicloud.com/repository/npm", "https://repo.huaweicloud.com/repository/npm", "npm-registry"),
    )

/** PyPI 源：切换走 ubox-pypi-mirror（同时配 pip 和 uv）。 */
internal val PYPI_MIRRORS =
    arrayOf(
        MirrorOption("official", "mirror_official", "https://pypi.org/simple", "https://pypi.org/simple", "pypi-mirror"),
        MirrorOption("tuna", "mirror_tuna", "https://pypi.tuna.tsinghua.edu.cn/simple", "https://pypi.tuna.tsinghua.edu.cn/simple", "pypi-mirror"),
        MirrorOption("aliyun", "mirror_aliyun", "https://mirrors.aliyun.com/pypi/simple", "https://mirrors.aliyun.com/pypi/simple", "pypi-mirror"),
        MirrorOption("tencent", "mirror_tencent", "https://mirrors.cloud.tencent.com/pypi/simple", "https://mirrors.cloud.tencent.com/pypi/simple", "pypi-mirror"),
    )

/** GO 源（Go 模块代理 GOPROXY）：切换走 ubox-goproxy。 */
internal val GO_PROXIES =
    arrayOf(
        MirrorOption("official", "mirror_official", "https://proxy.golang.org", "https://proxy.golang.org", "goproxy"),
        MirrorOption("goproxy", "mirror_go_goproxy", "https://goproxy.cn", "https://goproxy.cn", "goproxy"),
    )

internal fun mirrorOptions(kind: String): Array<MirrorOption> =
    when (kind) {
        MirrorKinds.APT -> cn.qqtheme.pocketenv.shared.model.Mirrors.APT
        MirrorKinds.NPM -> NPM_REGISTRIES
        MirrorKinds.PYPI -> PYPI_MIRRORS
        MirrorKinds.GO -> GO_PROXIES
        else -> emptyArray()
    }

/** 当前源原始值：菜单据此勾选当前项。 */
internal fun SettingsUiState.currentMirror(kind: String): String =
    when (kind) {
        MirrorKinds.NPM -> npm
        MirrorKinds.PYPI -> pypi
        MirrorKinds.GO -> go
        else -> apt
    }

/** 锚定上下文菜单的单个条目：主标题 + 可选副标题 + 勾选态 + 可选下载图标。 */
internal data class MenuChoice(
    val key: String,
    val label: String,
    val detail: String? = null,
    val selected: Boolean = false,
    /** 未选中时行尾展示下载图标（如字体/浏览器组合菜单的「未安装项」）；选中项仍以 ✓ 表示。 */
    val downloadable: Boolean = false,
    /** 危险动作：菜单项文字标红（如跨版本升级）。 */
    val danger: Boolean = false,
)

/** 自定义下载源条目 key。 */
internal const val CUSTOM_SOURCE_KEY = "custom"

internal fun mirrorChoices(
    kind: String,
    state: SettingsUiState,
    context: Context,
): List<MenuChoice> {
    val current = state.currentMirror(kind)
    return mirrorOptions(kind).map { option ->
        MenuChoice(
            key = option.id,
            label = option.label(context),
            detail = option.detail,
            selected = option.isCurrent(current),
        )
    }
}

/** Playwright 配置菜单的浏览器（均按无头自动化使用；顺序即菜单展示顺序）。 */
internal val PLAYWRIGHT_BROWSERS = listOf("chromium", "firefox", "webkit")

/** 中日韩字体文案表：字体名与简介共用一张表，键即 `CjkFonts.Font` 的 titleKey/summaryKey。 */
private val FONT_STRINGS =
    mapOf(
        "font_noto_cjk" to R.string.font_noto_cjk,
        "font_noto_cjk_summary" to R.string.font_noto_cjk_summary,
        "font_wqy_microhei" to R.string.font_wqy_microhei,
        "font_wqy_microhei_summary" to R.string.font_wqy_microhei_summary,
        "font_lxgw_wenkai" to R.string.font_lxgw_wenkai,
        "font_lxgw_wenkai_summary" to R.string.font_lxgw_wenkai_summary,
        "font_arphic_uming" to R.string.font_arphic_uming,
        "font_arphic_uming_summary" to R.string.font_arphic_uming_summary,
    )

/** 未知 key 回退到「未知字体」，避免漏配时冒充某个具体字体。 */
internal fun fontStringRes(key: String): Int = FONT_STRINGS[key] ?: R.string.font_unknown

/** 中日韩字体菜单：字体名 + 覆盖范围说明，行尾标安装状态——已装 ✓，未装下载图标。 */
internal fun fontChoices(
    state: SettingsUiState,
    context: Context,
): List<MenuChoice> =
    CjkFonts.FONTS.map { font ->
        val installed = state.fonts[font.id()] == true
        MenuChoice(
            key = font.id(),
            label = context.getString(fontStringRes(font.titleKey())),
            detail = context.getString(fontStringRes(font.summaryKey())),
            selected = installed,
            downloadable = !installed,
        )
    }

/** 中日韩字体行的副标题：已装字体名列表，未装时提示；连接符按语言取，英文界面不出现顿号。 */
internal fun fontSubtitle(
    state: SettingsUiState,
    context: Context,
): String {
    val installed =
        CjkFonts.FONTS
            .filter { state.fonts[it.id()] == true }
            .map { context.getString(fontStringRes(it.titleKey())) }
    return if (installed.isEmpty()) {
        context.getString(R.string.settings_fonts_none)
    } else {
        context.getString(R.string.settings_fonts_installed, installed.joinToString(fontListSeparator(context)))
    }
}

/** 列表连接符：按当前语言取资源（中文顿号，其他语言逗号），与文案本地化同走 string 资源。 */
internal fun fontListSeparator(context: Context): String = context.getString(R.string.settings_fonts_separator)

internal fun playwrightBrowserName(browser: String): Int =
    when (browser) {
        "chromium" -> R.string.settings_playwright_chromium
        "firefox" -> R.string.settings_playwright_firefox
        else -> R.string.settings_playwright_webkit
    }

/**
 * Playwright 配置菜单：浏览器 × 下载源组合，行尾状态与字体菜单同构——
 * 上次下载的组合打 ✓，其余组合显示下载图标（点击即下载该组合）。
 * key 形如 firefox_npmmirror；无自定义源、无兼容性描述。
 */
internal fun playwrightBrowserChoices(
    state: SettingsUiState,
    context: Context,
): List<MenuChoice> =
    PLAYWRIGHT_BROWSERS.flatMap { browser ->
        ToolSource.PLAYWRIGHT_MIRRORS.map { mirror ->
            val key = browser + "_" + mirror.id
            val selected = key == state.playwrightBrowserChoice
            MenuChoice(
                key = key,
                label = context.getString(playwrightBrowserName(browser)) + " · " + mirror.label(context),
                selected = selected,
                downloadable = !selected,
            )
        }
    }

internal fun sourceChoices(
    tool: Toolbox.Tool,
    context: Context,
): List<MenuChoice> =
    tool.sources().map { MenuChoice(it.id, it.label(context), it.url) } +
        MenuChoice(
            CUSTOM_SOURCE_KEY,
            context.getString(R.string.settings_source_custom),
            context.getString(R.string.settings_source_custom_detail),
        )

/** 设置页统一列表菜单：锚定触发元素，条目可带说明与当前项勾选。 */
@Composable
internal fun SettingsMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    choices: List<MenuChoice>,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
    anchor: @Composable () -> Unit,
) {
    AnchoredDropdownMenu(expanded = expanded, onDismissRequest = onDismiss, modifier = modifier, anchor = anchor) {
        choices.forEach { choice ->
            DropdownMenuItem(
                text = {
                    Column {
                        Text(
                            text = choice.label,
                            color = if (choice.danger) MaterialTheme.colorScheme.error else Color.Unspecified,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        choice.detail?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                trailingIcon = {
                    when {
                        choice.selected ->
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.testTag("settings_menu_selected_${choice.key}"))
                        choice.downloadable ->
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.testTag("settings_menu_download_${choice.key}"))
                    }
                },
                onClick = { onPick(choice.key) },
                modifier = Modifier.testTag("settings_menu_${choice.key}"),
            )
        }
    }
}
