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

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

/**
 * 第三方开源许可列表，点击条目跳转详情页查看许可全文。
 *
 * <p>组件清单来自 {@code assets/licenses/licenses.json}，由 Gradle 任务
 * {@code generateLicenseReport} 自动枚举打包进 APK 的依赖（含传递依赖）+ 原生库生成，
 * 不再硬编码，避免随依赖变化漂移。许可标 UNKNOWN 的条目会在详情里提示待人工核实。
 *
 * <p>详情页 {@link LicenseDetailActivity} 与 APP 自身许可详情共用，本类只负责组装正文。
 */
public class ThirdPartyActivity extends AppCompatActivity {
  private static final String MANIFEST_ASSET = "licenses/licenses.json";

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);

    LinearLayout list = new LinearLayout(this);
    list.setOrientation(LinearLayout.VERTICAL);
    list.setPadding(UiViews.dp(this, 16), UiViews.dp(this, 8), UiViews.dp(this, 16), UiViews.dp(this, 24));

    List<Component> components = loadComponents();
    if (components.isEmpty()) {
      AppCompatTextView empty = UiViews.text(this, getString(R.string.third_party_empty), 13, Theme.TEXT_DIM);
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
    // 根背景取标题栏色：edge-to-edge 下状态栏区域由根背景绘制，与标题栏同色
    root.setBackgroundColor(Theme.SURFACE);
    root.addView(
        toolbar,
        new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
    setContentView(root);
    setSupportActionBar(toolbar);
    setTitle(R.string.title_licenses);
    getSupportActionBar().setDisplayHomeAsUpEnabled(true);
    EdgeToEdge.padForSystemBars(root);
  }

  @Override
  public boolean onSupportNavigateUp() {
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
      Toast.makeText(this, getString(R.string.third_party_load_failed, error.getMessage()), Toast.LENGTH_LONG).show();
    }
    return out;
  }

  /** 跳转单个组件的许可详情页：许可 + 版本 + 主页 + 完整协议全文（若有）。 */
  private void showLicenseDetail(Component c) {
    StringBuilder body = new StringBuilder();
    body.append(getString(R.string.third_party_license_label)).append(c.license);
    if (c.version != null) body.append(getString(R.string.third_party_version_line)).append(c.version);
    if (c.homepage != null) body.append(getString(R.string.third_party_homepage_line)).append(c.homepage);
    body.append('\n');

    if (c.licenseFile != null) {
      body.append(getString(R.string.third_party_fulltext_header));
      try (BufferedReader reader = new BufferedReader(
          new InputStreamReader(getAssets().open(c.licenseFile)))) {
        String line;
        while ((line = reader.readLine()) != null) body.append(line).append('\n');
      } catch (Exception error) {
        body.append(getString(R.string.third_party_read_failed, error.getMessage()));
      }
    } else if (c.license.startsWith("UNKNOWN")) {
      body.append(getString(R.string.third_party_unknown_license));
    } else if (c.homepage != null) {
      body.append(getString(R.string.third_party_see_homepage));
    }

    startActivity(LicenseDetailActivity.intent(this, c.name, body.toString()));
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
