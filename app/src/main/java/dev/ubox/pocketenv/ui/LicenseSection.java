package dev.ubox.pocketenv.ui;

import dev.ubox.pocketenv.R;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

import dev.ubox.pocketenv.ui.compose.license.LicenseComponent;
import dev.ubox.pocketenv.ui.compose.license.ThirdPartyUiState;

/**
 * 许可数据与正文组装：第三方组件清单、组件详情正文、APP 自身许可正文。
 *
 * <p>设置页的许可相关页面由 Navigation 3 在
 * {@link dev.ubox.pocketenv.activity.SettingsActivity} 内承载，路由 key 只带
 * 组件名，长正文在此按需组装并从 assets 读取，避免把许可全文塞进 saved state。
 */
public final class LicenseSection {
  private static final String MANIFEST_ASSET = "licenses/licenses.json";
  /** APP 自身许可全文随包 asset（由仓库根 LICENSE 拷贝，单测校验一致性）。 */
  private static final String APP_LICENSE_ASSET = "licenses/MulanPSL-2.0.txt";

  private final Context context;
  private final ThirdPartyUiState ui = new ThirdPartyUiState();
  private boolean loaded;

  public LicenseSection(Context context) {
    this.context = context;
  }

  /** 组件清单；首次访问时从 assets 加载，解析失败由列表空态展示。 */
  public ThirdPartyUiState state() {
    if (!loaded) {
      loaded = true;
      loadComponents();
    }
    return ui;
  }

  /** APP 自身许可页标题。 */
  public String appLicenseTitle() {
    return context.getString(R.string.title_app_license);
  }

  /** APP 自身许可正文：随包的 MulanPSL-2.0 全文。 */
  public String appLicenseBody() {
    return readAssetOr(APP_LICENSE_ASSET, R.string.settings_app_license_load_failed);
  }

  /** 组件详情正文：许可 + 版本 + 主页 + 完整协议全文（若有）。 */
  public String componentBody(String name) {
    state();
    LicenseComponent component = find(name);
    if (component == null) return context.getString(R.string.third_party_unknown_license);
    StringBuilder body = new StringBuilder();
    body.append(context.getString(R.string.third_party_license_label)).append(component.getLicense());
    if (component.getVersion() != null) {
      body.append(context.getString(R.string.third_party_version_line)).append(component.getVersion());
    }
    if (component.getHomepage() != null) {
      body.append(context.getString(R.string.third_party_homepage_line)).append(component.getHomepage());
    }
    body.append('\n');

    if (component.getLicenseFile() != null) {
      body.append(context.getString(R.string.third_party_fulltext_header));
      body.append(readAssetOr(component.getLicenseFile(), R.string.third_party_read_failed));
    } else if (component.getLicense().startsWith("UNKNOWN")) {
      body.append(context.getString(R.string.third_party_unknown_license));
    } else if (component.getHomepage() != null) {
      body.append(context.getString(R.string.third_party_see_homepage));
    }
    return body.toString();
  }

  /** 从 assets 读取组件清单；解析失败时记录错误，由列表空态展示。 */
  private void loadComponents() {
    List<LicenseComponent> out = new ArrayList<>();
    try {
      JSONArray array = new JSONArray(readAsset(MANIFEST_ASSET));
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
      ui.setLoadError(context.getString(R.string.third_party_load_failed, error.getMessage()));
    }
    ui.setComponents(out);
  }

  private LicenseComponent find(String name) {
    for (LicenseComponent component : ui.getComponents()) {
      if (component.getName().equals(name)) return component;
    }
    return null;
  }

  /** 读取 asset 全文；失败时返回带错误信息的提示文本。 */
  private String readAssetOr(String path, int errorRes) {
    try {
      return readAsset(path);
    } catch (Exception error) {
      return context.getString(errorRes, error.getMessage());
    }
  }

  /** 读取 asset 全文，IO 异常交由调用方分类处理。 */
  private String readAsset(String path) throws java.io.IOException {
    StringBuilder text = new StringBuilder();
    try (BufferedReader reader = new BufferedReader(
        new InputStreamReader(context.getAssets().open(path)))) {
      String line;
      while ((line = reader.readLine()) != null) text.append(line).append('\n');
    }
    return text.toString();
  }
}
