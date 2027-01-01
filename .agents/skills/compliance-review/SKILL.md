---
name: compliance-review
description: "项目合规审查：版权合规、许可合规、隐私合规、安全合规、GPL 义务、第三方许可清单、隐私政策审查."
---

# 合规审查（版权 + 隐私 + 安全）

## 概述

合规审查分三维度：**版权**（谁交付了程序副本、许可义务）、**隐私**（收集/上传了什么、政策是否一致）、**安全**（攻击面与敏感信息暴露）。先划边界，再对义务逐项取证；不要罗列许可证名，不要凭印象断言。

本技能产出**工程证据与风险分级**，不是法律意见，不替代法务对具体法域、动态链接例外、双边协议或监管口径的认定；纯依赖漏洞扫描请用 SCA 工具。

## 何时使用

- 版权/许可合规：版权头、许可清单、资产、归属声明、GPL/LGPL 义务
- 隐私合规：权限、网络、SDK、数据存储、隐私政策一致性
- 安全合规：硬编码密钥、组件暴露、明文流量、备份暴露、注入面
- 任意项目类型的发布前合规门禁
- 子项目工具链：linter + 版权头脚本（对标 spotless 的 check/fix）

不适用：法律裁决；纯依赖漏洞扫描（用 SCA 工具）。

## 核心原则：分发边界（版权维度）

| 交付方式 | 是否开发者「分发」 | 义务 |
|---|---|---|
| 随包分发（二进制/依赖/资源/镜像内文件） | 是 | 许可全文 + 版权声明 + GPL/LGPL 对应源码链接 |
| 运行时从第三方官方源直下（apt/npm/pip/官方安装器/官方镜像） | 否 | 无转授义务；**不得自建镜像/中转**（一旦中转即构成分发） |
| 应用内生成/自有代码 | 自有 | 按项目自身许可声明 |

边界细则：
- 「运行时直下」指最终用户设备从官方源直接获取副本，开发者不中转、不预置、不 bundled；若程序主动拉起包管理器并**预配置/捆绑/代托管**组件，须按「随包分发」复核，边界存疑时标「未经验证」并交法务确认。
- 对 LGPL 采用**保守门禁**：随包分发时与 GPL 同标准核对（全文 + 声明 + 对应源码可达链接）；动态链接/可替换库等 LGPL 例外不在本技能内放行，标注「待法务确认」。

## 通用审查清单（三维度，项目类型无关）

### 版权/许可

1. **版权头**：扫描源码缺版权头的文件；确认构建是否强制（lint/spotless/editorconfig）。判定树：
   - 有 linter/版权头规则覆盖 → 缺头 = 缺陷，按工具 `check/fix` 修复；
   - 无 linter 覆盖 → 记为「提示项」+ 建议子项目补 linter 及版权头规则（如 app 的 spotless licenseHeaderFile、site 的 ESLint 本地 `license-header` 插件），**不手工给 linter 未覆盖的脚本加头**。
   - 识别头模板时同时接受 `Copyright`、`(c)`、`SPDX-License-Identifier` 或项目自定义头，避免误报。
2. **项目自身许可**：LICENSE 全文、README、产品内「关于」、官网四处一致。
3. **第三方清单**：自动枚举依赖 + 手工映射原生库/资源；生成产物一致且有漂移护栏（`verify*` 任务）；**禁止手改生成产物**，不一致时重跑生成任务 + 校验任务。
4. **按许可分类**：
   - 宽松（MIT/BSD/Apache/CC0）→ 声明 + 全文（Apache 另需 NOTICE）；
   - GPL/LGPL → 全文 + 声明 + **对应源码链接**（随包分发按保守标准执行，LGPL 例外待法务确认）；
   - UNKNOWN → 发布前人工核实，未核实不得放行。
5. **源码链接必须验证可达**：`curl -sIL` 看最终状态 200，记录 `url_effective`。
6. **资产**：字体/图标/图片/音频/主题/模板的许可与署名；fork 基线保留原许可与声明。

### 隐私

1. **收集面**：权限/能力申请逐条必要性，且代码中确有使用；有无过度申请。
2. **出站网络**：列出全部外部 URL/域名（更新/安装/上报/镜像）；有无自建服务器/账号体系；**静默请求**（如启动即查更新）是否披露。
3. **第三方 SDK**：统计/广告/崩溃/推送 SDK 清单（firebase/umeng/bugly/sentry/oaid/admob 等）及**初始化时机**；国内商店要求 SDK 清单披露。
4. **数据本地化**：存储位置、保留期限、备份/同步策略（是否排除敏感数据）。
5. **敏感数据**：API key/密码/token 存储方式（明文 vs 加密）；日志是否打印敏感信息。
6. **同意门控与一致性**：
   - 隐私政策存在性 + 应用内入口 + 首次同意门控（同意前不发请求、不初始化统计/广告 SDK）；
   - 取证需比对**启动到同意之间的实际网络请求/抓包或日志**，不仅看代码里有无 `if(consent)`；
   - 逐条核对实现与政策一致（无账号/无 SDK/不上传/权限列表/删除与撤回路径/联系方式/第三方节点披露）；
   - 涉及敏感个人信息（精确定位/通讯录/相册/设备标识等）时，核对是否单独同意、 SDK 是否在同意后初始化。

### 安全

