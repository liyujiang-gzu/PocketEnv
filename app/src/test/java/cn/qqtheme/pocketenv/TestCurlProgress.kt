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

/**
 * 终端 curl 下载的判定：出现带选项的 curl 即视为下载调用。
 *
 * <p>只匹配 `curl -`（而非 `curl `），避免把 `ubox-install apt curl wget …`
 * 这类包名列表误判成下载。Toolbox 命令与 guest 脚本两处守卫共用此谓词，防止各自漂移。
 */
internal val TERMINAL_CURL = Regex("""\bcurl\s+-""")

/** 该行是否是缺少 `--progress-bar` 的终端 curl 下载。 */
internal fun lacksProgressBar(line: String): Boolean = TERMINAL_CURL.containsMatchIn(line) && !line.contains("--progress-bar")
