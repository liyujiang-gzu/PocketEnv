package dev.ubox.pocketenv.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Templates 纯逻辑单测：名称校验、创建脚本、package.json 改名。 */
public class TemplatesTest {

  @Test
  public void validNames() {
    assertTrue(Templates.isValidName("web"));
    assertTrue(Templates.isValidName("my-app_2"));
    assertTrue(Templates.isValidName("v1.0"));
  }

  @Test
  public void invalidNames() {
    assertFalse(Templates.isValidName(null));
    assertFalse(Templates.isValidName(""));
    assertFalse(Templates.isValidName(".."));
    assertFalse(Templates.isValidName(".hidden"));
    assertFalse(Templates.isValidName("a/b"));
    assertFalse(Templates.isValidName("a b"));
    assertFalse(Templates.isValidName("-x"));
  }

  @Test
  public void createScript_refusesExistingTargetThenCopiesStagingAndGitInit() {
    String script = Templates.createScript("/root/work", "web", "/root/.pocketenv-new/t1");
    assertTrue(script.contains("-e '/root/work/web'"));
    assertTrue(script.contains("目标目录已存在"));
    assertTrue(script.contains("cp -a '/root/.pocketenv-new/t1/.' '/root/work/web/'"));
    assertTrue(script.contains("rm -rf '/root/.pocketenv-new/t1'"));
    assertTrue(script.contains("cd '/root/work/web' && git init"));
  }

  @Test
  public void packageJsonNameRewritten() {
    String json = "{\n  \"name\": \"hello-vue3\",\n  \"version\": \"0.0.0\"\n}";
    assertEquals("{\n  \"name\": \"web\",\n  \"version\": \"0.0.0\"\n}",
        Templates.packageJsonWithName(json, "web"));
  }
}
