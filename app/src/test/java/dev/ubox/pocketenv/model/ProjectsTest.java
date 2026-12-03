package dev.ubox.pocketenv.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import dev.ubox.pocketenv.model.Projects.Project;
import java.util.List;
import java.util.Set;
import org.junit.Test;

/** Projects 纯逻辑的单测：项目类型识别、工作区路径解析、枚举脚本输出解析。 */
public class ProjectsTest {

  // ---------------------------------------------------------- detectType

  @Test
  public void node() {
    assertEquals("Node.js", Projects.detectType(Set.of("package.json")));
  }

  @Test
  public void python_byAnyMarker() {
    assertEquals("Python", Projects.detectType(Set.of("pyproject.toml")));
    assertEquals("Python", Projects.detectType(Set.of("requirements.txt")));
    assertEquals("Python", Projects.detectType(Set.of("setup.py")));
  }

  @Test
  public void go_gradle_maven_rust() {
    assertEquals("Go", Projects.detectType(Set.of("go.mod")));
    assertEquals("Go", Projects.detectType(Set.of("go.work")));
    assertEquals("Gradle", Projects.detectType(Set.of("build.gradle")));
    assertEquals("Gradle", Projects.detectType(Set.of("build.gradle.kts")));
    assertEquals("Maven", Projects.detectType(Set.of("pom.xml")));
    assertEquals("Rust", Projects.detectType(Set.of("Cargo.toml")));
    assertEquals("Kotlin", Projects.detectType(Set.of(".kotlin")));
  }

  @Test
  public void gitOnly() {
    assertEquals("Git 仓库", Projects.detectType(Set.of(".git")));
  }

  @Test
  public void noMarkers_isGeneric() {
    assertEquals("通用目录", Projects.detectType(Set.of()));
    assertEquals("通用目录", Projects.detectType(Set.of("random.txt")));
  }

  @Test
  public void specificBeatsGit() {
    // 既是 node 项目又是 git 仓库时，两个语言级命中都返回（Node.js 规则在前）
    assertEquals("Node.js · Git 仓库", Projects.detectType(Set.of("package.json", ".git")));
  }

  // ---------------------------------------------------------- 两级识别（框架 > 语言）

  @Test
  public void framework_priority_overLanguage() {
    // Spring Boot（框架）+ Maven（语言）+ pom.xml → 框架排语言前
    assertEquals("Spring Boot · Maven",
        Projects.detectType(Set.of("src/main/resources/application.yml", "pom.xml")));
  }

  @Test
  public void multi_hit_joins_withDot() {
    // Flutter 框架 + Dart/Flutter 语言 → 两个命中都返回
    assertEquals("Flutter · Dart / Flutter", Projects.detectType(Set.of("pubspec.yaml")));
  }

  @Test
  public void springBoot_anyOf_yamlProps() {
    assertEquals("Spring Boot", Projects.detectType(Set.of("src/main/resources/application.properties")));
    assertEquals("Spring Boot", Projects.detectType(Set.of("src/main/resources/application.yaml")));
    assertEquals("Spring Boot", Projects.detectType(Set.of("src/main/resources/application.yml")));
  }

  @Test
  public void subdirectory_marker_matches() {
    // 子目录路径标记命中框架
    assertEquals("Next.js", Projects.detectType(Set.of("next.config.mjs")));
    assertEquals("Android", Projects.detectType(Set.of("app/src/main/AndroidManifest.xml")));
    assertEquals("Tauri", Projects.detectType(Set.of("src-tauri/tauri.conf.json")));
  }

  @Test
  public void directory_marker_requiresDirFlag() {
    // .git、wp-content、wp-includes 是目录标记；同样路径存在即命中
    assertEquals("Git 仓库", Projects.detectType(Set.of(".git")));
    assertEquals("WordPress", Projects.detectType(Set.of("wp-config.php")));
    assertEquals("WordPress", Projects.detectType(Set.of("wp-content")));
    assertEquals("WordPress", Projects.detectType(Set.of("wp-includes")));
  }

  @Test
  public void multipleFrameworks_orderedByRule() {
    // Spring Boot + Spring Cloud 都命中 → 按规则顺序
    assertEquals("Spring Boot · Spring Cloud",
        Projects.detectType(Set.of("src/main/resources/bootstrap.yml",
            "src/main/resources/application.yml")));
  }

  // ---------------------------------------------------------- resolveWorkspace

  @Test
  public void resolve_defaultWhenBlank() {
    assertEquals("/root/work", Projects.resolveWorkspace(null));
    assertEquals("/root/work", Projects.resolveWorkspace(""));
    assertEquals("/root/work", Projects.resolveWorkspace("   "));
    assertEquals("/root/work", Projects.resolveWorkspace("~/work/"));
  }

  @Test
  public void resolve_tildeExpandsToRoot() {
    assertEquals("/root", Projects.resolveWorkspace("~"));
    assertEquals("/root/proj", Projects.resolveWorkspace("~/proj"));
    assertEquals("/root/proj", Projects.resolveWorkspace("~/proj/"));
    assertEquals("/root/proj", Projects.resolveWorkspace("~/proj//"));
  }

