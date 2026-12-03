package dev.ubox.pocketenv;

import androidx.appcompat.app.AppCompatActivity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import dev.ubox.pocketenv.ui.EdgeToEdgeKt;
import dev.ubox.pocketenv.ui.compose.license.LicenseComposeHostKt;
import dev.ubox.pocketenv.ui.compose.license.LicenseDetailCallbacks;

/**
 * 许可详情页（通用）：APP 自身许可与第三方组件许可共用。
 *
 * <p>调用方通过 {@link #putExtras(Intent, String, String)} 传入标题与正文，本页只负责
 * 用 Compose 渲染成可滚动、可复制的页面，不关心正文从哪来（随包 asset、licenses.json
 * 关联的许可文件等）。
 */
public class LicenseDetailActivity extends AppCompatActivity implements LicenseDetailCallbacks {
  /** 正文标题（页面标题 + 工具栏标题）。 */
  public static final String EXTRA_TITLE = "title";
  /** 正文内容（许可全文 / 元数据 + 全文）。 */
  public static final String EXTRA_BODY = "body";

  /** 组装跳转详情页的 Intent，标题为空时回退到应用名。 */
  public static Intent intent(Context context, String title, String body) {
    return new Intent(context, LicenseDetailActivity.class)
        .putExtra(EXTRA_TITLE, title)
        .putExtra(EXTRA_BODY, body);
  }

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    EdgeToEdgeKt.enablePocketEdgeToEdge(this);
    super.onCreate(savedInstanceState);

    Intent intent = getIntent();
    String title = intent.getStringExtra(EXTRA_TITLE);
    String body = intent.getStringExtra(EXTRA_BODY);
    if (title == null || title.isEmpty()) title = getString(R.string.app_name);
    LicenseComposeHostKt.showLicenseDetailCompose(
        this, title, body != null ? body : "", this);
  }

  @Override
  public void onBack() {
    finish();
  }

  @Override
  public boolean onSupportNavigateUp() {
    finish();
    return true;
  }
}
