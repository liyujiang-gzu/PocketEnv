package dev.ubox.pocketenv.model;

import dev.ubox.pocketenv.util.Shell;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 项目启动页的纯逻辑：工作区路径解析、子目录项目枚举、项目类型识别。
 *
 * <p>纯数据 + 纯函数，无 Android 依赖，可单元测试。工作区即 guest 内的一个目录
 * （默认 {@code ~/work/}），其下每个子目录视为一个项目；项目类型按目录内的
 * 标记文件（package.json、go.mod、.git 等）推断，用于在 UI 上标注。
 */
public final class Projects {
  private Projects() {}

  /** 工作区默认路径（guest 内，~ 即 /root）。 */
  public static final String DEFAULT_WORKSPACE = "~/work/";

  /** 一个项目：目录名 + 识别出的类型标签。 */
  public record Project(String name, String type) {}

  /**
   * 识别规则：标签 + 相对根路径（可含子目录）+ 是否目录标记。
   * 仅按路径存在性判断，不读内容。
   */
  private record Rule(String label, String[] paths, boolean isDir) {}

  private static Rule file(String label, String... paths) {
    return new Rule(label, paths, false);
  }

  private static Rule dir(String label, String... paths) {
    return new Rule(label, paths, true);
  }

  /** 主流框架（高优先级），按序收集命中项。 */
  private static final List<Rule> FRAMEWORKS = List.of(
      dir("RuoYi-Vue-Plus", "ruoyi-modules"),
      file("RuoYi-Vue-Plus", "bin/ry.sh", "bin/ry.bat"),
      dir("RuoYi", "ruoyi-admin"),
      file("RuoYi", "ry.sh", "ry.bat"),
      dir("ruoyi-vue-pro", "yudao-framework"),
      file("Spring Boot", "src/main/resources/application.yml",
          "src/main/resources/application.properties", "src/main/resources/application.yaml"),
      file("Spring Cloud", "src/main/resources/bootstrap.yml", "src/main/resources/bootstrap.properties"),
      file("Spring MVC", "src/main/webapp/WEB-INF/web.xml"),
      file("Micronaut", "micronaut-cli.yml"),
      file("Struts2", "src/main/resources/struts.xml"),
      file("Java EE", "src/main/webapp/WEB-INF/web.xml"),
      file("Vaadin", "vaadin.gradle"),
      file("Solon", "src/main/resources/solon.app.yml"),
      file("Scrapy", "scrapy.cfg"),
      file("Streamlit", ".streamlit/config.toml"),
      file("React", "src/App.jsx", "src/App.tsx"),
      file("Vue.js", "vue.config.js", "src/App.vue"),
      file("Nuxt.js", "nuxt.config.js", "nuxt.config.ts"),
      file("Next.js", "next.config.js", "next.config.mjs"),
      file("Angular", "angular.json"),
      file("Svelte", "svelte.config.js"),
      file("NestJS", "nest-cli.json"),
      file("Vite", "vite.config.js", "vite.config.ts"),
      file("Webpack", "webpack.config.js", "webpack.common.js"),
      file("Rollup", "rollup.config.js", "rollup.config.mjs"),
      file("Electron", "electron-builder.yml", "electron-builder.json", "electron-builder.json5"),
      dir("Electron", "electron"),
      file("Tauri", "src-tauri/tauri.conf.json", "src-tauri/Cargo.toml"),
      file("Laravel", "artisan"),
      file("ThinkPHP", "think"),
      file("Symfony", "symfony.lock"),
      file("Webman", "webman"),
      file("Yii", "yii"),
      dir("WordPress", "wp-content", "wp-includes"),
      file("WordPress", "wp-config.php"),
      file("GoFrame", "manifest/config/config.yaml"),
      file("ASP.NET Core", "Program.cs"),
      file("ASP.NET MVC", "Global.asax"),
      file("Ruby on Rails", "config/routes.rb", "bin/rails"),
      file("Flutter", "pubspec.yaml", "lib/main.dart"),
      file("Ionic", "ionic.config.json", "capacitor.config.ts"),
      dir("uniapp", "uni-modules"),
      file("uniapp", "uni.scss"),
      file("uniapp x", "main.uts", "src/App.uvue"),
      dir("Android", "app/src/androidTest"),
      file("Android", "app/src/main/AndroidManifest.xml", "app/proguard-rules.pro"),
      dir("KMP", "shared/src/commonMain"),
      file("LangChain", "langchain.json"),
      file("DSH Plugin", "cordis.patch.yml"),
      file("小程序/小游戏", "project.config.json", "app.wxss"));

