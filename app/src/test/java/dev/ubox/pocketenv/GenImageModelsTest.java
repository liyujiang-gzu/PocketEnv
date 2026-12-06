package dev.ubox.pocketenv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import dev.ubox.pocketenv.model.GenImageModels;

import org.junit.Test;

import java.util.List;

/** Gen Image 模型列表脚本生成与输出解析。 */
public class GenImageModelsTest {
  @Test public void 脚本请求模型列表并转义凭据() {
    String script = GenImageModels.listScript(" https://x/ ", "a'b$c`d");
    assertTrue(script.contains("export GEN_IMAGE_BASE_URL='https://x/'"));
    assertTrue(script.contains("export GEN_IMAGE_API_KEY='a'\\''b$c`d'"));
    assertTrue(script.contains("/v1/models"));
    assertTrue(script.contains("Authorization"));
    assertFalse(script.contains("GEN_IMAGE_MODEL="));
  }

  @Test public void 解析输出去空白去重保序() {
    assertEquals(List.of("m1", "m2", "m3"),
        GenImageModels.parse(" m1 \n\nm2\r\nm1\n m3 \n"));
  }

  @Test public void 空输出返回空列表() {
    assertTrue(GenImageModels.parse(null).isEmpty());
    assertTrue(GenImageModels.parse(" \n\t").isEmpty());
  }
}
