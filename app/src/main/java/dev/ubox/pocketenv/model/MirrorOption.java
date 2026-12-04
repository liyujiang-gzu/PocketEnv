package dev.ubox.pocketenv.model;

import dev.ubox.pocketenv.R;

import android.content.Context;

/**
 * 一类软件源（APT/NPM/PyPI/GO）的可选项与匹配逻辑。
 *
 * <p>四套源的「描述 / 匹配当前值」行为完全同构，收敛到这里后，
 * 新增一类源只需声明一个 {@code MirrorOption[]} 数组，不再复制方法。
 * 弹窗展示由 {@link dev.ubox.pocketenv.activity.SettingsActivity} 用 Compose 的 {@code DialogState.Menu} 呈现。
 */
public final class MirrorOption {
  public final String id;
  /** 标签的 string 资源 id（如 mirror_tuna），用 context.getString 取本地化文案。 */
  public final int labelRes;
  /** 展示用的第二行文字（域名或 URL）。 */
  public final String detail;
  /** 切换脚本参数（ubox-mirror 等）。 */
  public final String value;
  /** 切换脚本名：mirror / npm-registry / pypi-mirror / goproxy。 */
  public final String script;

  public MirrorOption(String id, int labelRes, String detail, String value, String script) {
    this.id = id;
    this.labelRes = labelRes;
    this.detail = detail;
    this.value = value;
    this.script = script;
  }

  /** 弹窗条目：名称 + 域名两行。 */
  public String dialogLabel(Context context) {
    return label(context) + "\n" + detail;
  }

  /** 本地化标签。 */
  public String label(Context context) {
    return context.getString(labelRes);
  }

  /**
   * 判断本选项是否为当前生效值。
   *
   * <p>兼容两种匹配形态：域名型源（APT）用包含匹配，URL 型源（NPM/PyPI/GO）用前缀匹配，
   * 这里两者都试，命中任一即视为当前值。
   */
  public boolean isCurrent(String current) {
    if (current == null || current.isEmpty()) return false;
    return current.startsWith(value) || current.contains(value);
  }

  /** 按包含关系匹配选项（域名型源，如 APT），未匹配时返回原值。 */
  public static String describe(Context context, MirrorOption[] options, String value) {
    if (value.isEmpty()) return context.getString(R.string.mirror_unknown);
    for (MirrorOption option : options)
      if (value.contains(option.value)) return option.label(context) + " · " + option.detail;
    return value;
  }

  /** 按前缀匹配（URL 型源），未配置时返回 fallback 文案。 */
  public static String describeByPrefix(Context context, MirrorOption[] options, String value,
      int emptyRes) {
    if (value.isEmpty()) return context.getString(emptyRes);
    for (MirrorOption option : options)
      if (value.startsWith(option.value)) return option.label(context) + " · " + option.detail;
    return value;
  }
}
