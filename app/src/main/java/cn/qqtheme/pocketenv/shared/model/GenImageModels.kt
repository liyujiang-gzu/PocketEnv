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

import java.util.LinkedHashSet

/**
 * Gen Image 模型列表获取：生成 guest 内的一次性 Node 脚本，并解析其输出。
 *
 * <p>请求走 guest 而不是 Android 网络栈，与服务实际运行环境一致，也不会被 Android
 * 的明文 HTTP 策略拦截。脚本只输出模型 ID，每行一个，Java 侧无需解析 JSON。
 */
class GenImageModels private constructor() {
    companion object {
        /** 生成在 guest 中执行的脚本；地址和 Key 用单引号转义，避免被 shell 展开。 */
        @JvmStatic
        fun listScript(
            baseUrl: String?,
            apiKey: String?,
        ): String {
            val base = baseUrl?.trim().orEmpty()
            val key = apiKey?.trim().orEmpty()
            return "command -v node >/dev/null 2>&1 || { echo '未找到 Node，请先安装 Gen Image' >&2; exit 1; }\n" +
                "export GEN_IMAGE_BASE_URL=" + GenImageConfig.shQuote(base) + "\n" +
                "export GEN_IMAGE_API_KEY=" + GenImageConfig.shQuote(key) + "\n" +
                "node --no-warnings - <<'__UBOX_GEN_IMAGE_MODELS__'\n" +
                "const base = process.env.GEN_IMAGE_BASE_URL.replace(/\\/+\$/, '');\n" +
                "const api = /\\/v\\d+[a-z0-9]*\$/i.test(base) ? base : base + '/v1';\n" +
                "const key = process.env.GEN_IMAGE_API_KEY;\n" +
                "fetch(api + '/models', { headers: { Authorization: 'Bearer ' + key } })\n" +
                "  .then(async (res) => {\n" +
                "    if (!res.ok) {\n" +
                "      const body = (await res.text()).slice(0, 300);\n" +
                "      throw new Error('HTTP ' + res.status + (body ? ': ' + body : ''));\n" +
                "    }\n" +
                "    const json = await res.json();\n" +
                "    const list = Array.isArray(json) ? json : Array.isArray(json.data) ? json.data\n" +
                "      : Array.isArray(json.models) ? json.models : [];\n" +
                "    for (const item of list) {\n" +
                "      const id = typeof item === 'string' ? item : item && item.id;\n" +
                "      if (id) console.log(id);\n" +
                "    }\n" +
                "  })\n" +
                "  .catch((err) => {\n" +
                "    console.error(err && err.message ? err.message : String(err));\n" +
                "    process.exitCode = 1;\n" +
                "  });\n" +
                "__UBOX_GEN_IMAGE_MODELS__\n"
        }

        /** 解析脚本输出：去首尾空白、去重并保持服务返回顺序。 */
        @JvmStatic
        fun parse(output: String?): List<String> {
            val unique = LinkedHashSet<String>()
            if (output != null) {
                for (line in output.split("\\R".toRegex())) {
                    val id = line.trim()
                    if (id.isNotEmpty()) unique.add(id)
                }
            }
            return ArrayList(unique)
        }
    }
}
