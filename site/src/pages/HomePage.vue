<script setup lang="ts">
import { onMounted } from 'vue'
import LangSwitch from '../components/LangSwitch.vue'
import ThemeSwitch from '../components/ThemeSwitch.vue'
import { restoreLang } from '../composables/useI18n'
import { restoreTheme } from '../composables/useTheme'
import { initAppHome } from '../composables/useDoc'
import { initReveal } from '../composables/useReveal'
import { initCarousel } from '../composables/useCarousel'
import { initTerminal } from '../composables/useTerminal'

// 正文由 SSG 预渲染为静态 HTML（SEO/首屏/单测兼容），Vue 仅接管交互；
// 语言状态在 onMounted 从 localStorage 恢复（SSR 渲染为默认中文，避免 hydration 不匹配）。
onMounted(() => {
  restoreLang()
  restoreTheme()
  initAppHome()
  initReveal()
  initCarousel()
  initTerminal()
})
</script>

<template>
  <!-- 顶部导航 -->
  <header class="nav">
    <div class="nav-inner">
      <a class="brand" href="#">
        <img class="logo-on-light" src="/logo/logo.svg" alt="PocketEnv">
        <img class="logo-on-dark" src="/logo/logo-inverse.svg" alt="">
        <span class="brand-name">
          <span class="brand-name-zh">口袋环境</span>
          <span class="brand-name-sub">PocketEnv</span>
        </span>
      </a>
      <nav class="nav-links">
        <a href="/" aria-current="page" data-zh="首页" data-en="Home">首页</a>
        <a href="/pro.html" data-zh="专业版" data-en="Pro">专业版</a>
      </nav>
      <div class="nav-actions">
        <LangSwitch />
        <ThemeSwitch />
      </div>
    </div>
  </header>

  <!-- 首屏 -->
  <section class="hero">
    <div class="wrap">
      <div class="hero-grid">
        <div class="hero-copy">
          <p class="eyebrow" data-zh="在手机上真干活" data-en="It actually works on your phone">在手机上真干活</p>
          <h1 data-html="1" data-zh="手机上<em>完整的智能体开发环境</em>" data-en="A complete <em>agentic development environment</em> in your pocket">手机上<em>完整的智能体开发环境</em></h1>
          <p class="hero-lede" data-zh="在安卓手机上直接跑完整 Ubuntu 24.04——多语言运行时、数据库、类 VS Code 的 Git 源码控制与 AI 编程智能体，一套给足。免 root，免 Termux，免虚拟机、免远程电脑，开箱即用，装好就能干活。" data-en="Run a full Ubuntu 24.04 on your Android phone — language runtimes, databases, VS Code-style Git source control and AI coding agents, all included. No root, no Termux, no VM, no remote computer, out of the box, ready to work.">在安卓手机上直接跑完整 Ubuntu 24.04——多语言运行时、数据库、类 VS Code 的 Git 源码控制与 AI 编程智能体，一套给足。免 root，免 Termux，免虚拟机、免远程电脑，开箱即用，装好就能干活。</p>
          <p class="hero-sub" data-zh="蹲坑、通勤、旅行、没有电脑时，也绝不中断开发。" data-en="Squat toilet, commute, travel, or no computer around — your dev flow never stops.">蹲坑、通勤、旅行、没有电脑时，也绝不中断开发。</p>
          <div class="hero-cta">
            <a class="btn btn-primary" href="https://gitee.com/li_yu_jiang/PocketEnv/releases" target="_blank" rel="noopener">
              <span data-zh="码云下载" data-en="Gitee release">码云下载</span>
            </a>
            <a class="btn btn-ghost" href="https://github.com/liyujiang-gzu/PocketEnv/releases" target="_blank" rel="noopener">
              <span data-zh="GitHub 下载" data-en="GitHub release">GitHub 下载</span>
            </a>
            <a class="btn btn-ghost" href="https://gitee.com/li_yu_jiang/PocketEnv/releases" target="_blank" rel="noopener">
              <span data-zh="查看全部版本" data-en="All releases">查看全部版本</span>
            </a>
            <p class="dl-note" data-zh="需要 arm64 Android 10（API 29）及以上，已在真机验证：红米 K70 Pro（HyperOS 3，Android 16）。" data-en="Requires arm64 Android 10 (API 29) or newer. Verified on real device: Redmi K70 Pro (HyperOS 3, Android 16)">需要 arm64 Android 10（API 29）及以上，已在真机验证：红米 K70 Pro（HyperOS 3，Android 16）。</p>
          </div>
        </div>
        <div class="hero-stage">
          <div class="term">
            <div class="term-bar">
              <span class="term-dot r"></span>
              <span class="term-dot y"></span>
              <span class="term-dot g"></span>
              <span class="term-title"><span class="span-accent" data-zh="AI 编程智能体" data-en="AI coding agent">AI 编程智能体</span> · 正在手机里干活</span>
            </div>
            <div class="term-body" id="term-body" aria-live="polite"></div>
            <div class="term-controls">
              <button id="term-toggle" data-zh="重播 / 暂停" data-en="Replay / Pause">重播 / 暂停</button>
              <span class="term-status" id="term-status"></span>
            </div>
            <p class="term-note" data-zh="示意演示：还原手机上的真实操作（截图与仓库 CI 可验证）。" data-en="Illustrative re-enactment of a real on-device session (see screenshots and CI).">示意演示：还原手机上的真实操作（截图与仓库 CI 可验证）。</p>
          </div>
        </div>
      </div>
    </div>
  </section>

  <!-- 为什么是手机 -->
  <section class="scene">
    <div class="wrap">
      <div class="sec-head reveal">
        <p class="eyebrow" data-zh="随身携带" data-en="Always with you">随身携带</p>
        <h2 data-zh="开发环境，不该被一台电脑绑住" data-en="Your dev environment shouldn't be chained to a laptop">开发环境，不该被一台电脑绑住</h2>
        <p data-zh="真正的编码发生在通勤的地铁上、候机的大厅里、没有桌子的床上、拉粑粑的厕所里。PocketEnv 把这些碎片时间变成生产力。" data-en="Real coding happens on the metro, at the gate, on the couch, in the toilet. PocketEnv turns these idle moments into productive time.">真正的编码发生在通勤的地铁上、候机的大厅里、没有桌子的床上、拉粑粑的厕所里。PocketEnv 把这些碎片时间变成生产力。</p>
      </div>
      <div class="scene-grid">
        <div class="scene-card reveal">
          <div class="ic">
            <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><rect x="7" y="2.5" width="10" height="19" rx="2.4"/><line x1="11" y1="18.2" x2="13" y2="18.2"/></svg>
          </div>
          <h3 data-zh="移动便携" data-en="Portable">移动便携</h3>
          <p data-zh="完整 Ubuntu 跑在掌上，arm64 手机即你的开发工作站。" data-en="A full Ubuntu in your palm — your arm64 phone is the workstation.">完整 Ubuntu 跑在掌上，arm64 手机即你的开发工作站。</p>
        </div>
        <div class="scene-card reveal">
          <div class="ic">
            <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><circle cx="12" cy="12" r="8.5"/><path d="M12 8v4l3 2"/></svg>
          </div>
          <h3 data-zh="碎片化时间" data-en="Idle moments">碎片化时间</h3>
          <p data-zh="顺手改一行、跑一次测试、让智能体盯一个任务，随时中断再续。" data-en="Fix a line, run a test, have an agent watch a task — pause and resume anytime.">顺手改一行、跑一次测试、让智能体盯一个任务，随时中断再续。</p>
        </div>
        <div class="scene-card reveal">
          <div class="ic">
            <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><path d="M12 3l7 3v5c0 4.5-3 7.5-7 9-4-1.5-7-4.5-7-9V6z"/><path d="M9.5 12l2 2 3.5-4"/></svg>
          </div>
          <h3 data-zh="数据安全与隐私" data-en="Privacy &amp; data safety">数据安全与隐私</h3>
          <p data-zh="无账号、无自有服务器、无统计 SDK，一切留在本机。" data-en="No account, no servers, no analytics SDK — everything stays on device.">无账号、无自有服务器、无统计 SDK，一切留在本机。</p>
        </div>
      </div>
    </div>
  </section>

  <!-- 硬证据 / 自举 -->
  <section>
    <div class="wrap">
      <div class="sec-head reveal">
        <p class="eyebrow" data-zh="真凭实据" data-en="Real proof">真凭实据</p>
        <h2 data-zh="不只演示，是它自己构出了自己" data-en="Not a demo — it builds itself">不只演示，是它自己构出了自己</h2>
        <p data-zh="PocketEnv 从 2026.0.0 起完成自举：在自带的 Ubuntu 环境里跑通自身的「代码编辑 → 单元测试 → 编译构建 → 打包安装」。手机上，一步不落。" data-en="Since 2026.0.0 PocketEnv bootstraps itself: edit → test → build → package its own app, all inside its own Ubuntu environment. On the phone, every step.">PocketEnv 从 2026.0.0 起完成自举：在自带的 Ubuntu 环境里跑通自身的「代码编辑 → 单元测试 → 编译构建 → 打包安装」。手机上，一步不落。</p>
      </div>
      <div class="carousel">
        <div class="carousel-track" id="carousel-track">
          <figure class="shot"><img src="/screens/1.jpg" alt="Ubuntu rootfs 下载页"><figcaption data-zh="rootfs 一键下载安装" data-en="One-tap rootfs download">rootfs 一键下载安装</figcaption></figure>
          <figure class="shot"><img src="/screens/2.jpg" alt="项目管理页"><figcaption data-zh="项目管理与 Git 操作" data-en="Project management &amp; Git">项目管理与 Git 操作</figcaption></figure>
          <figure class="shot"><img src="/screens/3.jpg" alt="智能体编程页"><figcaption data-zh="智能体在手机上读代码、跑测试" data-en="Agent reading code &amp; running tests on the phone">智能体在手机上读代码、跑测试</figcaption></figure>
          <figure class="shot"><img src="/screens/4.jpg" alt="系统设置页"><figcaption data-zh="数据与权限由你掌控" data-en="You're in control of your data and permissions.">数据与权限由你掌控</figcaption></figure>
          <figure class="shot"><img src="/screens/5.jpg" alt="开发环境配置页"><figcaption data-zh="多语言运行时按需安装" data-en="Runtimes on demand">多语言运行时按需安装</figcaption></figure>
          <figure class="shot"><img src="/screens/6.jpg" alt="智能体管理页"><figcaption data-zh="智能体按需安装管理" data-en="Agents on demand">智能体按需安装管理</figcaption></figure>
        </div>
        <div class="carousel-nav">
          <button class="carousel-arrow" id="carousel-prev" aria-label="上一张">
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M15 5l-7 7 7 7"/></svg>
          </button>
          <div class="carousel-dots" id="carousel-dots"></div>
          <button class="carousel-arrow" id="carousel-next" aria-label="下一张">
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M9 5l7 7-7 7"/></svg>
          </button>
        </div>
      </div>
    </div>
  </section>

  <!-- 能力清单 -->
  <section class="scene">
    <div class="wrap">
      <div class="sec-head reveal">
        <p class="eyebrow" data-zh="开箱即用" data-en="Ready to go">开箱即用</p>
        <h2 data-zh="内置常见开发环境，一键安装使用" data-en="Built-in common dev environments, one-click install and ready to use.">内置常见开发环境，一键安装使用</h2>
      </div>
      <div class="cap-grid">
        <div class="cap-list">
          <div class="cap-item reveal"><span class="ck">✓</span><div><h4 data-zh="完整项目开发流程" data-en="Full project workflows">完整项目开发流程</h4><p data-zh="Android（Kotlin）、Vue 3（TypeScript）两类项目已跑通「新建 → 编辑 → 测试 → 构建 → 打包」的完整流程，SpringBoot 4（Java）、Wails 3（Go）等陆续验证。" data-en="The full Android (Kotlin) and Vue 3 (TypeScript) pipelines — new, edit, test, build, package — are ready, with SpringBoot 4 (Java) and Wails 3 (Go) verification coming next.">Android（Kotlin）、Vue 3（TypeScript）两类项目已跑通「新建 → 编辑 → 测试 → 构建 → 打包」的完整流程，SpringBoot 4（Java）、Wails 3（Go）等陆续验证。</p></div></div>
          <div class="cap-item reveal"><span class="ck">✓</span><div><h4 data-zh="AI 编程智能体" data-en="AI coding agents">AI 编程智能体</h4><p data-zh="OpenCode、Claude Code、Codex、Gemini CLI、Antigravity CLI、Copilot CLI、Kilo Code、CodeBuddy Code、QwenCode，外加 Open Code Review 代码审查，任你挑选。" data-en="OpenCode, Claude Code, Codex, Gemini CLI, Antigravity CLI, Copilot CLI, Kilo Code, CodeBuddy Code, QwenCode, plus Open Code Review for AI code review — your pick.">OpenCode、Claude Code、Codex、Gemini CLI、Antigravity CLI、Copilot CLI、Kilo Code、CodeBuddy Code、QwenCode，外加 Open Code Review 代码审查，任你挑选。</p></div></div>
          <div class="cap-item reveal"><span class="ck">✓</span><div><h4 data-zh="MCP 连接器与技能包" data-en="MCP connectors &amp; skill packs">MCP 连接器与技能包</h4><p data-zh="图像生成、三维建模、搜索引擎、浏览器自动化等连接器，以及 superpowers、brooks-lint、impeccable、jscpd 技能包；连接器按所选智能体注册，技能包装到通用目录。" data-en="Connectors for image generation, 3D modeling, web search and browser automation, plus superpowers, brooks-lint, impeccable and jscpd skill packs — connectors registered with selected agents, skills installed to a shared directory.">图像生成、三维建模、搜索引擎、浏览器自动化等连接器，以及 superpowers、brooks-lint、impeccable、jscpd 技能包；连接器按所选智能体注册，技能包装到通用目录。</p></div></div>
          <div class="cap-item reveal"><span class="ck">✓</span><div><h4 data-zh="多语言运行时" data-en="Multi-language runtimes">多语言运行时</h4><p data-zh="JavaScript/TypeScript, Python, Go, Java/Kotlin, PHP, Rust, C/C++ 应有尽有。" data-en="JavaScript/TypeScript, Python, Go, Java/Kotlin, PHP, Rust, C/C++ Everything you need.">JavaScript/TypeScript, Python, Go, Java/Kotlin, PHP, Rust, C/C++ 应有尽有。</p></div></div>
          <div class="cap-item reveal"><span class="ck">✓</span><div><h4 data-zh="内置代码编辑器" data-en="Built-in code editor">内置代码编辑器</h4><p data-zh="语法高亮、自动补全、只读保护，可切换配色与语法方案，底部快捷符号栏随手补全代码。" data-en="Syntax highlighting, autocomplete and read-only protection, switchable color and language schemes, plus a quick-symbol bar for fast edits.">语法高亮、自动补全、只读保护，可切换配色与语法方案，底部快捷符号栏随手补全代码。</p></div></div>
          <div class="cap-item reveal"><span class="ck">✓</span><div><h4 data-zh="外观主题" data-en="Appearance themes">外观主题</h4><p data-zh="暗夜、明亮、跟随系统三态主题，切换即时生效；状态栏、终端与编辑器默认配色随之调整。" data-en="Dark, light or follow-system themes apply instantly; status bar, terminal and editor default colors follow along.">暗夜、明亮、跟随系统三态主题，切换即时生效；状态栏、终端与编辑器默认配色随之调整。</p></div></div>
          <div class="cap-item reveal"><span class="ck">✓</span><div><h4 data-zh="Git 源码控制" data-en="Git source control">Git 源码控制</h4><p data-zh="类 VS Code 侧边栏：文件树标记改动状态，修改过的文件可查看差异，长按按状态暂存、取消暂存或放弃更改，内联提交只提交已暂存内容，智能体改了什么一眼看清。" data-en="A VS Code-style sidebar: a status-marked file tree, diffs for modified files, long-press to stage, unstage or discard by status, and an inline commit box for staged changes — see exactly what the agent changed.">类 VS Code 侧边栏：文件树标记改动状态，修改过的文件可查看差异，长按按状态暂存、取消暂存或放弃更改，内联提交只提交已暂存内容，智能体改了什么一眼看清。</p></div></div>
          <div class="cap-item reveal"><span class="ck">✓</span><div><h4 data-zh="数据库" data-en="Databases">数据库</h4><p data-zh="MySQL、PostgreSQL、Redis，随手起服务。" data-en="MySQL, PostgreSQL, Redis at your fingertips.">MySQL、PostgreSQL、Redis，随手起服务。</p></div></div>
          <div class="cap-item reveal"><span class="ck">✓</span><div><h4 data-zh="SSH 与文件互通" data-en="SSH &amp; file access">SSH 与文件互通</h4><p data-zh="局域网 SSH 远程访问、Ubuntu 与安卓文件系统互相读写。" data-en="LAN SSH remote access, files shared between Ubuntu and Android.">局域网 SSH 远程访问、Ubuntu 与安卓文件系统互相读写。</p></div></div>
        </div>
      </div>
    </div>
  </section>

  <!-- 隐私 -->
  <section class="priv">
    <div class="wrap">
      <div class="sec-head reveal">
        <p class="eyebrow" data-zh="数据安全" data-en="Privacy">数据安全</p>
        <h2 data-zh="你的代码，只属于你" data-en="Your code, yours alone">你的代码，只属于你</h2>
        <p data-zh="一个本地工具该有的样子：不联网回传、不做画像、不卖数据。" data-en="What a local tool should be: no phoning home, no profiling, no data selling.">一个本地工具该有的样子：不联网回传、不做画像、不卖数据。</p>
      </div>
      <div class="priv-grid">
        <div class="priv-card reveal"><div class="pc-ic"><svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><circle cx="12" cy="9" r="4"/><path d="M6 21c0-3 2.7-5 6-5s6 2 6 5"/></svg></div><h4 data-zh="无账号体系" data-en="No account">无账号体系</h4><p data-zh="无需注册，不收集身份信息。" data-en="No sign-up, no identity collected.">无需注册，不收集身份信息。</p></div>
        <div class="priv-card reveal"><div class="pc-ic"><svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><path d="M4 12a8 8 0 1 1 16 0"/><path d="M4 12h3l1-3 2 5 2-4 1 2h3"/></svg></div><h4 data-zh="无自有服务器" data-en="No servers">无自有服务器</h4><p data-zh="数据只存设备本地，不上传云端。" data-en="Data stays on device, never uploaded.">数据只存设备本地，不上传云端。</p></div>
        <div class="priv-card reveal"><div class="pc-ic"><svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><circle cx="12" cy="12" r="3.2"/><path d="M12 3v3M12 18v3M3 12h3M18 12h3M5.6 5.6l2.1 2.1M16.3 16.3l2.1 2.1M18.4 5.6l-2.1 2.1M7.7 16.3l-2.1 2.1"/></svg></div><h4 data-zh="无统计 SDK" data-en="No analytics SDK">无统计 SDK</h4><p data-zh="不追踪行为，不做用户画像。" data-en="No behavior tracking, no profiling.">不追踪行为，不做用户画像。</p></div>
        <div class="priv-card reveal"><div class="pc-ic"><svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><path d="M4 9v6h4l7 4V5L8 9z"/><path d="M18 9l-4 6M18 15l-4-6"/></svg></div><h4 data-zh="无广告" data-en="No ads">无广告</h4><p data-zh="没有开屏广告、信息流与推广弹窗，专业版同样适用。" data-en="No splash ads, feeds or promo pop-ups — in Pro too.">没有开屏广告、信息流与推广弹窗，专业版同样适用。</p></div>
        <div class="priv-card reveal"><div class="pc-ic"><svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><rect x="5" y="10.5" width="14" height="9.5" rx="2"/><path d="M8 10.5V8a4 4 0 1 1 8 0v2.5"/></svg></div><h4 data-zh="由你发起" data-en="You stay in control">由你发起</h4><p data-zh="对外联系仅在你主动发起时发生。" data-en="External calls only happen when you start them.">对外联系仅在你主动发起时发生。</p></div>
        <div class="priv-card reveal"><div class="pc-ic"><svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><path d="M12 3l8 4.5v9L12 21l-8-4.5v-9z"/><path d="M4 7.5l8 4.5 8-4.5M12 12v9"/></svg></div><h4 data-zh="隔离沙箱" data-en="Isolated sandbox">隔离沙箱</h4><p data-zh="误删、装崩只影响沙箱，动不到 Android 系统。" data-en="A broken install or a stray rm -rf stays in the sandbox and can't touch your Android system.">误删、装崩只影响沙箱，动不到 Android 系统。</p></div>
      </div>
    </div>
  </section>

  <!-- 设备要求 -->
  <section>
    <div class="wrap">
      <div class="device-card reveal">
        <h3 data-zh="设备要求" data-en="Device requirements">设备要求</h3>
        <ul class="device-list">
          <li><span class="mark">✓</span><span data-zh="arm64（目前仅 arm64-v8a）" data-en="arm64 (currently arm64-v8a only)">arm64（目前仅 arm64-v8a）</span></li>
          <li><span class="mark">✓</span><span data-zh="Android 10（API 29）及以上" data-en="Android 10 (API 29) or newer">Android 10（API 29）及以上</span></li>
          <li><span class="mark">✓</span><span data-zh="免 root、免 Termux、免虚拟机" data-en="No root, no Termux, no VM">免 root、免 Termux、免虚拟机</span></li>
          <li><span class="mark">✓</span><span data-zh="首次启动需联网下载 Ubuntu rootfs" data-en="First launch downloads the Ubuntu rootfs">首次启动需联网下载 Ubuntu rootfs</span></li>
        </ul>
        <div class="verified">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M12 3l7 3v5c0 4.5-3 7.5-7 9-4-1.5-7-4.5-7-9V6z"/><path d="M9.5 12l2 2 3.5-4"/></svg>
          <span data-zh="已在红米 K70 Pro（Android 16）上完成自举验证" data-en="Self-hosting verified on Redmi K70 Pro (Android 16)">已在红米 K70 Pro（Android 16）上完成自举验证</span>
        </div>
      </div>
    </div>
  </section>

  <!-- 开源许可 -->
  <section class="license">
    <div class="wrap">
      <h2 class="reveal" data-zh="开源，免费" data-en="Open source, free">开源，免费</h2>
      <p class="reveal" data-zh="代码以木兰宽松许可证（MulanPSL-2.0）开源，完整构建、许可与版权声明都在仓库里。" data-en="Open-sourced under the MulanPSL-2.0 license; builds, licenses and credits all live in the repo.">代码以木兰宽松许可证（MulanPSL-2.0）开源，完整构建、许可与版权声明都在仓库里。</p>
      <div class="license-repos reveal">
        <a class="btn btn-primary" href="https://gitee.com/li_yu_jiang/PocketEnv" target="_blank" rel="noopener" data-zh="Gitee 源码" data-en="Source on Gitee">Gitee 源码</a>
        <a class="btn btn-ghost" href="https://github.com/liyujiang-gzu/PocketEnv" target="_blank" rel="noopener" data-zh="GitHub 源码" data-en="Source on GitHub">GitHub 源码</a>
      </div>
    </div>
  </section>

  <!-- 页脚 -->
  <footer class="footer">
    <div class="wrap">
      <div class="footer-inner">
        <div class="footer-col">
          <a class="f-brand" href="#"><img class="logo-on-light" src="/logo/logo.svg" alt="PocketEnv"><img class="logo-on-dark" src="/logo/logo-inverse.svg" alt=""><span data-zh="口袋环境（PocketEnv）" data-en="PocketEnv">口袋环境（PocketEnv）</span></a>
          <span style="color:var(--faint);font-size:0.85rem;" data-zh="口袋里完整的智能体开发环境" data-en="A complete agentic development environment in your pocket">口袋里完整的智能体开发环境</span>
        </div>
        <div class="footer-col">
          <h5 data-zh="下载" data-en="Download">下载</h5>
          <a href="/pro.html" data-zh="专业版" data-en="Pro edition">专业版</a>
          <a href="https://gitee.com/li_yu_jiang/PocketEnv/releases" target="_blank" rel="noopener" data-zh="Gitee Releases" data-en="Gitee Releases">Gitee Releases</a>
          <a href="https://github.com/liyujiang-gzu/PocketEnv/releases" target="_blank" rel="noopener" data-zh="GitHub Releases" data-en="GitHub Releases">GitHub Releases</a>
        </div>
        <div class="footer-col">
          <h5 data-zh="开源" data-en="Open source">开源</h5>
          <a href="https://gitee.com/li_yu_jiang/PocketEnv" target="_blank" rel="noopener" data-zh="Gitee 仓库" data-en="Gitee repo">Gitee 仓库</a>
          <a href="https://github.com/liyujiang-gzu/PocketEnv" target="_blank" rel="noopener" data-zh="GitHub 仓库" data-en="GitHub repo">GitHub 仓库</a>
        </div>
        <div class="footer-col">
          <h5 data-zh="法律" data-en="Legal">法律</h5>
          <a href="privacy.html" data-zh="隐私政策" data-en="Privacy policy">隐私政策</a>
          <a href="agreement.html" data-zh="用户服务协议" data-en="User agreement">用户服务协议</a>
        </div>
      </div>
      <div class="footer-bottom">
        <span data-zh="© 2026 口袋环境（PocketEnv）· MulanPSL-2.0" data-en="© 2026 PocketEnv · MulanPSL-2.0">© 2026 口袋环境（PocketEnv）· MulanPSL-2.0</span>
        <a href="mailto:1032694760@qq.com">gzu-liyujiang (1032694760@qq.com)</a>
      </div>
    </div>
  </footer>
</template>
