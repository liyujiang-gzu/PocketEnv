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
package cn.qqtheme.pocketenv.shared.model

/**
 * Gen Image MCP 连接器的运行时配置。
 *
 * <p>用户填写的服务根地址、API Key 与模型列表无法写进静态的 MCP 注册脚本，故在
 * 设置页保存后生成一个启动器脚本：先把变量导出成环境变量，再 exec 真正的二进制。
 * 各智能体统一注册该启动器路径，避免逐个客户端适配 env 语法。
 *
 * <p>纯数据 + 纯函数，无 Android 依赖，可单元测试。
 */
class GenImageConfig(
    baseUrl: String?,
    apiKey: String?,
    models: String?,
) {
    /** 归一化输入：去首尾空白与末尾斜杠；是否追加 /v1 由运行时按地址是否已带版本段决定。 */
    private val baseUrl: String = normalizeBaseUrl(baseUrl)
    private val apiKey: String = apiKey?.trim().orEmpty()
    private val models: String = models?.trim().orEmpty()

    fun baseUrl(): String = baseUrl

    fun apiKey(): String = apiKey

    fun models(): String = models

    /** 三项都填写才可注册；缺一项时服务无法工作。 */
    fun isComplete(): Boolean = baseUrl.isNotEmpty() && apiKey.isNotEmpty() && models.isNotEmpty()

    /** 生成启动器脚本内容；不包含 Gemini 变量。 */
    fun launcherScript(): String =
        "#!/bin/bash\n" +
            "# PocketEnv 自动生成：Gen Image MCP 启动器，请勿手改\n" +
            "command -v node >/dev/null 2>&1 || " +
            "{ echo '未找到 Node.js，请先在设置页「语言运行时」安装 Node.js' >&2; exit 1; }\n" +
            "export GEN_IMAGE_BASE_URL=" + shQuote(baseUrl) + "\n" +
            "export GEN_IMAGE_API_KEY=" + shQuote(apiKey) + "\n" +
            "export GEN_IMAGE_MODEL=" + shQuote(models) + "\n" +
            "export GEN_IMAGE_AUTO_FALLBACK='true'\n" +
            "exec node /usr/local/lib/ubox/gen-image-mcp.cjs \"$@\"\n"

    private fun normalizeBaseUrl(raw: String?): String {
        var value = raw?.trim().orEmpty()
        while (value.endsWith("/")) {
            value = value.substring(0, value.length - 1)
        }
        return value
    }

    companion object {
        /** 单引号包裹并按 POSIX 规则转义内部单引号，防止值被 shell 展开或截断。 */
        @JvmStatic
        fun shQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"
    }
}