  /** 语言 / 构建工具（低优先级，作框架上下文补充），按序收集命中项。 */
  private static final List<Rule> LANGUAGES = List.of(
      file("Maven", "pom.xml", "mvnw"),
      file("Gradle", "build.gradle", "build.gradle.kts", "gradlew"),
      file("Scala", "build.sbt", "project/build.properties"),
      file("Clojure", "project.clj", "deps.edn"),
      file("Groovy", "Jenkinsfile"),
      file("C / C++", "CMakeLists.txt", "Makefile", "configure.ac", "CMakePresets.json",
          "meson.build", "main.c", "main.cpp"),
      file("Node.js", "package.json", "package-lock.json", "yarn.lock", "pnpm-lock.yaml",
          "pnpm-workspace.yaml", "bun.lockb"),
      file("TypeScript", "tsconfig.json", "vue.config.ts", "vite.config.ts"),
      file("Python", "pyproject.toml", "requirements.txt", "setup.py", "setup.cfg", "Pipfile",
          "poetry.lock", "uv.toml", "main.py"),
      file("Go", "go.mod", "go.sum", "go.work", "main.go"),
      file("Rust", "Cargo.toml", "Cargo.lock"),
      file("Ruby", "Gemfile", "Rakefile"),
      file("PHP", "composer.json", "index.php", "public/index.php", "phpunit.xml"),
      file("Swift", "Package.swift"),
      file("Dart / Flutter", "pubspec.yaml"),
      file("Elixir", "mix.exs"),
      file("Erlang", "rebar.config"),
      file("Haskell", "stack.yaml", "cabal.project"),
      file("Zig", "build.zig"),
      file("Perl", "Makefile.PL", "Build.PL"),
      file("R", "DESCRIPTION"),
      file("Julia", "Project.toml", "Manifest.toml"),
      file("OCaml", "dune-project"),
      file("Lua", ".luarocks"),
      dir("Kotlin", ".kotlin"),
      file("Kotlin", "gradle/libs.versions.toml"),
      file("Docker", "Dockerfile", "docker-compose.yml", "docker-compose.yaml", "compose.yaml"),
      file("Helm", "Chart.yaml"),
      file("Web", "index.html", "index.htm", "public/index.html", "public/index.htm"),
      dir("Git 仓库", ".git"),
      dir("SVN 仓库", ".svn"));

  /** Git 仓库类型标签；detectType 把 Git 目录排在其组合标签的末尾（如「Node.js · Git 仓库」）。 */
  public static final String GIT_LABEL = "Git 仓库";

  /** 项目类型是否为 Android 项目。type 是组合标签且 Git 排末尾，故用包含判断。 */
  public static boolean isAndroidType(String type) {
    return type != null && type.contains("Android");
  }

  /** 项目类型是否为 Vite 项目。type 是组合标签且 Git 排末尾，故用包含判断。 */
  public static boolean isViteType(String type) {
    return type != null && type.contains("Vite");
  }

  /** 项目类型是否为 Git 仓库。type 是组合标签且 Git 排末尾，故用包含判断而非前缀匹配。 */
  public static boolean isGitType(String type) {
    return type != null && type.contains(GIT_LABEL);
  }

  /** 无任何标记命中时的类型标签。 */
  private static final String GENERIC = "通用目录";

  /** 按目录内存在的标记集合推断项目类型：框架全部命中项在前，语言/工具作上下文附后，· 连接。 */
  public static String detectType(Collection<String> markers) {
    Set<String> result = new LinkedHashSet<>();
    for (Rule rule : FRAMEWORKS)
      if (matches(rule, markers)) result.add(rule.label);
    for (Rule rule : LANGUAGES)
      if (matches(rule, markers)) result.add(rule.label);
    return result.isEmpty() ? GENERIC : String.join(" · ", result);
  }

