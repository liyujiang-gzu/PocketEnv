/*
 * Copyright (c) 2026 gzu-liyujiang (1032694760@qq.com)
 * PocketEnv is licensed under Mulan PSL v2.
 * You can use this software according to the terms and conditions of the Mulan
 * PSL v2.
 * You may obtain a copy of Mulan PSL v2 at:
 *          http://license.coscl.org.cn/MulanPSL2
 * THIS SOFTWARE IS PROVIDED ON AN "AS IS" BASIS, WITHOUT WARRANTIES OF ANY
 * KIND, EITHER EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO
 * NON-INFRINGEMENT, MERCHANTABILITY OR FIT FOR A PARTICULAR PURPOSE.
 * See the Mulan PSL v2 for more details.
 */

<script setup lang="ts">
import { onMounted } from 'vue'
import SiteFooter from '../components/SiteFooter.vue'
import SiteNav from '../components/SiteNav.vue'
import { restoreLang } from '../composables/useI18n'
import { restoreTheme } from '../composables/useTheme'
import { initReveal } from '../composables/useReveal'

// 正文由 SSG 预渲染为静态 HTML；Vue 仅接管语言/主题/滚动显现等交互。
onMounted(() => {
  restoreLang()
  restoreTheme()
  initReveal()
})

/** 「怎么选」场景条目。 */
const picks: Array<{ need: { zh: string; en: string }; pick: { zh: string; en: string } }> = [
  { need: { zh: '想按需安装，自由搭建智能编程环境，不想踩坑', en: 'Want on-demand installs to freely build an agentic coding environment, without the pitfalls' }, pick: { zh: 'PocketEnv', en: 'PocketEnv' } },
  { need: { zh: '只要 DeepSeek Harness，且环境工具想全内置', en: 'Only DeepSeek Harness, and want a fully built-in environment and tools' }, pick: { zh: 'DSHA', en: 'DSHA' } },
  { need: { zh: '只要 Claude Code / DSH / Antigravity，且要轻', en: 'Just Claude Code, DSH and Antigravity, and lightweight' }, pick: { zh: 'MobileHarness', en: 'MobileHarness' } },
  { need: { zh: '要最大自由度，学习 Linux，接受踩坑', en: 'Maximum freedom, okay with tinkering and pitfalls' }, pick: { zh: 'Termux+proot-distro', en: 'Termux+proot-distro' } },
  { need: { zh: '代码编辑器优先，终端只做补充', en: 'Code editor first, terminal as a bonus' }, pick: { zh: 'Acode', en: 'Acode' } },
  { need: { zh: '只想跑一个 Linux 发行版，需要可视化桌面', en: 'Just run a Linux distro, with a visual desktop' }, pick: { zh: 'Andronix / UserLAnd', en: 'Andronix / UserLAnd' } },
  { need: { zh: '要在手机上构建 APK，获得极致的安卓开发体验', en: 'Build APKs on the phone for the ultimate Android development experience' }, pick: { zh: 'AIDE+', en: 'AIDE+' } },
]

/** 来源：官方仓库/文档/商店页（仅列已核实的链接，存疑者不臆测链接）。 */
const sources: Array<{ name: string; href?: string }> = [
  { name: 'PocketEnv', href: 'https://github.com/liyujiang-gzu/PocketEnv' },
  { name: 'DSHA', href: 'https://github.com/DSH-APP/DSHA' },
  { name: 'MobileHarness', href: 'https://github.com/techjarves/Mobile-Harness' },
  { name: 'OpenCode Mobile', href: 'https://opencode.ai/zh/mobile' },
  { name: 'AntiGem', href: 'https://github.com/antigem/antigem' },
  { name: 'Buddy', href: 'https://github.com/ghorbelhamdi/buddy-android' },
  { name: 'cl0udly', href: 'https://github.com/mistqkw/cl0udly-mobile' },
  { name: 'Horus', href: 'https://github.com/scarif-labs/horus' },
  { name: 'Termux', href: 'https://github.com/termux/termux-app' },
  { name: 'Andronix', href: 'https://andronix.app' },
  { name: 'UserLAnd', href: 'https://github.com/CypherpunkArmory/UserLAnd' },
  { name: 'Acode', href: 'https://github.com/deadlyjack/Acode' },
  { name: 'AIDE+', href: 'https://github.com/AndroidIDE-CN/AIDE-Plus' },
  { name: 'Spck Editor', href: 'https://spck.io/' },
]
</script>

