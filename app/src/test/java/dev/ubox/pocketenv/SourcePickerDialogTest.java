package dev.ubox.pocketenv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Dialog;
import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.RadioGroup;

import androidx.appcompat.app.AlertDialog;

import dev.ubox.pocketenv.runtime.RootfsDownloader;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowToast;

/** 首次安装下载源弹窗：内置源单选 + 自定义地址按需展开 + 取消退出。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class SourcePickerDialogTest {
  private final Context context = RuntimeEnvironment.getApplication();

  /** 未安装 rootfs 时启动项目页，返回自动弹出的下载源选择框。 */
  private AlertDialog showPicker() {
    Robolectric.buildActivity(ProjectActivity.class).setup();
    Dialog latest = ShadowDialog.getLatestDialog();
    assertNotNull(latest);
    assertTrue(latest instanceof AlertDialog);
    return (AlertDialog) latest;
  }

  private static RadioGroup radioGroup(AlertDialog dialog) {
    RadioGroup group = find(dialog.getWindow().getDecorView(), RadioGroup.class);
    assertNotNull(group);
    return group;
  }

  private static <T extends View> T find(View root, Class<T> type) {
    if (type.isInstance(root)) return type.cast(root);
    if (root instanceof ViewGroup) {
      ViewGroup parent = (ViewGroup) root;
      for (int i = 0; i < parent.getChildCount(); i++) {
        T found = find(parent.getChildAt(i), type);
        if (found != null) return found;
      }
    }
    return null;
  }

  @Test public void 内置源之后多一个自定义选项() {
    RadioGroup group = radioGroup(showPicker());
    assertEquals(RootfsDownloader.SOURCES.length + 1, group.getChildCount());
    RadioButton custom = (RadioButton) group.getChildAt(group.getChildCount() - 1);
    assertEquals(context.getString(R.string.project_mirror_custom), custom.getText().toString());
    assertTrue(((RadioButton) group.getChildAt(0)).isChecked());
  }

  @Test public void 自定义输入框仅在选中自定义时显示() {
    AlertDialog dialog = showPicker();
    RadioGroup group = radioGroup(dialog);
    EditText input = find(dialog.getWindow().getDecorView(), EditText.class);
    assertNotNull(input);
    View customPanel = (View) input.getParent();

    assertEquals(View.GONE, customPanel.getVisibility());

    ((RadioButton) group.getChildAt(group.getChildCount() - 1)).setChecked(true);
    assertEquals(View.VISIBLE, customPanel.getVisibility());
    // 单选互斥：选中自定义后内置源自动取消
    assertFalse(((RadioButton) group.getChildAt(0)).isChecked());

    ((RadioButton) group.getChildAt(0)).setChecked(true);
    assertEquals(View.GONE, customPanel.getVisibility());
    assertFalse(((RadioButton) group.getChildAt(group.getChildCount() - 1)).isChecked());
  }

  @Test public void 弹窗带取消按钮() {
    AlertDialog dialog = showPicker();
    assertNotNull(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
    assertEquals(context.getString(R.string.dialog_cancel),
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).getText().toString());
  }

  @Test public void 自定义地址为空时不关闭弹窗并提示() {
    AlertDialog dialog = showPicker();
    RadioGroup group = radioGroup(dialog);
    ((RadioButton) group.getChildAt(group.getChildCount() - 1)).setChecked(true);

    dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();

    assertTrue(dialog.isShowing());
    assertEquals(context.getString(R.string.project_mirror_custom_required),
        ShadowToast.getTextOfLatestToast());
  }
}