  private static boolean matches(Rule rule, Collection<String> markers) {
    for (String path : rule.paths)
      if (markers.contains(path)) return true;
    return false;
  }

  /**
   * 把用户输入的工作区路径规整为 guest 内绝对路径：~ → /root，去尾部斜杠，
   * 相对路径兜底到 /root 下。空输入回落默认值。
   */
  public static String resolveWorkspace(String input) {
    String path = (input == null || input.isBlank()) ? DEFAULT_WORKSPACE : input.trim();
    if (path.startsWith("~")) path = "/root" + path.substring(1);
    if (!path.startsWith("/")) path = "/root/" + path;
    while (path.length() > 1 && path.endsWith("/")) path = path.substring(0, path.length() - 1);
    return path;
  }

  /**
   * 生成枚举工作区子目录项目的 guest 脚本：确保目录存在，遍历一级非隐藏子目录，
   * 每个输出一行 {@code 标记1,标记2,…|名称}（无标记则标记段为空）。
   *
   * <p>每个标记 = 从项目根出发的相对路径（可含子目录）。文件标记用 {@code -e}、
   * 目录标记（.git / wp-content / wp-includes）用 {@code -d} 判断存在性；命中即把
   * 规范路径追加进标记段。文件标记含大写字符时，再探测一次小写变体（大小写统一），
   * 命中仍记规范路径，供 {@link #detectType} 匹配。
   */
  public static String listingScript(String resolvedDir) {
    StringBuilder body = new StringBuilder();
    for (Rule rule : FRAMEWORKS) body.append(ruleLines(rule));
    for (Rule rule : LANGUAGES) body.append(ruleLines(rule));
    String quoted = Shell.quote(resolvedDir);
    return "mkdir -p " + quoted + " 2>/dev/null\n"
        + "cd " + quoted + " 2>/dev/null || exit 0\n"
        + "for d in */ ; do\n"
        + "  [ -d \"$d\" ] || continue\n"
        + "  n=\"${d%/}\"\n"
        + "  case \"$n\" in .*) continue ;; esac\n"
        + "  m=\"\"\n"
        + body
        + "  echo \"$m|$n\"\n"
        + "done\n";
  }

  /** 一条规则的全部路径判断语句：命中把规范路径 append 进标记段 m。 */
  private static String ruleLines(Rule rule) {
    StringBuilder sb = new StringBuilder();
    for (String path : rule.paths) {
      String test = rule.isDir ? "-d" : "-e";
      // 用 ${d} / ${m} 花括号包裹：变量名会贪婪吞掉后续字母，直接 "$d$path" 会把
      // "package.json" 的 p 并进变量名（$dpackage 未定义→空），导致字母开头标记失效。
      sb.append("  [ ").append(test).append(" \"${d}").append(path).append("\" ]")
          .append(" && m=\"${m}").append(path).append(",\"\n");
      if (!rule.isDir && !path.equals(path.toLowerCase(java.util.Locale.ROOT))) {
        // 大小写统一：探测小写变体，命中仍记规范路径
        sb.append("  [ ").append(test).append(" \"${d}").append(path.toLowerCase(java.util.Locale.ROOT)).append("\" ]")
            .append(" && m=\"${m}").append(path).append(",\"\n");
      }
    }
    return sb.toString();
  }

  /** 解析枚举脚本输出（仅 标记|名称 行）为项目列表。按第一个 | 切分，名字段取其后全部。 */
  public static List<Project> parse(String output) {
    List<Project> projects = new ArrayList<>();
    if (output == null) return projects;
    for (String line : output.split("\n")) {
      int bar = line.indexOf('|');
      if (bar < 0) continue;
      Set<String> markers = new HashSet<>();
      for (String marker : line.substring(0, bar).split(",")) {
        String trimmed = marker.trim();
        if (!trimmed.isEmpty()) markers.add(trimmed);
      }
      String name = line.substring(bar + 1).trim();
      if (name.isEmpty()) continue;
      projects.add(new Project(name, detectType(markers)));
    }
    return projects;
  }
}