  @Test
  public void resolve_relativeFallsUnderRoot() {
    assertEquals("/root/work", Projects.resolveWorkspace("work"));
    assertEquals("/root/a/b", Projects.resolveWorkspace("a/b"));
  }

  @Test
  public void resolve_absoluteKept() {
    assertEquals("/opt/ws", Projects.resolveWorkspace("/opt/ws"));
    assertEquals("/opt/ws", Projects.resolveWorkspace("/opt/ws/"));
  }

  // ---------------------------------------------------------- listingScript

  @Test
  public void script_createsDir_andIterates() {
    String script = Projects.listingScript("/root/work");
    assertTrue("应先确保目录存在", script.contains("mkdir -p '/root/work'"));
    assertTrue("应进入工作区目录", script.contains("cd '/root/work'"));
    assertTrue("应遍历一级子目录", script.contains("for d in */"));
    assertTrue("应检查 git 目录标记", script.contains("\"${d}.git\""));
    // 文件标记应出现（package.json、go.work 为例）
    assertTrue(script.contains("package.json"));
    assertTrue(script.contains("go.work"));
    // 输出 标记|名称 行（标记段在前，目录名在后，避免目录名含 | 被截断）
    assertTrue(script.contains("echo \"$m|$n\""));
  }

  @Test
  public void script_quotesSingleQuotesInPath() {
    String script = Projects.listingScript("/root/it's");
    assertTrue(script.contains("'/root/it'\\''s'"));
  }

  @Test
  public void script_subdirectoryMarkers_withDollarD() {
    // 子目录路径标记以 ${d} 前缀拼接判断存在（花括号避免变量名吞字母）
    String script = Projects.listingScript("/root/work");
    assertTrue("子路径应拼到 ${d} 后", script.contains("\"${d}src/main/resources/application.yml\""));
    assertTrue("根级标记同样带 ${d}", script.contains("\"${d}package.json\""));
  }

  @Test
  public void script_directoryMarkers_useDashD() {
    String script = Projects.listingScript("/root/work");
    assertTrue("git 目录标记用 -d", script.contains("[ -d \"${d}.git\" ]"));
    assertTrue("wp-content 目录标记用 -d", script.contains("[ -d \"${d}wp-content\" ]"));
    assertTrue("wp-includes 目录标记用 -d", script.contains("[ -d \"${d}wp-includes\" ]"));
  }

  @Test
  public void script_caseVariant_probesLowercase() {
    // 含大写字符的文件标记（Makefile/Dockerfile/CMakeLists.txt）应同时探测小写变体
    String script = Projects.listingScript("/root/work");
    assertTrue("Makefile 应探测 makefile", script.contains("\"${d}makefile\""));
    assertTrue("Dockerfile 应探测 dockerfile", script.contains("\"${d}dockerfile\""));
  }

  @Test
  public void script_lowercaseHits_stillRecordCanonical() {
    // 小写变体命中时，标记段仍记规范路径（供 detectType 匹配）
    String script = Projects.listingScript("/root/work");
    // 规范路径 Makefile 出现；小写探测行把 Makefile 追加进 m
    assertTrue(script.contains("m=\"${m}Makefile,\""));
  }

  // ---------------------------------------------------------- parse

  @Test
  public void parse_basic() {
    String output = "package.json,|web\ngo.mod,|api\n|note\n";
    List<Project> projects = Projects.parse(output);
    assertEquals(3, projects.size());
    assertEquals(new Project("web", "Node.js"), projects.get(0));
    assertEquals(new Project("api", "Go"), projects.get(1));
    assertEquals(new Project("note", "通用目录"), projects.get(2));
  }

  @Test
  public void parse_multipleMarkers() {
    List<Project> projects = Projects.parse("pyproject.toml,.git,|app\n");
    assertEquals(1, projects.size());
    assertEquals("Python · Git 仓库", projects.get(0).type());
  }

  @Test
  public void parse_nameContainingBar() {
    // 目录名本身含 |（Linux 合法）：按第一个 | 切分，名字段取其后全部，不被截断
    List<Project> projects = Projects.parse("package.json,|a|weird|name\n");
    assertEquals(1, projects.size());
    assertEquals("a|weird|name", projects.get(0).name());
    assertEquals("Node.js", projects.get(0).type());
  }

  @Test
  public void parse_skipsMalformedAndEmptyLines() {
    // "no-bar-here" 无分隔符 → 跳过；"Cargo.toml,|" 名字段为空 → 跳过；其余计入
    List<Project> projects = Projects.parse("\n\nno-bar-here\nCargo.toml,|\nCargo.toml,|ok\n");
    assertEquals(1, projects.size());
    assertEquals("ok", projects.get(0).name());
  }

  @Test
  public void parse_nullAndEmpty() {
    assertTrue(Projects.parse(null).isEmpty());
    assertTrue(Projects.parse("").isEmpty());
  }
}
