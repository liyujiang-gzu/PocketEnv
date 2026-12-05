package dev.ubox.pocketenv.model;

/**
 * Gen Image MCP 连接器的运行时配置。
 *
 * <p>用户填写的服务根地址、API Key 与模型列表无法写进静态的 MCP 注册脚本，故在
 * 设置页保存后生成一个启动器脚本：先把变量导出成环境变量，再 exec 真正的二进制。
 * 各智能体统一注册该启动器路径，避免逐个客户端适配 env 语法。
 *
 * <p>纯数据 + 纯函数，无 Android 依赖，可单元测试。
 */
public record GenImageConfig(String baseUrl, String apiKey, String models) {
  /** 归一化输入：去首尾空白，并去掉服务地址末尾的斜杠（服务会自动拼 /v1）。 */
  public GenImageConfig {
    baseUrl = baseUrl == null ? "" : baseUrl.trim();
    while (baseUrl.endsWith("/")) baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
    apiKey = apiKey == null ? "" : apiKey.trim();
    models = models == null ? "" : models.trim();
  }

  /** 三项都填写才可注册；缺一项时服务无法工作。 */
  public boolean isComplete() {
    return !baseUrl.isEmpty() && !apiKey.isEmpty() && !models.isEmpty();
  }

  /** 生成启动器脚本内容；不包含 Gemini 变量。 */
  public String launcherScript() {
    return "#!/bin/bash\n"
        + "# PocketEnv 自动生成：Gen Image MCP 启动器，请勿手改\n"
        + "export GEN_IMAGE_BASE_URL=" + shQuote(baseUrl) + "\n"
        + "export GEN_IMAGE_API_KEY=" + shQuote(apiKey) + "\n"
        + "export GEN_IMAGE_MODEL=" + shQuote(models) + "\n"
        + "export GEN_IMAGE_AUTO_FALLBACK='true'\n"
        + "exec gen-image-mcp \"$@\"\n";
  }

  /** 单引号包裹并按 POSIX 规则转义内部单引号，防止值被 shell 展开或截断。 */
  private static String shQuote(String value) {
    return "'" + value.replace("'", "'\\''") + "'";
  }
}
