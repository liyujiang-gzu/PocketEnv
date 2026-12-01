package dev.ubox.pocketenv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.appcompat.widget.AppCompatTextView;
import com.google.android.material.tabs.TabLayout;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.Map;

/** 设置页 Git 条目「配置」入口与 EXTRA_TAB 定位。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class SettingsGitConfigTest {
  private final Context context = RuntimeEnvironment.getApplication();

  private SettingsActivity launch(int tab) {
    Intent intent = new Intent(context, SettingsActivity.class);
    intent.putExtra(SettingsActivity.EXTRA_TAB, tab);
    // 不进入 resume：Robolectric 无法解析真实 StorageVolume，onResume 会抛异常
    return Robolectric.buildActivity(SettingsActivity.class, intent).create().start().get();
  }

  private static View findText(View root, String text) {
    if (root instanceof TextView && text.contentEquals(((TextView) root).getText())) return root;
    if (root instanceof ViewGroup) {
      ViewGroup group = (ViewGroup) root;
      for (int i = 0; i < group.getChildCount(); i++) {
        View found = findText(group.getChildAt(i), text);
        if (found != null) return found;
      }
    }
    return null;
  }

  private static TabLayout findTabs(View root) {
    if (root instanceof TabLayout) return (TabLayout) root;
    if (root instanceof ViewGroup) {
      ViewGroup group = (ViewGroup) root;
      for (int i = 0; i < group.getChildCount(); i++) {
        TabLayout found = findTabs(group.getChildAt(i));
        if (found != null) return found;
      }
    }
    return null;
  }

  @Test public void git已装时显示配置入口() {
    SettingsActivity activity = launch(0);
    activity.applyStatus(Map.of("git", true), "", "", "", "", 0);
    AppCompatTextView link = (AppCompatTextView) findText(
        activity.findViewById(android.R.id.content), context.getString(R.string.settings_git_config));
    assertNotNull(link);
    assertEquals(View.VISIBLE, link.getVisibility());
  }

  @Test public void git未装时隐藏配置入口() {
    SettingsActivity activity = launch(0);
    activity.applyStatus(Map.of("git", false), "", "", "", "", 0);
    AppCompatTextView link = (AppCompatTextView) findText(
        activity.findViewById(android.R.id.content), context.getString(R.string.settings_git_config));
    assertNotNull(link);
    assertEquals(View.GONE, link.getVisibility());
  }

  @Test public void EXTRA_TAB定位到环境分区() {
    SettingsActivity activity = launch(1);
    TabLayout tabs = findTabs(activity.findViewById(android.R.id.content));
    assertNotNull(tabs);
    assertEquals(1, tabs.getSelectedTabPosition());
  }
}
