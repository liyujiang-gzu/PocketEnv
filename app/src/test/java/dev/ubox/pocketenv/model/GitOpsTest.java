package dev.ubox.pocketenv.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** GitOps 纯逻辑单测：porcelain -z 解析、提交/配置命令拼装。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class GitOpsTest {

  @Test
  public void changedFiles_modifiedAddedUntracked() {
    String porcelain = " M src/App.vue\0A  new.ts\0?? README.md\0";
    assertEquals(List.of("src/App.vue", "new.ts", "README.md"), GitOps.changedFiles(porcelain));
  }

  @Test
  public void changedFiles_renameTakesNewPathAndSkipsOld() {
    assertEquals(List.of("new name.ts"), GitOps.changedFiles("R  new name.ts\0old.ts\0"));
  }

  @Test
  public void changedFiles_keepsRawSpecialPath() {
    // -z 不做引号转义：含换行的路径原样返回，可直接回传给 git add
    assertEquals(List.of("line\nbreak.txt"), GitOps.changedFiles("?? line\nbreak.txt\0"));
  }

  @Test
  public void changedFiles_empty() {
    assertTrue(GitOps.changedFiles("").isEmpty());
    assertTrue(GitOps.changedFiles(null).isEmpty());
  }

  @Test
  public void commitScript_addsAndCommitsOnlyGivenFiles() {
    String script = GitOps.commitScript("/root/work/web", List.of("a.txt", "b c.txt"), "fix: x");
    assertEquals("cd '/root/work/web' && git add -- 'a.txt' 'b c.txt'"
        + " && git commit -m 'fix: x' -- 'a.txt' 'b c.txt'", script);
    assertTrue(!script.contains("git add -A"));
    assertTrue(!script.contains("git add ."));
    // 末尾再限定路径：避免把索引里未勾选的已暂存变更一并提交
    assertTrue(script.contains("git commit -m 'fix: x' -- 'a.txt' 'b c.txt'"));
  }

  @Test
  public void statusScript_usesNulSeparatedPorcelain() {
    assertEquals("cd '/root/work/web' && git status --porcelain -z",
        GitOps.statusScript("/root/work/web"));
  }

  @Test
  public void logScript_usesSingleLinePrettyAndToleratesEmptyRepo() {
    assertEquals("cd '/root/work/web' && git log -n 30"
        + " --pretty=format:'%s %ad %an' --date=short 2>/dev/null || true",
        GitOps.logScript("/root/work/web"));
  }

  @Test
  public void configWrite_skipsBlank() {
    assertEquals("git config --global user.name 'Ada'",
        GitOps.configWriteScript("Ada", "", ""));
    assertEquals("git config --global user.name 'Ada' && git config --global user.email 'a@b.c'",
        GitOps.configWriteScript("Ada", "a@b.c", ""));
    assertEquals("git config --global user.name 'Ada' && git config --global user.email 'a@b.c'"
        + " && git config --global init.defaultBranch 'main'",
        GitOps.configWriteScript("Ada", "a@b.c", "main"));
  }

  @Test
  public void configRead_usesPrefixedLines() {
    assertEquals("echo \"name=$(git config --global user.name)\"; "
        + "echo \"email=$(git config --global user.email)\"; "
        + "echo \"branch=$(git config --global init.defaultBranch)\"", GitOps.configReadScript());
  }

  @Test
  public void configValue_extractsByNamePrefix() {
    String output = "name=Ada\nemail=a@b.c\nbranch=main\n";
    assertEquals("Ada", GitOps.configValue(output, "name"));
    assertEquals("a@b.c", GitOps.configValue(output, "email"));
    assertEquals("main", GitOps.configValue(output, "branch"));
    assertEquals("", GitOps.configValue(output, "missing"));
    assertEquals("", GitOps.configValue(null, "name"));
  }
}
