package dev.ubox.pocketenv;

import dev.ubox.pocketenv.ui.EdgeToEdge;
import dev.ubox.pocketenv.ui.Theme;
import dev.ubox.pocketenv.ui.UiViews;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.AppCompatTextView;
import androidx.appcompat.widget.Toolbar;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStreamReader;

/**
 * 应用自身的许可协议页：展示随包的木兰宽松许可证第 2 版（MulanPSL-2.0）全文。
 *
 * <p>文本来自 {@code assets/licenses/MulanPSL-2.0.txt}，该文件由仓库根 {@code LICENSE} 拷贝而来；
 * 单测会校验两者一致，避免拷贝漂移。
 */
public class AppLicenseActivity extends AppCompatActivity {
  private static final String LICENSE_ASSET = "licenses/MulanPSL-2.0.txt";

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);

    AppCompatTextView body = UiViews.text(this, loadLicense(), 13, 0xFFDDDDDD);
    body.setTextIsSelectable(true);
    body.setPadding(
        UiViews.dp(this, 16), UiViews.dp(this, 8), UiViews.dp(this, 16), UiViews.dp(this, 24));

    ScrollView scroll = new ScrollView(this);
    scroll.setBackgroundColor(Theme.BACKGROUND);
    scroll.addView(body);

    Toolbar toolbar = new Toolbar(this);
    toolbar.setBackgroundColor(Theme.SURFACE);
    toolbar.setTitleTextColor(Theme.TEXT);
    toolbar.setMinimumHeight(UiViews.dp(this, 48));

    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setBackgroundColor(Theme.BACKGROUND);
    root.addView(
        toolbar,
        new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
    setContentView(root);
    setSupportActionBar(toolbar);
    setTitle("许可协议");
    getSupportActionBar().setDisplayHomeAsUpEnabled(true);
    EdgeToEdge.padForSystemBars(root);
  }

  @Override
  public boolean onNavigateUp() {
    finish();
    return true;
  }

  /** 读取随包的许可全文；缺失时给出提示而不是崩溃。 */
  private String loadLicense() {
    StringBuilder text = new StringBuilder();
    try (BufferedReader reader = new BufferedReader(
        new InputStreamReader(getAssets().open(LICENSE_ASSET)))) {
      String line;
      while ((line = reader.readLine()) != null) text.append(line).append('\n');
    } catch (Exception error) {
      Toast.makeText(this, "加载许可协议失败：" + error.getMessage(), Toast.LENGTH_LONG).show();
      return "未能加载许可协议原文，请在项目仓库查看 LICENSE。";
    }
    return text.toString();
  }
}
