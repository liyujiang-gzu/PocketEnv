package dev.ubox.pocketenv;

import static org.junit.Assert.assertEquals;
import dev.ubox.pocketenv.activity.ProjectActivity;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.IOException;

import dev.ubox.pocketenv.ui.ConsentSection;
import dev.ubox.pocketenv.ui.compose.components.DialogState;
import dev.ubox.pocketenv.ui.compose.project.InstallPhase;

/** 首次安装流程：源选择 → 备份提醒 → 开始安装；失败可重试。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class InstallFlowTest {
  private final Context context = RuntimeEnvironment.getApplication();

  /** 捕获安装参数，避免单测真的联网下载。 */
  public static class RecordingProjectActivity extends ProjectActivity {
    int installedSource = -1;
    String installedUrl;
    String installedSha256;

    @Override
    public void install(int sourceIndex, String customUrl, String customSha256) {
      installedSource = sourceIndex;
      installedUrl = customUrl;
      installedSha256 = customSha256;
    }
  }

  @Before public void cleanRootfs() {
    deleteRecursively(new File(context.getFilesDir(), "ubox/rootfs"));
    // 首次启动同意弹窗与安装流程独立：本测试专注安装流程，预先同意隐私弹窗
    ConsentSection.setConsentGranted(context, true);
  }

  private static void deleteRecursively(File file) {
    File[] children = file.listFiles();
    if (children != null) for (File child : children) deleteRecursively(child);
    file.delete();
  }

  @Test public void 未安装时进入选源阶段() {
    RecordingProjectActivity activity =
        Robolectric.buildActivity(RecordingProjectActivity.class).setup().get();
    assertEquals(InstallPhase.SOURCE, activity.installUi.getPhase());
    assertNull(activity.installUi.getDialog());
  }

  @Test public void 无旧数据时直接开始安装() {
    RecordingProjectActivity activity =
        Robolectric.buildActivity(RecordingProjectActivity.class).setup().get();
    activity.onStartInstall(0, "", "");
    assertEquals(0, activity.installedSource);
    assertEquals("", activity.installedUrl);
    assertNull(activity.installUi.getDialog());
  }

  @Test public void 有旧数据时先提示备份_确认后安装() throws IOException {
    File legacy = new File(context.getFilesDir(), "ubox/rootfs");
    assertTrue(legacy.mkdirs() || legacy.isDirectory());
    RecordingProjectActivity activity =
        Robolectric.buildActivity(RecordingProjectActivity.class).setup().get();

    activity.onStartInstall(1, "", "");
    assertEquals(InstallPhase.BACKUP, activity.installUi.getPhase());
    DialogState.Confirm dialog = (DialogState.Confirm) activity.installUi.getDialog();
    assertNotNull(dialog);
    assertEquals(context.getString(R.string.project_backup_first_title), dialog.getTitle());

    dialog.getOnConfirm().run();
    assertEquals(1, activity.installedSource);
    assertNull(activity.installUi.getDialog());
  }

  @Test public void 备份提醒取消会结束页面() throws IOException {
    File legacy = new File(context.getFilesDir(), "ubox/rootfs");
    assertTrue(legacy.mkdirs() || legacy.isDirectory());
    RecordingProjectActivity activity =
        Robolectric.buildActivity(RecordingProjectActivity.class).setup().get();

    activity.onStartInstall(0, "", "");
    DialogState.Confirm dialog = (DialogState.Confirm) activity.installUi.getDialog();
    dialog.getOnDismiss().run();
    assertTrue(activity.isFinishing());
  }

  @Test public void 失败后重试回到选源阶段() {
    RecordingProjectActivity activity =
        Robolectric.buildActivity(RecordingProjectActivity.class).setup().get();
    activity.installUi.setPhase(InstallPhase.FAILED);
    activity.onRetryInstall();
    assertEquals(InstallPhase.SOURCE, activity.installUi.getPhase());
  }

  @Test public void 工具阶段失败后重试回到工具确认() {
    RecordingProjectActivity activity =
        Robolectric.buildActivity(RecordingProjectActivity.class).setup().get();
    activity.installUi.setFailedFrom(InstallPhase.TOOLS);
    activity.installUi.setPhase(InstallPhase.FAILED);
    activity.onRetryInstall();
    assertEquals(InstallPhase.TOOLS, activity.installUi.getPhase());
  }

  @Test public void rootfs已装且初始化未完成时进入权限步骤() throws IOException {
    File rootfs = new File(context.getFilesDir(), "ubox/rootfs");
    assertTrue(rootfs.mkdirs() || rootfs.isDirectory());
    new File(rootfs, ".ubox-installed").createNewFile();
    File bin = new File(rootfs, "bin");
    assertTrue(bin.mkdirs() || bin.isDirectory());
    new File(bin, "bash").createNewFile();
    new File(rootfs, ".ubox-setup-pending").createNewFile();

    RecordingProjectActivity activity =
        Robolectric.buildActivity(RecordingProjectActivity.class).setup().get();
    assertEquals(InstallPhase.PERMISSIONS, activity.installUi.getPhase());
  }

  @Test public void 权限步骤继续后进入APT源() {
    RecordingProjectActivity activity =
        Robolectric.buildActivity(RecordingProjectActivity.class).setup().get();
    activity.installUi.setPhase(InstallPhase.PERMISSIONS);
    activity.onContinuePermissions();
    assertEquals(InstallPhase.APT_SOURCE, activity.installUi.getPhase());
  }

  @Test public void OpenCode阶段失败后重试回到OpenCode引导() {
    RecordingProjectActivity activity =
        Robolectric.buildActivity(RecordingProjectActivity.class).setup().get();
    activity.installUi.setFailedFrom(InstallPhase.OPENCODE);
    activity.installUi.setPhase(InstallPhase.FAILED);
    activity.onRetryInstall();
    assertEquals(InstallPhase.OPENCODE, activity.installUi.getPhase());
  }

  @Test public void 选中APT源后进入工具确认() {
    RecordingProjectActivity activity =
        Robolectric.buildActivity(RecordingProjectActivity.class).setup().get();
    activity.installUi.setPhase(InstallPhase.APT_SOURCE);
    activity.onAptSourceSelected("ustc");
    assertEquals("ustc", activity.installUi.getAptMirror());
    assertEquals(InstallPhase.TOOLS, activity.installUi.getPhase());
  }
}
