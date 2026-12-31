---
name: compliance-review
description: "Use when auditing any project's copyright/license, privacy, or security compliance: third-party license obligations (GPL/LGPL source provision, attribution, NOTICE), copyright headers, asset licensing, permission justification, data collection, SDK disclosure, privacy policy consistency, hardcoded secrets, exposed components, cleartext traffic, backup exposure, WebView security. Works for Android, iOS, web frontend/backend, desktop, CLI, embedded, container images, ML projects. Triggers: 合规审查、版权合规、许可合规、隐私合规、安全合规、GPL 义务、第三方许可清单、隐私政策审查."
---

# 合规审查（版权 + 隐私 + 安全）

## 概述

合规审查分三维度：**版权**（谁交付了程序副本、许可义务）、**隐私**（收集/上传了什么、政策是否一致）、**安全**（攻击面与敏感信息暴露）。先划边界，再对义务逐项取证；不要罗列许可证名，不要凭印象断言。

## 何时使用

- 版权/许可合规：版权头、许可清单、资产、归属声明、GPL/LGPL 义务
- 隐私合规：权限、网络、SDK、数据存储、隐私政策一致性
- 安全合规：硬编码密钥、组件暴露、明文流量、备份暴露、注入面
- 任意项目类型的发布前合规门禁
- 子项目工具链：linter + 版权头脚本（对标 spotless 的 check/fix）

不适用：法律意见（本技能产出工程证据与风险分级，不是法律裁决）；纯依赖漏洞扫描（用 SCA 工具）。

## 核心原则：分发边界（版权维度）

| 交付方式 | 是否开发者「分发」 | 义务 |
|---|---|---|
| 随包分发（二进制/依赖/资源/镜像内文件） | 是 | 许可全文 + 版权声明 + GPL/LGPL 对应源码链接 |
| 运行时从第三方官方源直下（apt/npm/pip/官方安装器/官方镜像） | 否 | 无转授义务；**不得自建镜像/中转**（一旦中转即构成分发） |
| 应用内生成/自有代码 | 自有 | 按项目自身许可声明 |

## 通用审查清单（三维度，项目类型无关）

### 版权/许可
1. **版权头**：扫描源码缺版权头的文件；确认构建是否强制（lint/spotless/editorconfig）；**只补 linter 覆盖的语言，不手工给 linter 未覆盖的脚本加头**——子项目应自带 linter + 版权头脚本（如 app 的 spotless licenseHeaderFile、site 的 ESLint 规则 + `scripts/license-header.mjs` 覆盖 css/html）；确无工具覆盖的如实记录为提示项
2. **项目自身许可**：LICENSE 全文、README、产品内「关于」、官网四处一致
3. **第三方清单**：自动枚举依赖 + 手工映射原生库/资源；生成产物一致且有漂移护栏（`verify*` 任务）；**禁止手改生成产物**
4. **按许可分类**：宽松（MIT/BSD/Apache/CC0）→ 声明 + 全文（Apache 另需 NOTICE）；GPL/LGPL → 全文 + 声明 + **对应源码链接**（LGPL 与 GPL 同标准）；UNKNOWN → 发布前人工核实
5. **源码链接必须验证可达**：`curl -sIL` 看最终状态 200
6. **资产**：字体/图标/图片/音频/主题/模板的许可与署名；fork 基线保留原许可与声明

### 隐私
1. **收集面**：权限/能力申请逐条必要性，且代码中确有使用；有无过度申请
2. **出站网络**：列出全部外部 URL/域名（更新/安装/上报/镜像）；有无自建服务器/账号体系；**静默请求**（如启动即查更新）是否披露
3. **第三方 SDK**：统计/广告/崩溃/推送 SDK 清单（firebase/umeng/bugly/sentry/oaid/admob 等）
4. **数据本地化**：存储位置、保留期限、备份/同步策略（是否排除敏感数据）
5. **敏感数据**：API key/密码/token 存储方式（明文 vs 加密）；日志是否打印敏感信息
6. **隐私政策**：存在性 + 应用内入口 + 首次同意门控（同意前不发请求）；**逐条核对实现与政策一致**（无账号/无 SDK/不上传/权限列表/删除与撤回路径/联系方式/第三方节点披露）
7. **第三方 SDK 披露**（国内商店要求 SDK 清单）

### 安全
1. **硬编码密钥**：全仓扫 `sk-`/`AIza`/`AKIA`/私钥块/连接串密码；密钥文件（`.env`/`keystore.properties`/`local.properties`）是否被 git 跟踪或未忽略
2. **传输安全**：明文 HTTP 默认关闭（仅 localhost 白名单）；TLS 校验；证书固定视场景
3. **组件暴露**：exported 组件/路由/端点最小暴露；provider 带权限；FileProvider 仅 `grantUriPermissions`
4. **备份暴露**：`allowBackup=false` + 备份规则全排除
5. **WebView/渲染层**：`allowFileAccess=false`、JS 仅对可信页、禁止任意 file://
6. **日志泄露**：日志不含密钥/token/密码/用户路径
7. **注入面**：命令拼接（shell 参数转义）、动态加载路径（exec 前校验）、Intent/DeepLink 参数校验、SQL 拼接、SSRF
8. **签名与发布**：release 签名配置不入库；`debuggable=false`；调试端点关闭

## 项目类型适配（取证映射）

