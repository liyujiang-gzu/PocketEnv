package dev.ubox.pocketenv.util;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;

/**
 * 抽屉「命令与会话」里常用命令的持久化存储。
 *
 * <p>以 JSON 数组字符串存入 SharedPreferences；编解码用纯 Java 实现（不依赖
 * android.jar 的 org.json，便于 JVM 单元测试），坏数据一律回退为空列表。
 */
public final class CommandStore {
  // 包级可见：测试需注入坏持久化数据（Robolectric），引用真实键而非复制
  static final String PREF = "command_store";
  static final String KEY = "commands";

  private final SharedPreferences prefs;

  public CommandStore(Context context) {
    prefs = context.getSharedPreferences(PREF, Context.MODE_PRIVATE);
  }

  public List<String> load() {
    return decode(prefs.getString(KEY, null));
  }

  public void save(List<String> commands) {
    prefs.edit().putString(KEY, encode(commands)).apply();
  }

  /** 命令列表 -> JSON 数组字符串（每条命令做 JSON 字符串转义）。 */
  static String encode(List<String> commands) {
    StringBuilder sb = new StringBuilder("[");
    for (int i = 0; i < commands.size(); i++) {
      if (i > 0) sb.append(',');
      sb.append(quote(commands.get(i)));
    }
    return sb.append(']').toString();
  }

  /** JSON 数组字符串 -> 命令列表；null/空/坏数据返回空列表。 */
  static List<String> decode(String json) {
    List<String> out = new ArrayList<>();
    if (json == null || json.isBlank()) return out;
    String s = json.trim();
    if (s.length() < 2 || s.charAt(0) != '[' || s.charAt(s.length() - 1) != ']') return out;
    String inner = s.substring(1, s.length() - 1);
    if (inner.isBlank()) return out;
    int i = 0;
    while (i < inner.length()) {
      while (i < inner.length() && Character.isWhitespace(inner.charAt(i))) i++;
      if (i >= inner.length()) break;
      if (inner.charAt(i) != '"') return new ArrayList<>(); // 只接受字符串数组
      i++;
      StringBuilder item = new StringBuilder();
      boolean closed = false;
      while (i < inner.length()) {
        char c = inner.charAt(i);
        if (c == '\\') {
          if (i + 1 >= inner.length()) return new ArrayList<>();
          char e = inner.charAt(i + 1);
          switch (e) {
            case '"': item.append('"'); break;
            case '\\': item.append('\\'); break;
            case '/': item.append('/'); break;
            case 'b': item.append('\b'); break;
            case 'f': item.append('\f'); break;
            case 'n': item.append('\n'); break;
            case 'r': item.append('\r'); break;
            case 't': item.append('\t'); break;
            case 'u':
              if (i + 5 >= inner.length()) return new ArrayList<>();
              try {
                item.append((char) Integer.parseInt(inner.substring(i + 2, i + 6), 16));
              } catch (NumberFormatException e2) {
                return new ArrayList<>();
              }
              i += 4; // 外层再 +2，跳过 unicode 转义共 6 位
              break;
            default:
              return new ArrayList<>();
          }
          i += 2;
        } else if (c == '"') {
          closed = true;
          i++;
          break;
        } else {
          item.append(c);
          i++;
        }
      }
      if (!closed) return new ArrayList<>();
      out.add(item.toString());
      while (i < inner.length() && Character.isWhitespace(inner.charAt(i))) i++;
      if (i >= inner.length()) break;
      if (inner.charAt(i) != ',') return new ArrayList<>();
      i++;
    }
    return out;
  }

  /** JSON 字符串字面量（含首尾引号）。 */
  private static String quote(String s) {
    StringBuilder sb = new StringBuilder("\"");
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      switch (c) {
        case '"': sb.append("\\\""); break;
        case '\\': sb.append("\\\\"); break;
        case '\b': sb.append("\\b"); break;
        case '\f': sb.append("\\f"); break;
        case '\n': sb.append("\\n"); break;
        case '\r': sb.append("\\r"); break;
        case '\t': sb.append("\\t"); break;
        default:
          if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
          else sb.append(c);
      }
    }
    return sb.append('"').toString();
  }
}
