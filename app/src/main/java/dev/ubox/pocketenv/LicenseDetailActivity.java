package dev.ubox.pocketenv;

import dev.ubox.pocketenv.ui.EdgeToEdge;
import dev.ubox.pocketenv.ui.Theme;
import dev.ubox.pocketenv.ui.UiViews;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.AppCompatTextView;
import androidx.appcompat.widget.Toolbar;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.ScrollView;

/**
 * 许可详情页（通用）：APP 自身许可与第三方组件许可共用。
 *
 * <p>调用方通过 {@link #putExtras(Intent, String, String)} 传入标题与正文，本页只负责
 * 渲染成可滚动、可复制的页面，不关心正文从哪来（随包 asset、licenses.json 关联的
 * 许可文件等）。正文较长时放进 ScrollView，字体等视觉规范与其它设置子页一致。
 */
public class LicenseDetailActivity extends AppCompatActivity {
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
    super.onCreate(savedInstanceState);

    Intent intent = getIntent();
    String title = intent.getStringExtra(EXTRA_TITLE);
    String body = intent.getStringExtra(EXTRA_BODY);

    AppCompatTextView view = UiViews.text(this, body != null ? body : "", 13, 0xFFDDDDDD);
    view.setTextIsSelectable(true);
    view.setPadding(
        UiViews.dp(this, 16), UiViews.dp(this, 8), UiViews.dp(this, 16), UiViews.dp(this, 24));

    ScrollView scroll = new ScrollView(this);
    scroll.setBackgroundColor(Theme.BACKGROUND);
    scroll.addView(view);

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
    setTitle(title != null && !title.isEmpty() ? title : getString(R.string.app_name));
    getSupportActionBar().setDisplayHomeAsUpEnabled(true);
    EdgeToEdge.padForSystemBars(root);
  }

  @Override
  public boolean onSupportNavigateUp() {
    finish();
    return true;
  }
}
