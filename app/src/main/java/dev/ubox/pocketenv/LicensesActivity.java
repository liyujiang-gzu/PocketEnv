package dev.ubox.pocketenv;

import dev.ubox.pocketenv.ui.EdgeToEdge;
import dev.ubox.pocketenv.ui.Theme;
import dev.ubox.pocketenv.ui.UiViews;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.AppCompatTextView;
import androidx.appcompat.widget.Toolbar;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

/**
 * 第三方开源许可列表，点击条目弹窗查看许可全文。
 *
 * <p>组件清单来自 {@code assets/licenses/licenses.json}，由 Gradle 任务
 * {@code generateLicenseReport} 自动枚举打包进 APK 的依赖（含传递依赖）+ 原生库生成，
 * 不再硬编码，避免随依赖变化漂移。许可标 UNKNOWN 的条目会在详情里提示待人工核实。
 */
public class LicensesActivity extends AppCompatActivity {
  private static final String MANIFEST_ASSET = "licenses/licenses.json";

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);

    LinearLayout list = new LinearLayout(this);
    list.setOrientation(LinearLayout.VERTICAL);
    list.setPadding(UiViews.dp(this, 16), UiViews.dp(this, 8), UiViews.dp(this, 16), UiViews.dp(this, 24));

    List<Component> components = loadComponents();
    if (components.isEmpty()) {
      AppCompatTextView empty = UiViews.text(this, "未能加载许可清单（assets/licenses/licenses.json 缺失或损坏）。\n"
          + "请运行 ./gradlew generateLicenseReport 重新生成。", 13, Theme.TEXT_DIM);
      empty.setPadding(0, UiViews.dp(this, 8), 0, 0);
      list.addView(empty);
    }
    for (final Component c : components) {
      LinearLayout row = UiViews.row(this, c.name, null);
      String summary = c.version != null ? c.license + " · " + c.version : c.license;
      UiViews.subtitle(row).setText(summary);
      row.setOnClickListener(v -> showLicenseDetail(c));
      list.addView(row);
    }

    ScrollView scroll = new ScrollView(this);
    scroll.addView(list);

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
    setTitle("第三方开源许可");
    getSupportActionBar().setDisplayHomeAsUpEnabled(true);
    EdgeToEdge.padForSystemBars(root);
  }

  @Override
  public boolean onNavigateUp() {
    finish();
    return true;
  }

  /** 从 assets 读取组件清单；解析失败返回空列表，由调用方提示。 */
  private List<Component> loadComponents() {
    List<Component> out = new ArrayList<>();
    try (BufferedReader reader = new BufferedReader(
        new InputStreamReader(getAssets().open(MANIFEST_ASSET)))) {
      StringBuilder json = new StringBuilder();
      String line;
      while ((line = reader.readLine()) != null) json.append(line).append('\n');
      JSONArray array = new JSONArray(json.toString());
      for (int i = 0; i < array.length(); i++) {
        JSONObject o = array.getJSONObject(i);
        Component c = new Component();
        c.name = o.optString("name", "");
        c.version = o.isNull("version") ? null : o.optString("version", null);
        c.license = o.optString("license", "UNKNOWN");
        c.homepage = o.isNull("homepage") ? null : o.optString("homepage", null);
        c.licenseFile = o.isNull("licenseFile") ? null : o.optString("licenseFile", null);
        if (!c.name.isEmpty()) out.add(c);
      }
    } catch (Exception error) {
      Toast.makeText(this, "加载许可清单失败：" + error.getMessage(), Toast.LENGTH_LONG).show();
    }
    return out;
  }

  /** 弹出单个组件的许可详情：许可 + 版本 + 主页 + 完整协议全文（若有）。 */
  private void showLicenseDetail(Component c) {
    StringBuilder body = new StringBuilder();
    body.append("许可：").append(c.license);
    if (c.version != null) body.append("\n版本：").append(c.version);
    if (c.homepage != null) body.append("\n主页：").append(c.homepage);
    body.append('\n');

    if (c.licenseFile != null) {
      body.append("\n──────── 许可协议全文 ────────\n\n");
      try (BufferedReader reader = new BufferedReader(
          new InputStreamReader(getAssets().open(c.licenseFile)))) {
        String line;
        while ((line = reader.readLine()) != null) body.append(line).append('\n');
      } catch (Exception error) {
        body.append("（许可文件读取失败：").append(error.getMessage()).append("）\n");
      }
    } else if (c.license.startsWith("UNKNOWN")) {
      body.append("\n⚠️ 该组件的许可无法确证，对外分发前请人工核实。\n");
    } else if (c.homepage != null) {
      body.append("\n该组件的完整许可协议可在其主页查看。\n");
    }

    ScrollView scroll = new ScrollView(this);
    AppCompatTextView view = UiViews.text(this, body.toString(), 13, 0xFFDDDDDD);
    view.setTextIsSelectable(true);
    view.setPadding(UiViews.dp(this, 16), UiViews.dp(this, 12), UiViews.dp(this, 16), UiViews.dp(this, 12));
    scroll.addView(view);

    new AlertDialog.Builder(this)
        .setTitle(c.name)
        .setView(scroll)
        .setPositiveButton("关闭", null)
        .show();
  }

  /** 一个第三方组件的许可元数据（对应 licenses.json 里的一个对象）。 */
  private static class Component {
    String name;
    String version;
    String license;
    String homepage;
    String licenseFile;
  }
}
