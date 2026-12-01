package dev.ubox.pocketenv;

import android.app.Application;
import com.google.android.material.color.DynamicColors;

/**
 * 应用入口：Android 12+ 启用动态色（壁纸取色，符合 Material You）。
 * 低版本或壁纸不支持时回退到 styles.xml 定义的品牌橙暗色色板。
 */
public class PocketApp extends Application {
  @Override
  public void onCreate() {
    super.onCreate();
    DynamicColors.applyToActivitiesIfAvailable(this);
  }
}