<template>
  <!-- 顶部导航 -->
  <SiteNav active="compare" />

  <!-- 首屏 -->
  <section class="hero">
    <div class="wrap">
      <div class="hero-copy">
        <p class="eyebrow" data-zh="横向对比" data-en="Side-by-side">横向对比</p>
        <h1 data-zh="同样想手机上跑智能体或 Linux 环境" data-en="Want to run agents or Linux on your phone?">同样想手机上跑智能体或 Linux 环境</h1>
        <p class="hero-lede" data-zh="PocketEnv 是免 root 运行完整 Ubuntu 24.04 + 多智能体集成开发环境，APK 约 3MB，可选快速源，并针对国内网络与软件源优化。下面直接说明核心差异化和相对竞品优势。" data-en="PocketEnv is a root-free full Ubuntu 24.04 plus an integrated multi-agent development environment — a ~3MB APK with selectable fast mirrors, optimized for networks and package sources in China. Below is a direct look at core differentiation and advantages over peers.">PocketEnv 是免 root 运行完整 Ubuntu 24.04 + 多智能体集成开发环境，APK 约 3MB，可选快速源，并针对国内网络与软件源优化。下面直接说明核心差异化和相对竞品优势。</p>
        <div class="hero-cta">
          <a class="btn btn-primary" href="https://gitee.com/li_yu_jiang/PocketEnv/releases" target="_blank" rel="noopener">
            <span data-zh="Gitee 下载" data-en="Get it on Gitee">Gitee 下载</span>
          </a>
          <a class="btn btn-ghost" href="https://github.com/liyujiang-gzu/PocketEnv/releases" target="_blank" rel="noopener">
            <span data-zh="GitHub 下载" data-en="Get it on GitHub">GitHub 下载</span>
          </a>
        </div>
      </div>
    </div>
  </section>

  <!-- 核心差异化 -->
  <section class="compare-section">
    <div class="wrap">
      <div class="sec-head reveal">
        <p class="eyebrow" data-zh="核心差异化" data-en="Core differentiation">核心差异化</p>
        <h2 data-zh="不是单个智能体，也不是单个编辑器" data-en="Not a single agent, not just an editor">不是单个智能体，也不是单个编辑器</h2>
        <p data-zh="PocketEnv 把完整 Ubuntu、多智能体、开发工具链、国内网络优化和专业版审查交付闭环，做成一部手机上的开箱即用开发环境。" data-en="PocketEnv turns a complete Ubuntu, multiple agents, a full toolchain, China-friendly networking and a Pro review/delivery loop into an out-of-the-box development environment on one phone.">PocketEnv 把完整 Ubuntu、多智能体、开发工具链、国内网络优化和专业版审查交付闭环，做成一部手机上的开箱即用开发环境。</p>
      </div>
      <div class="diff-grid">
        <article class="diff-card reveal">
          <span class="ck">✓</span>
          <h3 data-zh="完整开发环境" data-en="Complete development environment">完整开发环境</h3>
          <p data-zh="完整 Ubuntu 24.04、16+ 个智能体（持续增加更多支持）、主流语言运行时、数据库、Git 源码控制、SSH/FTP 与 MCP/技能包；Web（Vue 3 / TypeScript）与 Android（Kotlin）开发均为一等公民，免 root、免 Termux、免虚拟机、免远程电脑。" data-en="Complete Ubuntu 24.04, 16+ agents (more on the way), mainstream runtimes, databases, Git source control, SSH/FTP and MCP/skill packs; Web (Vue 3 / TypeScript) and Android (Kotlin) are first-class workflows — no root, no Termux, no VM, no remote computer.">完整 Ubuntu 24.04、16+ 个智能体（持续增加更多支持）、主流语言运行时、数据库、Git 源码控制、SSH/FTP 与 MCP/技能包；Web（Vue 3 / TypeScript）与 Android（Kotlin）开发均为一等公民，免 root、免 Termux、免虚拟机、免远程电脑。</p>
        </article>
        <article class="diff-card reveal">
          <span class="ck">✓</span>
          <h3 data-zh="轻量安装，延后下载" data-en="Light install, deferred download">轻量安装，延后下载</h3>
          <p data-zh="APK 约 3MB；rootfs 不预装进包，安装后延后下载，可选快速源，下载失败可重试或切换下载源。" data-en="About 3MB APK; the rootfs is not bundled and is downloaded later from selectable fast mirrors, with retry or source switching if it fails.">APK 约 3MB；rootfs 不预装进包，安装后延后下载，可选快速源，下载失败可重试或切换下载源。</p>
        </article>
        <article class="diff-card reveal">
          <span class="ck">✓</span>
          <h3 data-zh="专注开发与创作" data-en="Focused on development and creation">专注开发与创作</h3>
          <p data-zh="不做手机自动化，不申请无障碍、悬浮窗、所有文件访问等额外权限，把能力集中在编码、调试、构建、审查与创作工作流。" data-en="No phone automation and no accessibility, overlay or all-files access permissions — capabilities stay focused on coding, debugging, building, reviewing and creation workflows.">不做手机自动化，不申请无障碍、悬浮窗、所有文件访问等额外权限，把能力集中在编码、调试、构建、审查与创作工作流。</p>
        </article>
        <article class="diff-card reveal">
          <span class="ck">✓</span>
          <h3 data-zh="国内网络优化" data-en="Optimized for networks in China">国内网络优化</h3>
          <p data-zh="APT/npm/PyPI/Go/composer 国内镜像、rootfs 多源回退，专业版提供 GitHub 加速，减少首次环境搭建和依赖安装卡顿。" data-en="China mirrors for APT/npm/PyPI/Go/composer, multi-source rootfs fallback and Pro GitHub acceleration reduce friction in initial setup and dependency installs.">APT/npm/PyPI/Go/composer 国内镜像、rootfs 多源回退，专业版提供 GitHub 加速，减少首次环境搭建和依赖安装卡顿。</p>
        </article>
        <article class="diff-card reveal">
          <span class="ck">✓</span>
          <h3 data-zh="本地优先，数据可控" data-en="Local-first and data in your hands">本地优先，数据可控</h3>
          <p data-zh="无账号、无遥测、默认本地运行；LLM 统一配置、GitHub 加速与代理请求按你的配置发送。" data-en="No account, no telemetry, local by default; unified LLM configuration, GitHub acceleration and proxy requests follow your setup.">无账号、无遥测、默认本地运行；LLM 统一配置、GitHub 加速与代理请求按你的配置发送。</p>
        </article>
      </div>
    </div>
  </section>

  <!-- 相对竞品优势 -->
  <section class="scene">
    <div class="wrap">
      <div class="sec-head reveal">
        <p class="eyebrow" data-zh="相对竞品优势" data-en="Advantages over peers">相对竞品优势</p>
        <h2 data-zh="把零散拼装，变成一个开箱即用的环境" data-en="From scattered pieces to an out-of-the-box environment">把零散拼装，变成一个开箱即用的环境</h2>
      </div>
      <div class="adv-grid">
        <article class="adv-card reveal">
          <span class="ck">✓</span>
          <h3 data-zh="对比单一智能体启动器" data-en="Versus single-agent launchers">对比单一智能体启动器</h3>
          <p data-zh="DSHA、MobileHarness、cl0udly、Horus 等通常围绕单个或少数 CLI；PocketEnv 内置 16+ 个智能体并持续增加更多支持，同时补齐语言运行时、数据库、Git 审查、SSH/FTP 与专业审查能力。" data-en="DSHA, MobileHarness, cl0udly, Horus and peers usually center on one or a few CLIs; PocketEnv ships 16+ agents with more on the way, plus runtimes, databases, Git review, SSH/FTP and Professional review capabilities.">DSHA、MobileHarness、cl0udly、Horus 等通常围绕单个或少数 CLI；PocketEnv 内置 16+ 个智能体并持续增加更多支持，同时补齐语言运行时、数据库、Git 审查、SSH/FTP 与专业审查能力。</p>
        </article>
        <article class="adv-card reveal">
          <span class="ck">✓</span>
          <h3 data-zh="对比手机自动化型产品" data-en="Versus phone-automation products">对比手机自动化型产品</h3>
          <p data-zh="Buddy、AntiGem 等强调操作手机与多 CLI 编排；PocketEnv 明确不做手机自动化，专注开发与创作，权限面更小、目标更聚焦。" data-en="Buddy, AntiGem and peers emphasize controlling the phone and multi-CLI orchestration; PocketEnv deliberately skips phone automation and focuses on development and creation with a smaller permission surface.">Buddy、AntiGem 等强调操作手机与多 CLI 编排；PocketEnv 明确不做手机自动化，专注开发与创作，权限面更小、目标更聚焦。</p>
        </article>
        <article class="adv-card reveal">
          <span class="ck">✓</span>
          <h3 data-zh="对比手机 Linux 底座" data-en="Versus mobile Linux runtimes">对比手机 Linux 底座</h3>
          <p data-zh="Termux、Andronix、UserLAnd 提供 Linux 底座，但需要自己折腾并踩坑配环境；PocketEnv 同样按需安装，但已预置避坑配置，一键装好即可使用。" data-en="Termux, Andronix and UserLAnd provide a Linux base but leave setup tinkering and pitfalls to you; PocketEnv also installs on demand, but ships preconfigured safeguards for one-tap setup.">Termux、Andronix、UserLAnd 提供 Linux 底座，但需要自己折腾并踩坑配环境；PocketEnv 同样按需安装，但已预置避坑配置，一键装好即可使用。</p>
        </article>
        <article class="adv-card reveal">
          <span class="ck">✓</span>
          <h3 data-zh="对比手机原生 IDE" data-en="Versus mobile native IDEs">对比手机原生 IDE</h3>
          <p data-zh="Acode、AIDE+、Spck 等以编辑器或 Android 构建为中心；PocketEnv 以智能体工作流为中心，同时提供完整 Linux 开发栈和交付审查，代码编辑器只是顺手附带的。" data-en="Acode, AIDE+ and Spck center on editors or Android builds; PocketEnv centers on agent workflows while also providing a full Linux stack and delivery review, the code editor is just a nice-to-have extra.">Acode、AIDE+、Spck 等以编辑器或 Android 构建为中心；PocketEnv 以智能体工作流为中心，同时提供完整 Linux 开发栈和交付审查，代码编辑器只是顺手附带的。</p>
        </article>
        <article class="adv-card reveal">
          <span class="ck">✓</span>
          <h3 data-zh="对比远程控制 App" data-en="Versus remote-control apps">对比远程控制 App</h3>
          <p data-zh="OpenCode Mobile、Qoder Mobile 等远程方案依赖电脑常开；PocketEnv 在手机本机独立运行完整环境，不依赖电脑。" data-en="Remote options such as OpenCode Mobile, Qoder Mobile depend on a computer staying on; PocketEnv runs the full environment independently on the phone, no PC.">OpenCode Mobile、Qoder Mobile 等远程方案依赖电脑常开；PocketEnv 在手机本机独立运行完整环境，不依赖电脑。</p>
        </article>
        <article class="adv-card reveal">
          <span class="ck">✓</span>
          <h3 data-zh="对比国内使用体验" data-en="Versus general network experience">对比国内使用体验</h3>
          <p data-zh="针对国内网络做镜像、多源回退与 GitHub 加速，减少首次环境搭建和依赖安装卡顿。" data-en="China-focused mirrors, multi-source fallback and GitHub acceleration reduce friction in first setup and dependency installs.">针对国内网络做镜像、多源回退与 GitHub 加速，减少首次环境搭建和依赖安装卡顿。</p>
        </article>
      </div>
    </div>
  </section>

  <!-- 怎么选 -->
  <section class="scene">
    <div class="wrap">
      <div class="sec-head reveal">
        <p class="eyebrow" data-zh="怎么选" data-en="How to choose">怎么选</p>
        <h2 data-zh="按你的需求挑一个" data-en="Pick one by what you need">按你的需求挑一个</h2>
        <p data-zh="不同形态不是同一类东西。先看你要在哪个设备上干活、要不要手机里的智能体，再对号入座。" data-en="These form factors are not the same category. Decide where you want to work and whether you need on-device agents, then match the scenario.">不同形态不是同一类东西。先看你要在哪个设备上干活、要不要手机里的智能体，再对号入座。</p>
      </div>
      <div class="picks-grid">
        <article v-for="(it, i) in picks" :key="i" class="pick-card reveal">
          <p class="pick-need" :data-zh="it.need.zh" :data-en="it.need.en">{{ it.need.zh }}</p>
          <p class="pick-target" :data-zh="it.pick.zh" :data-en="it.pick.en">{{ it.pick.zh }}</p>
        </article>
      </div>
    </div>
  </section>

  <!-- 诚实说明与来源 -->
  <section>
    <div class="wrap">
      <div class="sec-head reveal">
        <p class="eyebrow" data-zh="诚实说明" data-en="Honest notes">诚实说明</p>
        <h2 data-zh="不同形态，不硬比；未披露，不臆测" data-en="Different form factors, not forced into one; undisclosed, not guessed">不同形态，不硬比；未披露，不臆测</h2>
      </div>
      <div class="honest-list">
        <p class="reveal" data-zh="① 手机里的编程智能体与手机 Linux 运行器、原生 IDE，是不同形态。PocketEnv 专注开发与创作，不做手机自动化；它把完整开发环境、智能体、审查、部署与运维集中到手机上，不与单一智能体、单一编辑器或手机自动化工具硬比。" data-en="1) On-phone coding agents, mobile Linux runtimes and native IDEs are different form factors. PocketEnv focuses on development and creation, not phone automation; it brings a complete development environment, agents, review, deployment and ops to the phone instead of competing head-on with single agents, single editors or phone-automation tools.">① 手机里的编程智能体与手机 Linux 运行器、原生 IDE，是不同形态。PocketEnv 专注开发与创作，不做手机自动化；它把完整开发环境、智能体、审查、部署与运维集中到手机上，不与单一智能体、单一编辑器或手机自动化工具硬比。</p>
        <p class="reveal" data-zh="② PRoot 这类免 root 机制在手机上都有性能税（ptrace I/O 开销），这不是某一家的缺点，而是「免 root 跑完整 Linux」的共同前提。PocketEnv、DSHA、Termux 都在同一前提下比较。" data-en="2) Root-free mechanisms like PRoot carry a performance tax on phones (ptrace I/O overhead) — a shared premise of running a full Linux without root, not a flaw of any one product. PocketEnv, DSHA and Termux are all compared under that same premise.">② PRoot 这类免 root 机制在手机上都有性能税（ptrace I/O 开销），这不是某一家的缺点，而是「免 root 跑完整 Linux」的共同前提。PocketEnv、DSHA、Termux 都在同一前提下比较。</p>
        <p class="reveal" data-zh="③ 数据事实截至 2026-12，来源为各项目官方仓库 / 官方文档 / 商店页；官方未披露的信息不做推测，内容会随各项目官方信息变化而修订。" data-en="3) Facts are as of 2026-12, sourced from each project’s official repo, docs and store page; undisclosed information is never guessed, and this page is revised as official info changes.">③ 数据事实截至 2026-12，来源为各项目官方仓库 / 官方文档 / 商店页；官方未披露的信息不做推测，内容会随各项目官方信息变化而修订。</p>
      </div>
      <ul class="source-list reveal">
        <li v-for="s in sources" :key="s.name">
          <a v-if="s.href" :href="s.href" target="_blank" rel="noopener">{{ s.name }}</a>
          <span v-else>{{ s.name }}</span>
        </li>
      </ul>
      <p class="source-note reveal" data-zh="注：以上均为已核实的官方仓库、文档或商店页。" data-en="Note: all entries above are verified official repos, docs or store pages.">注：以上均为已核实的官方仓库、文档或商店页。</p>
    </div>
  </section>

  <!-- 页脚 -->
  <SiteFooter />
</template>