1. **硬编码密钥**：全仓扫 `sk-`/`AIza`/`AKIA`/私钥块/连接串密码；密钥文件（`.env`/`keystore.properties`/`local.properties`）是否被 git 跟踪或未忽略；**并查历史提交是否已泄露**（`git log --all -- <file>`）。测试 fixture/文档示例命中须人工复核后排除。
2. **传输安全**：明文 HTTP 默认关闭（仅 localhost 白名单）；TLS 校验；证书固定视场景。
3. **组件暴露**：exported 组件/路由/端点最小暴露；provider 带权限；FileProvider 仅 `grantUriPermissions`。
4. **备份暴露**：`allowBackup=false` + 备份规则全排除。
5. **WebView/渲染层**：`allowFileAccess=false`、JS 仅对可信页、禁止任意 file://。
6. **日志泄露**：日志不含密钥/token/密码/用户路径。
7. **注入面**：命令拼接（shell 参数转义）、动态加载路径（exec 前校验）、Intent/DeepLink 参数校验、SQL 拼接、SSRF。
8. **签名与发布**：release 签名配置不入库；`debuggable=false`；调试端点关闭。

#### 类型附加安全项（在通用清单之外叠加）

- **ML 项目**：模型文件反序列化风险（pickle/pt 等不可信来源加载）、数据集许可与脱敏、推理端点鉴权与限流、模型下载源完整性校验。
- **容器镜像**：基础镜像许可与 CVE、运行用户非 root、Dockerfile `ARG/ENV` 密钥在**镜像层**残留（运行时覆盖不消除历史层）、卷挂载敏感目录最小化。
- 其余项目类型按下方「项目类型适配」表取证，无额外附加项时仅执行通用 1–8。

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
| 容器镜像 | 运行用户/特权 | 基础镜像许可、apt/pip 包 | 镜像内 TLS 配置 | 卷挂载敏感目录 | Dockerfile 中的 ARG/ENV 密钥（含镜像层） |
| ML 项目 | 数据权限 | `requirements.txt`/conda、模型许可 | 模型下载源、推理端点 | 数据集与 checkpoint | API key、数据脱敏、模型反序列化 |

## 取证命令（通用示例，按项目类型替换）

```bash
# 缺版权头的源码文件（按语言扩展名替换；同时接受 SPDX 头）
grep -rLE "Copyright|\(c\)|SPDX-License-Identifier" --include="*.kt" --include="*.ts" --include="*.go" src/ | head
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
# 硬编码密钥扫描（安全维度；命中测试 fixture/示例须人工复核）
grep -rnE "sk-[A-Za-z0-9]{10,}|AIza[0-9A-Za-z_-]{20,}|AKIA[0-9A-Z]{16}|-----BEGIN (RSA |EC )?PRIVATE KEY" --include="*.kt" --include="*.json" --include="*.ts" --include="*.py" --include="*.go" . | grep -v node_modules
# 密钥文件是否被忽略 + 是否曾进入 git 历史
git check-ignore -v .env keystore.properties local.properties
git log --all --oneline -- .env keystore.properties local.properties
```

## 输出格式

每条发现：**等级**（高/中/低/提示）+ **维度**（版权/隐私/安全）+ **证据**（文件:行）+ **后果** + **整改建议**。
另附：**不变式**（如「不得自建镜像中转」「生成产物不手改」）、**待验证项**（标注「未经验证」或「待法务确认」）。

### 判级锚点

| 等级 | 判定锚点（示例） |
|---|---|
| 高 | 随包 GPL/LGPL 组件无对应源码链接或链接不可达；硬编码生产密钥已入库/进 git 历史；同意前静默上报或明文传输敏感数据；exported 组件暴露敏感能力 |
| 中 | 项目自身许可四处不一致；第三方清单漂移；SDK 清单与隐私政策不符；allowBackup 未关闭；缺版权头（已有 linter 覆盖） |
| 低/提示 | 无 linter 覆盖的脚本缺版权头（提示项）；资产署名格式不规范；非敏感日志含用户路径；待法务确认的 LGPL 动态链接边界 |

## 常见错误

| 错误 | 纠正 |
|---|---|
| 把运行时下载的组件算作开发者分发，误报 GPL 义务 | 先看副本从谁到谁；运行时直下无义务；预配置/中转按随包复核 |
| 只看 license 字段不看分发边界 | 同上 |
| 不验证源码链接可达 | curl 查最终状态码 |
| 手改生成产物 | 重跑生成任务 + 校验任务 |
| 隐私政策只读不核对实现 | 逐条对照代码（权限/SDK/上传/权限列表），并比对同意前实际请求 |
| 把硬编码密钥归入隐私维度 | 属安全维度；隐私看收集与披露 |
| 漏查 exported/cleartext/allowBackup | 安全清单必查 |
| 漏查版权头与资产许可 | 版权清单必查 |
| 给 linter 未覆盖的脚本手工加版权头 | 只补 linter 覆盖的语言；子项目补 linter 及版权头规则，不手工加 |
| 只按 Android 习惯取证 | 先识别项目类型，再套「项目类型适配」表 + 类型附加安全项 |
| 把 LGPL 动态链接直接判为无义务 | 本技能保守门禁，标「待法务确认」，不自行放行 |

## 红线

- 未验证的结论不写成事实（标注「未经验证」/「待法务确认」）
- 生成产物手改后不重跑生成任务
- 用「许可证名」代替「义务核对」
- 三维度混为一谈：每条发现必须标明所属维度
