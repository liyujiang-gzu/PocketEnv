package dev.ubox.pocketenv.ui;

/**
 * 应用配色常量（Material 3 暗色色板）。UI 类统一从这里取值，避免颜色字面量散落。
 * 与 res/values/colors.xml 的 m3_* 令牌保持一致；动态色开启时 Android 12+ 由壁纸覆盖。
 */
public final class Theme {
  private Theme() {}

  /** 背景（最深）。 */
  public static final int BACKGROUND = 0xFF000000;
  /** 工具栏背景。 */
  public static final int SURFACE = 0xFF1C1B1F;
  /** 行/卡表面（surfaceContainer）。 */
  public static final int SURFACE_CONTAINER = 0xFF211F26;
  /** Ubuntu 橙，主操作色。 */
  public static final int ACCENT = 0xFFE95420;
  /** 已安装/已授权的绿色。 */
  public static final int OK = 0xFF81C784;
  /** 停止/卸载的红色（MD3 error）。 */
  public static final int DANGER = 0xFFF2B8B5;
  /** 正文白色。 */
  public static final int TEXT = 0xFFE6E1E5;
  /** 辅助文字灰色（onSurfaceVariant）。 */
  public static final int TEXT_DIM = 0xFFCAC4D0;
  /** 当前会话激活态背景（primaryContainer）。 */
  public static final int PRIMARY_CONTAINER = 0xFFFFDBC8;
  /** 当前会话激活态文字（onPrimaryContainer）。 */
  public static final int ON_PRIMARY_CONTAINER = 0xFF341200;
  /** 抽屉遮罩：MD3 规范 32% 黑。 */
  public static final int SCRIM = 0x52000000;
}
