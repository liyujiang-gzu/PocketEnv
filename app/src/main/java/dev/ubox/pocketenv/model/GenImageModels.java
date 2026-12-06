package dev.ubox.pocketenv.model;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Gen Image 模型列表获取：生成 guest 内的一次性 Node 脚本，并解析其输出。
 *
 * <p>请求走 guest 而不是 Android 网络栈，与服务实际运行环境一致，也不会被 Android
 * 的明文 HTTP 策略拦截。脚本只输出模型 ID，每行一个，Java 侧无需解析 JSON。
 */
public final class GenImageModels {
  private GenImageModels() {}

  /** 生成在 guest 中执行的脚本；地址和 Key 用单引号转义，避免被 shell 展开。 */
  public static String listScript(String baseUrl, String apiKey) {
    String base = baseUrl == null ? "" : baseUrl.trim();
    String key = apiKey == null ? "" : apiKey.trim();
    return "command -v node >/dev/null 2>&1 || { echo '未找到 Node，请先安装 Gen Image' >&2; exit 1; }\n"
        + "export GEN_IMAGE_BASE_URL=" + GenImageConfig.shQuote(base) + "\n"
        + "export GEN_IMAGE_API_KEY=" + GenImageConfig.shQuote(key) + "\n"
        + "node --no-warnings - <<'__UBOX_GEN_IMAGE_MODELS__'\n"
        + "const base = process.env.GEN_IMAGE_BASE_URL.replace(/\\/+$/, '').replace(/\\/v1$/, '');\n"
        + "const key = process.env.GEN_IMAGE_API_KEY;\n"
        + "fetch(base + '/v1/models', { headers: { Authorization: 'Bearer ' + key } })\n"
        + "  .then(async (res) => {\n"
        + "    if (!res.ok) {\n"
        + "      const body = (await res.text()).slice(0, 300);\n"
        + "      throw new Error('HTTP ' + res.status + (body ? ': ' + body : ''));\n"
        + "    }\n"
        + "    const json = await res.json();\n"
        + "    const list = Array.isArray(json) ? json : Array.isArray(json.data) ? json.data\n"
        + "      : Array.isArray(json.models) ? json.models : [];\n"
        + "    for (const item of list) {\n"
        + "      const id = typeof item === 'string' ? item : item && item.id;\n"
        + "      if (id) console.log(id);\n"
        + "    }\n"
        + "  })\n"
        + "  .catch((err) => {\n"
        + "    console.error(err && err.message ? err.message : String(err));\n"
        + "    process.exitCode = 1;\n"
        + "  });\n"
        + "__UBOX_GEN_IMAGE_MODELS__\n";
  }

  /** 解析脚本输出：去首尾空白、去重并保持服务返回顺序。 */
  public static List<String> parse(String output) {
    Set<String> unique = new LinkedHashSet<>();
    if (output != null) {
      for (String line : output.split("\\R")) {
        String id = line.trim();
        if (!id.isEmpty()) unique.add(id);
      }
    }
    return new ArrayList<>(unique);
  }
}
