# 应用模块（Android）：构建、测试、静态检查与打包。
# 模块文件归口 just/；在仓库根执行：just app::<配方>；不带配方（just app）列出本模块配方。
# 配方带 [no-cd]：工作目录为调用 just 的目录（仓库根），保持 ./gradlew / ./scripts 路径有效。

set shell := ["bash", "-cu"]

# 列出应用侧配方（默认）
[no-cd]
default:
    @just --justfile {{source_file()}} --list

# Linux aarch64 首次配置 aapt2（其他平台自动跳过）
[no-cd]
setup:
    ./scripts/setup-aapt2.sh

# Android Lint（Debug 变体，0 issue 才算通过）
[no-cd]
lint:
    ./gradlew :app:lintDebug

# 单元测试（JUnit + Robolectric），可追加 Gradle 参数
[no-cd]
test *ARGS:
    ./gradlew :app:testDebugUnitTest {{ARGS}}

# 覆盖率报告（JaCoCo）
[no-cd]
jacoco:
    ./gradlew :app:jacocoTestReport

# 完整校验：spotless + 许可清单 + 单测
[no-cd]
check:
    ./gradlew check

# 代码格式校验
[no-cd]
spotless-check:
    ./gradlew spotlessCheck

# 代码格式自动修复
[no-cd]
spotless-apply:
    ./gradlew spotlessApply

# 构建 Debug APK（先过 EVALS 门禁）
[no-cd]
apk:
    ./gradlew :app:assembleDebug

# 构建 Release APK（需 keystore.properties）
[no-cd]
release:
    ./gradlew :app:assembleRelease

# 新增/升级依赖后重新生成依赖锁文件
[no-cd]
lock:
    ./gradlew :app:dependencies --write-locks

# 清理构建产物
[no-cd]
clean:
    ./gradlew clean