| 项目类型 | 权限/能力 | 依赖清单 | 网络配置 | 备份/存储 | 敏感信息 |
|---|---|---|---|---|---|
| Android | `AndroidManifest.xml` uses-permission/exported | `build.gradle(.kts)`/`libs.versions.toml` + `licenses.json` | `network_security_config.xml` | `allowBackup` + `dataExtractionRules` | `keystore.properties`、DataStore、logcat |
| iOS/macOS | `Info.plist` 权限描述、entitlements | `Podfile`/`Package.swift`/SPM 依赖 | ATS 配置（`NSAppTransportSecurity`） | Keychain/文件保护等级、iCloud | `.p12`/`.mobileprovision`、os_log |
| Web 前端 | 浏览器能力（摄像头/定位/剪贴板）、CSP | `package.json`/`package-lock.json` | CSP、mixed content、CORS | localStorage/IndexedDB 敏感数据 | 前端打包环境变量、`VITE_*` |
| 后端服务 | 认证/授权中间件、CORS | `pom.xml`/`go.mod`/`requirements.txt`/`package.json` | TLS、HSTS、CSRF、CORS | 数据库备份、日志留存 | `.env`、配置中心密钥、日志脱敏 |
| 桌面（Electron/Tauri/Qt） | 系统权限、文件系统访问 | `package.json`/`Cargo.toml`/`CMakeLists.txt` | 更新通道签名校验 | 本地配置存储 | 自动更新密钥、签名证书 |
| CLI/库 | 文件读写范围 | `Cargo.toml`/`pyproject.toml`/`go.mod` | 出站请求域名 | 配置目录权限 | 凭据存储、`~/.config` 权限 |
| 嵌入式/固件 | 硬件外设权限、调试口 | 供应商 SDK/二进制 blob | 通信协议加密、OTA 签名 | Flash 分区 | 硬编码密钥、调试串口 |
| 容器镜像 | 运行用户/特权 | 基础镜像许可、apt/pip 包 | 镜像内 TLS 配置 | 卷挂载敏感目录 | Dockerfile 中的 ARG/ENV 密钥 |
| ML 项目 | 数据权限 | `requirements.txt`/conda、模型许可 | 模型下载源、推理端点 | 数据集与 checkpoint | API key、数据脱敏 |

## 取证命令（通用示例，按项目类型替换）

```bash
# 缺版权头的源码文件（按语言扩展名替换）
grep -rL "Copyright" --include="*.kt" --include="*.ts" --include="*.go" src/ | head
# 敏感 SDK / 依赖（按包管理文件替换）
grep -in "firebase\|umeng\|bugly\|sentry\|oaid\|admob" package.json pom.xml go.mod requirements.txt 2>/dev/null
# 权限与导出组件（Android）
grep -n "uses-permission\|exported=" app/src/main/AndroidManifest.xml
# 明文流量（Android）
cat app/src/main/res/xml/network_security_config.xml
# 源码链接可达性
curl -sIL -o /dev/null -w "%{http_code} %{url_effective}\n" "<sourceUrl>"
# 许可清单漂移护栏（按项目替换）
./gradlew verifyLicenseReport
# 许可文件引用是否都随包存在（按项目清单路径替换）
python3 - <<'EOF'
import json, os
data = json.load(open('app/src/main/assets/licenses/licenses.json'))
print([it['name'] for it in data if it.get('licenseFile') and not os.path.isfile('app/src/main/assets/' + it['licenseFile'])])
EOF
# 硬编码密钥扫描（安全维度）
grep -rnE "sk-[A-Za-z0-9]{10,}|AIza[0-9A-Za-z_-]{20,}|AKIA[0-9A-Z]{16}|-----BEGIN (RSA |EC )?PRIVATE KEY" --include="*.kt" --include="*.json" --include="*.ts" --include="*.py" --include="*.go" . | grep -v node_modules
# 密钥文件是否被忽略
git check-ignore -v .env keystore.properties local.properties
```

## 输出格式

每条发现：**等级**（高/中/低/提示）+ **维度**（版权/隐私/安全）+ **证据**（文件:行）+ **后果** + **整改建议**。
另附：**不变式**（如「不得自建镜像中转」）、**待验证项**（标注「未经验证」）。

## 常见错误

| 错误 | 纠正 |
|---|---|
| 把运行时下载的组件算作开发者分发，误报 GPL 义务 | 先看副本从谁到谁；运行时直下无义务 |
| 只看 license 字段不看分发边界 | 同上 |
| 不验证源码链接可达 | curl 查最终状态码 |
| 手改生成产物 | 重跑生成任务 + 校验任务 |
| 隐私政策只读不核对实现 | 逐条对照代码（权限/SDK/上传/权限列表） |
| 把硬编码密钥归入隐私维度 | 属安全维度；隐私看收集与披露 |
| 漏查 exported/cleartext/allowBackup | 安全清单必查 |
| 漏查版权头与资产许可 | 版权清单必查 |
| 给 linter 未覆盖的脚本手工加版权头 | 只补 linter 覆盖的语言；子项目补 linter + 版权头脚本，不手工加 |
| 只按 Android 习惯取证 | 先识别项目类型，再套「项目类型适配」表 |

## 红线

- 未验证的结论不写成事实（标注「未经验证」）
- 生成产物手改后不重跑生成任务
- 用「许可证名」代替「义务核对」
- 三维度混为一谈：每条发现必须标明所属维度
