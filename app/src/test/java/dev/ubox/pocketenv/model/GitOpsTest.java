package dev.ubox.pocketenv.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

/** GitOps 纯逻辑单测：porcelain 解析、提交/配置命令拼装。 */
public class GitOpsTest {

  @Test
  public void changedFiles_modifiedAddedUntracked() {
    String porcelain = " M src/App.vue\nA  new.ts\n?? README.md\n";
    assertEquals(List.of("src/App.vue", "new.ts", "README.md"), GitOps.changedFiles(porcelain));
  }

  @Test
  public void changedFiles_renameTakesNewPath() {
    assertEquals(List.of("new name.ts"), GitOps.changedFiles("R  old.ts -> new name.ts\n"));
  }

  @Test
  public void changedFiles_quotedPathUnquoted() {
    assertEquals(List.of("a b.txt"), GitOps.changedFiles(" M \"a b.txt\"\n"));
  }

  @Test
  public void changedFiles_empty() {
    assertTrue(GitOps.changedFiles("").isEmpty());
    assertTrue(GitOps.changedFiles(null).isEmpty());
  }

  @Test
  public void commitScript_addsOnlyGivenFilesNotAddAll() {
    String script = GitOps.commitScript("/root/work/web", List.of("a.txt", "b c.txt"), "fix: x");
    assertEquals("cd '/root/work/web' && git add -- 'a.txt' 'b c.txt' && git commit -m 'fix: x'", script);
    assertTrue(!script.contains("git add -A"));
    assertTrue(!script.contains("git add ."));
  }

  @Test
  public void statusScript_quotesDirAndKeepsNonAsciiPaths() {
    assertEquals("cd '/root/work/web' && git -c core.quotepath=false status --porcelain",
        GitOps.statusScript("/root/work/web"));
  }

  @Test
  public void configWrite_skipsBlank() {
    assertEquals("git config --global user.name 'Ada'",
        GitOps.configWriteScript("Ada", ""));
    assertEquals("git config --global user.name 'Ada' && git config --global user.email 'a@b.c'",
        GitOps.configWriteScript("Ada", "a@b.c"));
  }

  @Test
  public void configRead_usesPrefixedLines() {
    assertEquals("echo \"name=$(git config --global user.name)\"; "
        + "echo \"email=$(git config --global user.email)\"", GitOps.configReadScript());
  }

  @Test
  public void configValue_extractsByNamePrefix() {
    String output = "name=Ada\nemail=a@b.c\n";
    assertEquals("Ada", GitOps.configValue(output, "name"));
    assertEquals("a@b.c", GitOps.configValue(output, "email"));
    assertEquals("", GitOps.configValue(output, "missing"));
    assertEquals("", GitOps.configValue(null, "name"));
  }
}
