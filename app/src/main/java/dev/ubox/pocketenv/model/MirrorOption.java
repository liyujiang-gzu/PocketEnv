package dev.ubox.pocketenv.model;

import dev.ubox.pocketenv.R;
import dev.ubox.pocketenv.runtime.UbuntuProcess;
import dev.ubox.pocketenv.util.Async;

import android.app.Activity;
import android.content.Context;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;

/**
 * 一类软件源（APT/NPM/PyPI/GO）的可选项与切换逻辑。
 *
 * <p>四套源的「描述 / 选择弹窗 / 应用」行为完全同构，收敛到这里后，
 * 新增一类源只需声明一个 {@code MirrorOption[]} 数组，不再复制三个方法。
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

  /**
   * 弹出选择框并应用所选源，当前生效的源会在名称后标注 ✓。
   *
   * @param titleRes  弹窗标题资源，如 R.string.settings_mirror_pick_apt
   * @param options   可选源列表
   * @param current   当前生效的源值（原始 URL / 镜像地址），用于标注 ✓；可为空
   * @param suffix    成功提示的补充说明（可为空串），如「，下次安装时会自动 apt update」
   * @param onApplying 选中后、切换开始前的回调（调用方把对应行设为「切换中…」）
   * @param onChanged 切换结束后（无论成败）的刷新回调
   */
  public static void choose(Activity activity, int titleRes, MirrorOption[] options,
      String current, String suffix, Runnable onApplying, Runnable onChanged) {
    String[] labels = new String[options.length];
    for (int i = 0; i < options.length; i++) {
      MirrorOption option = options[i];
      // 当前生效源：在名称后加 ✓，便于一眼看出在用哪个
      String mark = option.isCurrent(current) ? "  ✓" : "";
      labels[i] = option.label(activity) + mark + "\n" + option.detail;
    }
    new AlertDialog.Builder(activity)
        .setTitle(titleRes)
        .setItems(labels, (dialog, which) ->
            apply(activity, options[which], suffix, onApplying, onChanged))
        .show();
  }

  private static void apply(Activity activity, MirrorOption option, String suffix,
      Runnable onApplying, Runnable onChanged) {
    onApplying.run();
    Async.run(activity, "settings-mirror-" + option.id,
        () -> UbuntuProcess.runScript(activity, "ubox-" + option.script + " " + option.id,
            UbuntuProcess.timeoutMs(15)),
        () -> {
          Toast.makeText(activity, activity.getString(R.string.settings_mirror_switched,
              option.label(activity)) + suffix, Toast.LENGTH_LONG).show();
          onChanged.run();
        },
        error -> {
          Toast.makeText(activity, activity.getString(R.string.settings_mirror_switch_failed,
              error.getMessage()), Toast.LENGTH_LONG)
              .show();
          onChanged.run();
        });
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
