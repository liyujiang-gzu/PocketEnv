package dev.ubox.pocketenv.model;

import static org.junit.Assert.assertEquals;

import android.content.Context;
import dev.ubox.pocketenv.R;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** MirrorOption 的展示与匹配逻辑（label/dialogLabel/describe/describeByPrefix）。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class MirrorOptionTest {

  private final Context context = RuntimeEnvironment.getApplication();
  private final MirrorOption tuna =
      new MirrorOption("tuna", R.string.mirror_tuna, "mirrors.tuna.tsinghua.edu.cn",
          "https://mirrors.tuna.tsinghua.edu.cn", "mirror");
  private final MirrorOption[] options = {tuna};

  @Test public void 标签取本地化文案() {
    assertEquals(context.getString(R.string.mirror_tuna), tuna.label(context));
  }

  @Test public void 弹窗条目为名称换行域名() {
    assertEquals(context.getString(R.string.mirror_tuna) + "\n" + tuna.detail,
        tuna.dialogLabel(context));
  }

  @Test public void describe按包含匹配域名型源() {
    assertEquals(context.getString(R.string.mirror_tuna) + " · " + tuna.detail,
        MirrorOption.describe(context, options, "https://mirrors.tuna.tsinghua.edu.cn/ubuntu"));
  }

  @Test public void describe空值回退未知文案() {
    assertEquals(context.getString(R.string.mirror_unknown),
        MirrorOption.describe(context, options, ""));
  }

  @Test public void describe未匹配返回原值() {
    assertEquals("https://example.com/x",
        MirrorOption.describe(context, options, "https://example.com/x"));
  }

  @Test public void describeByPrefix按前缀匹配URL型源() {
    assertEquals(context.getString(R.string.mirror_tuna) + " · " + tuna.detail,
        MirrorOption.describeByPrefix(context, options,
            "https://mirrors.tuna.tsinghua.edu.cn", 0));
  }

  @Test public void describeByPrefix空值回退fallback() {
    assertEquals(context.getString(R.string.mirror_unknown),
        MirrorOption.describeByPrefix(context, options, "", R.string.mirror_unknown));
  }

  @Test public void describeByPrefix未匹配返回原值() {
    assertEquals("https://example.com",
        MirrorOption.describeByPrefix(context, options, "https://example.com", 0));
  }
}