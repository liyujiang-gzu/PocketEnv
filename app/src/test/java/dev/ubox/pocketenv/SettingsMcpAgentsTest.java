package dev.ubox.pocketenv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;

import dev.ubox.pocketenv.activity.SettingsActivity;
import dev.ubox.pocketenv.ui.compose.components.DialogState;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** MCP 连接器配置时的智能体多选：只列已安装、默认全选、记住上次勾选。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class SettingsMcpAgentsTest {
  private final Context context = RuntimeEnvironment.getApplication();

  private SettingsActivity launch() {
    Intent intent = new Intent(context, SettingsActivity.class);
    // 不进入 resume：Robolectric 无法解析真实 StorageVolume，onResume 会抛异常
    return Robolectric.buildActivity(SettingsActivity.class, intent).create().start().get();
  }

  private static DialogState.MultiSelect dialog(SettingsActivity activity) {
    return (DialogState.MultiSelect) activity.ui.getDialog();
  }

  private static List<String> ids(DialogState.MultiSelect dialog) {
    return dialog.getOptions().stream().map(DialogState.Choice::getId).collect(Collectors.toList());
  }

  @Test public void 配置连接器只列出已安装智能体且默认全选() {
    SettingsActivity activity = launch();
    activity.applyStatus(
        Map.of("forma-3d", true, "claude", true, "kilo", true), "", "", "", "", 0);
    activity.onConfigureTool("forma-3d");

    DialogState.MultiSelect dialog = dialog(activity);
    assertEquals(List.of("claude", "kilo"), ids(dialog));
    assertEquals(Set.of(0, 1), dialog.getInitialSelected());
  }

  @Test public void 配置连接器沿用上次勾选() {
    context.getSharedPreferences("ubox", Context.MODE_PRIVATE).edit()
        .putStringSet("mcp_agents_forma-3d", Set.of("kilo")).apply();
    SettingsActivity activity = launch();
    activity.applyStatus(Map.of("forma-3d", true, "claude", true, "kilo", true),
        "", "", "", "", 0);
    activity.onConfigureTool("forma-3d");

    assertEquals(List.of("claude", "kilo"), ids(dialog(activity)));
    assertEquals(Set.of(1), dialog(activity).getInitialSelected());
  }

  @Test public void 确认后保存勾选结果() {
    SettingsActivity activity = launch();
    activity.saveMcpAgents("forma-3d", List.of("kilo"));
    assertEquals(Set.of("kilo"), context.getSharedPreferences("ubox", Context.MODE_PRIVATE)
        .getStringSet("mcp_agents_forma-3d", null));
  }

  @Test public void 无已安装智能体时不弹选择框() {
    SettingsActivity activity = launch();
    activity.applyStatus(Map.of("forma-3d", true), "", "", "", "", 0);
    activity.onConfigureTool("forma-3d");

    assertNull(activity.ui.getDialog());
    assertTrue(activity.snacker.lastSnack().getMessage()
        .contains(context.getString(R.string.settings_mcp_no_agents)));
  }
}
