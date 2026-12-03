package dev.ubox.pocketenv;

import androidx.appcompat.app.AppCompatActivity;
import android.os.Bundle;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

import dev.ubox.pocketenv.ui.EdgeToEdgeKt;
import dev.ubox.pocketenv.ui.compose.license.LicenseComponent;
import dev.ubox.pocketenv.ui.compose.license.LicenseComposeHostKt;
import dev.ubox.pocketenv.ui.compose.license.LicenseListCallbacks;
import dev.ubox.pocketenv.ui.compose.license.ThirdPartyUiState;

/**
 * 第三方开源许可列表，点击条目跳转详情页查看许可全文。
 *
 * <p>组件清单来自 {@code assets/licenses/licenses.json}，由 Gradle 任务
 * {@code generateLicenseReport} 自动枚举打包进 APK 的依赖（含传递依赖）+ 原生库生成，
 * 不再硬编码，避免随依赖变化漂移。许可标 UNKNOWN 的条目会在详情里提示待人工核实。
 *
 * <p>详情页 {@link LicenseDetailActivity} 与 APP 自身许可详情共用，本类只负责组装正文。
 */
public class ThirdPartyActivity extends AppCompatActivity implements LicenseListCallbacks {
  private static final String MANIFEST_ASSET = "licenses/licenses.json";

  final ThirdPartyUiState ui = new ThirdPartyUiState();

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    EdgeToEdgeKt.enablePocketEdgeToEdge(this);
    super.onCreate(savedInstanceState);
    loadComponents();
    LicenseComposeHostKt.showThirdPartyCompose(this, ui, this);
  }

  @Override
  public void onBack() {
    finish();
  }

  @Override
  public void onComponentClick(LicenseComponent component) {
    showLicenseDetail(component);
  }

  @Override
  public boolean onSupportNavigateUp() {
    finish();
    return true;
  }

  /** 从 assets 读取组件清单；解析失败时记录错误，由列表空态展示。 */
  private void loadComponents() {
    List<LicenseComponent> out = new ArrayList<>();
    try (BufferedReader reader = new BufferedReader(
        new InputStreamReader(getAssets().open(MANIFEST_ASSET)))) {
      StringBuilder json = new StringBuilder();
      String line;
      while ((line = reader.readLine()) != null) json.append(line).append('\n');
      JSONArray array = new JSONArray(json.toString());
      for (int i = 0; i < array.length(); i++) {
        JSONObject o = array.getJSONObject(i);
        String name = o.optString("name", "");
        if (name.isEmpty()) continue;
        out.add(new LicenseComponent(
            name,
            o.isNull("version") ? null : o.optString("version", null),
            o.optString("license", "UNKNOWN"),
            o.isNull("homepage") ? null : o.optString("homepage", null),
            o.isNull("licenseFile") ? null : o.optString("licenseFile", null)));
      }
    } catch (Exception error) {
      ui.setLoadError(getString(R.string.third_party_load_failed, error.getMessage()));
    }
    ui.setComponents(out);
  }

  /** 跳转单个组件的许可详情页：许可 + 版本 + 主页 + 完整协议全文（若有）。 */
  private void showLicenseDetail(LicenseComponent c) {
    StringBuilder body = new StringBuilder();
    body.append(getString(R.string.third_party_license_label)).append(c.getLicense());
    if (c.getVersion() != null) body.append(getString(R.string.third_party_version_line)).append(c.getVersion());
    if (c.getHomepage() != null) body.append(getString(R.string.third_party_homepage_line)).append(c.getHomepage());
    body.append('\n');

    if (c.getLicenseFile() != null) {
      body.append(getString(R.string.third_party_fulltext_header));
      try (BufferedReader reader = new BufferedReader(
          new InputStreamReader(getAssets().open(c.getLicenseFile())))) {
        String line;
        while ((line = reader.readLine()) != null) body.append(line).append('\n');
      } catch (Exception error) {
        body.append(getString(R.string.third_party_read_failed, error.getMessage()));
      }
    } else if (c.getLicense().startsWith("UNKNOWN")) {
      body.append(getString(R.string.third_party_unknown_license));
    } else if (c.getHomepage() != null) {
      body.append(getString(R.string.third_party_see_homepage));
    }

    startActivity(LicenseDetailActivity.intent(this, c.getName(), body.toString()));
  }
}
