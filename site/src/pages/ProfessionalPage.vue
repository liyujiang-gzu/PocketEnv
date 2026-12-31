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
</script>

<template>
  <!-- 顶部导航 -->
  <SiteNav active="professional" />

  <!-- 首屏 -->
  <section class="hero pro-hero">
    <div class="wrap">
      <div class="hero-copy">
        <p class="eyebrow" data-zh="专业版" data-en="Pro edition">专业版</p>
        <h1 data-html="1" data-zh="少折腾环境，多专注<em>开发</em>" data-en="Less time fighting environments, more on <em>development</em>">少折腾环境，多专注<em>开发</em></h1>
        <p class="hero-lede" data-zh="社区版的全部能力，加上 人工审查台、GitHub 加速、LLM 统一配置、运维部署工具与底层运行时引擎切换。专业版同样免费，但不开源；没有广告，也没有内购。获取它只需为本项目做一点回馈，回馈后激活：把凭证发到作者邮箱即可获取专业版激活码。" data-en="Every community feature, plus the Manual review workbench, GitHub acceleration, unified LLM configuration, ops & deployment tools and runtime engine switching. Pro is also free, but not open source — no ads, no in-app purchases. Getting it only takes a little give-back to the project — give back to activate, then email the proof to the author for your Pro activation code.">社区版的全部能力，加上 人工审查台、GitHub 加速、LLM 统一配置、运维部署工具与底层运行时引擎切换。专业版同样免费，但不开源；没有广告，也没有内购。获取它只需为本项目做一点回馈，回馈后激活：把凭证发到作者邮箱即可获取专业版激活码。</p>
        <div class="hero-cta">
          <a class="btn btn-primary" href="https://gitee.com/li_yu_jiang/PocketEnv/releases" target="_blank" rel="noopener">
            <span data-zh="Gitee 下载" data-en="Gitee release">Gitee 下载</span>
          </a>
          <a class="btn btn-ghost" href="https://github.com/liyujiang-gzu/PocketEnv/releases" target="_blank" rel="noopener">
            <span data-zh="GitHub 下载" data-en="GitHub release">GitHub 下载</span>
          </a>
          <a class="btn btn-ghost" href="#activate" data-zh="获取激活码" data-en="Get activation code">获取激活码</a>
          <p class="dl-note" data-zh="在 Releases 页面选择文件名带 -pro.apk 的安装包；与社区版同签名，可直接覆盖安装，环境与数据保留。安装后在设置页输入激活码即可开启 Pro 能力。" data-en="On the Releases page, pick the APK whose name ends with -pro.apk. It shares the community build's signature, so it installs over it and keeps your environment and data. Then enter your activation code in settings to enable Pro features.">在 Releases 页面选择文件名带 -pro.apk 的安装包；与社区版同签名，可直接覆盖安装，环境与数据保留。安装后在设置页输入激活码即可开启 Pro 能力。</p>
        </div>
      </div>
    </div>
  </section>

  <!-- 专业能力 -->
  <section>
    <div class="wrap">
      <div class="sec-head reveal">
        <p class="eyebrow" data-zh="社区版全部能力" data-en="Everything in community">社区版全部能力</p>
        <h2 data-zh="再加五项专业能力" data-en="Plus five Pro capabilities">再加五项专业能力</h2>
        <p data-zh="专业版不是另一款应用：它就是 PocketEnv，只是多了五项让代码审查更稳健、国内下载更顺畅、模型配置更省心、运维部署更容易、底层运行时引擎切换更灵活的能力。" data-en="Pro is not another app — it is PocketEnv with five extra capabilities that make code review more robust, downloads in China smoother, LLM setup easier, ops deployment easier and runtime engine switching more flexible.">专业版不是另一款应用：它就是 PocketEnv，只是多了五项让代码审查更稳健、国内下载更顺畅、模型配置更省心、运维部署更容易、底层运行时引擎切换更灵活的能力。</p>
      </div>
      <div class="pro-grid">
        <article class="pro-card reveal">
          <span class="pro-pill">PRO</span>
          <h3 data-zh="人工审查台" data-en="Manual review workbench">人工审查台</h3>
          <p data-zh="在 AI 编码之后多一层人工审查流程，智能体改了什么、哪里最危险，一眼看清。" data-en="A human review layer after AI coding: see exactly what the agent changed and where the risk is.">在 AI 编码之后多一层人工审查流程，智能体改了什么、哪里最危险，一眼看清。</p>
          <ul class="pro-list">
            <li data-zh="风险分级与「只看高风险」过滤" data-en="Risk grading and a high-risk-only filter">风险分级与「只看高风险」过滤</li>
            <li data-zh="逐块标记已审 / 有疑问 / 跳过，带审查进度" data-en="Mark each hunk reviewed, questioned or skipped, with progress">逐块标记已审 / 有疑问 / 跳过，带审查进度</li>
            <li data-zh="可选审查基线：只看自某次提交以来的改动" data-en="Optional review baseline: only changes since a given commit">可选审查基线：只看自某次提交以来的改动</li>
            <li data-zh="提交前质量门禁，单 hunk 可直接问 AI" data-en="Pre-commit quality gate, plus ask-AI on a single hunk">提交前质量门禁，单 hunk 可直接问 AI</li>
          </ul>
        </article>
        <article class="pro-card reveal">
          <span class="pro-pill">PRO</span>
          <h3 data-zh="GitHub 加速" data-en="GitHub acceleration">GitHub 加速</h3>
          <p data-zh="GitHub 加速为国内网络准备：Release、Raw、Archive、Gist 与 git clone 统一定向到可配置的加速节点，可能改善连通性。" data-en="Built for networks in China: Release, Raw, Archive, Gist and git clone are all routed through configurable acceleration nodes, which may improve connectivity.">GitHub 加速为国内网络准备：Release、Raw、Archive、Gist 与 git clone 统一定向到可配置的加速节点，可能改善连通性。</p>
          <ul class="pro-list">
            <li data-zh="预置若干公共加速节点，一键切换，随时可切回直连" data-en="Preset public acceleration nodes, one-tap switching, and return to direct at any time">预置若干公共加速节点，一键切换，随时可切回直连</li>
            <li data-zh="支持完全自定义：填入任意代理前缀即可使用，自建、自建反代、第三方节点均可" data-en="Fully customizable: enter any proxy prefix — self-hosted, self-built reverse proxy or third-party nodes all work">支持完全自定义：填入任意代理前缀即可使用，自建、自建反代、第三方节点均可</li>
            <li data-zh="git clone / fetch 与 curl / wget 统一改写，安装脚本无需逐个适配" data-en="git clone / fetch and curl / wget rewritten centrally; install scripts need no changes">git clone / fetch 与 curl / wget 统一改写，安装脚本无需逐个适配</li>
            <li data-zh="设置页一键关闭，全部改写立即失效" data-en="Turn it off in settings and all rewrites stop immediately">设置页一键关闭，全部改写立即失效</li>
          </ul>
        </article>
        <article class="pro-card reveal">
          <span class="pro-pill">PRO</span>
          <h3 data-zh="LLM 统一配置" data-en="Unified LLM configuration">LLM 统一配置</h3>
          <p data-zh="一处配置，处处复用：在设置页统一填写各模型供应商的 API 地址与密钥，所有已装编程智能体自动适配并复用。" data-en="Configure once, reuse everywhere: set API endpoints and keys for each model provider in one place, and all installed coding agents adapt and reuse them automatically.">一处配置，处处复用：在设置页统一填写各模型供应商的 API 地址与密钥，所有已装编程智能体自动适配并复用。</p>
          <ul class="pro-list">
            <li data-zh="统一管理各模型供应商的 API 地址与密钥" data-en="Manage API endpoints and keys for every provider in one place">统一管理各模型供应商的 API 地址与密钥</li>
            <li data-zh="自动适配各种编程智能体，无需逐个修改配置" data-en="Automatically adapts to coding agents, no per-agent config edits">自动适配各种编程智能体，无需逐个修改配置</li>
            <li data-zh="一处更新，所有已装智能体同步生效" data-en="Update once and every installed agent picks it up">一处更新，所有已装智能体同步生效</li>
          </ul>
        </article>
        <article class="pro-card reveal">
          <span class="pro-pill">PRO</span>
          <h3 data-zh="运维部署工具" data-en="Ops &amp; deployment tools">运维部署工具</h3>
          <p data-zh="把常用运维工具集中到环境页：DNS 与本地证书、自动化部署与配置管理、CI 运行器等，按需安装集成使用。" data-en="Bring common ops tools into one place: DNS and local certificates, automated deployment and config management, CI runners and more — install and integrate on demand.">把常用运维工具集中到环境页：DNS 与本地证书、自动化部署与配置管理、CI 运行器等，按需安装集成使用。</p>
          <ul class="pro-list">
            <li data-zh="dnsmasq：轻量 DNS 与 DHCP 服务" data-en="dnsmasq: lightweight DNS and DHCP service">dnsmasq：轻量 DNS 与 DHCP 服务</li>
            <li data-zh="mkcert：本地受信任 HTTPS 证书，零配置自签本地 CA" data-en="mkcert: locally trusted HTTPS certificates with a zero-config local CA">mkcert：本地受信任 HTTPS 证书，零配置自签本地 CA</li>
            <li data-zh="自动化部署与配置管理（pyinfra、Ansible）" data-en="Automated deployment and configuration management (pyinfra, Ansible)">自动化部署与配置管理（pyinfra、Ansible）</li>
            <li data-zh="CI/CD 与发布验证（Woodpecker、Rehearse、actrun）" data-en="CI/CD and release verification (Woodpecker, Rehearse, actrun)">CI/CD 与发布验证（Woodpecker、Rehearse、actrun）</li>
          </ul>
        </article>
        <article class="pro-card reveal">
          <span class="pro-pill">PRO</span>
          <h3 data-zh="底层运行时引擎切换" data-en="Runtime engine switching">底层运行时引擎切换</h3>
          <p data-zh="随时关注上游新技术，免 root 运行完整 Ubuntu 的底层运行时引擎可切换为性能更强劲的。" data-en="Always tracking new upstream technology, the root-free engine behind a full Ubuntu can be switched to a more powerful one.">随时关注上游新技术，免 root 运行完整 Ubuntu 的底层运行时引擎可切换为性能更强劲的。</p>
          <ul class="pro-list">
            <li data-zh="默认 tawcroot，可选对接外部 PRoot（用户自备），亦可切换 Cortex 等候选引擎" data-en="tawcroot by default, optional external PRoot (user-supplied), or switch to Cortex and other candidates">默认 tawcroot，可选对接外部 PRoot（用户自备），亦可切换 Cortex 等候选引擎</li>
            <li data-zh="引擎按需下载，不随 APK 分发——APK 不含 GPL/专有原生库" data-en="engines download on demand, never bundled — the APK carries no GPL or proprietary native libraries">引擎按需下载，不随 APK 分发——APK 不含 GPL/专有原生库</li>
            <li data-zh="后续会适配更多兼容性好、性能强劲的引擎" data-en="more engines with great compatibility and performance will be adapted over time">后续会适配更多兼容性好、性能强劲的引擎</li>
            <li data-zh="社区版固定 PRoot，专业版才可切换" data-en="community stays on PRoot; only Pro can switch">社区版固定 PRoot，专业版才可切换</li>
          </ul>
        </article>
      </div>
    </div>
  </section>

  <!-- 版本对比 -->
  <section class="scene">
    <div class="wrap">
      <div class="sec-head reveal">
        <p class="eyebrow" data-zh="版本对比" data-en="Compare editions">版本对比</p>
        <h2 data-zh="只差五项能力，均不设付费墙" data-en="Five capabilities apart, no paywall for either">只差五项能力，均不设付费墙</h2>
      </div>
      <table class="compare reveal">
        <thead>
          <tr>
            <th data-zh="功能" data-en="Feature">功能</th>
            <th data-zh="社区版" data-en="Community">社区版</th>
            <th data-zh="专业版" data-en="Pro">专业版</th>
          </tr>
        </thead>
        <tbody>
          <tr>
            <td data-zh="完整的智能体编程环境" data-en="A complete agentic coding environment">完整的智能体编程环境</td>
            <td class="yes">✓</td>
            <td class="yes">✓</td>
          </tr>
          <tr>
            <td data-zh="人工审查台" data-en="Manual review workbench">人工审查台</td>
            <td class="no">—</td>
            <td class="yes">✓</td>
          </tr>
          <tr>
            <td data-zh="GitHub 加速" data-en="GitHub acceleration">GitHub 加速</td>
            <td class="no">—</td>
            <td class="yes">✓</td>
          </tr>
          <tr>
            <td data-zh="LLM 统一配置" data-en="Unified LLM configuration">LLM 统一配置</td>
            <td class="no">—</td>
            <td class="yes">✓</td>
          </tr>
          <tr>
            <td data-zh="运维部署工具" data-en="Ops &amp; deployment tools">运维部署工具</td>
            <td class="no">—</td>
            <td class="yes">✓</td>
          </tr>
          <tr>
            <td data-zh="底层运行时引擎切换" data-en="Runtime engine switching">底层运行时引擎切换</td>
            <td class="no">—</td>
            <td class="yes">✓</td>
          </tr>
          <tr>
            <td data-zh="获取方式" data-en="How to get">获取方式</td>
            <td data-zh="直接安装" data-en="Install directly">直接安装</td>
            <td data-zh="回馈后激活" data-en="Activated after give-back">回馈后激活</td>
          </tr>
          <tr>
            <td data-zh="源码" data-en="Source">源码</td>
            <td data-zh="开源（MulanPSL-2.0）" data-en="Open source (MulanPSL-2.0)">开源（MulanPSL-2.0）</td>
            <td data-zh="不开源" data-en="Not open source">不开源</td>
          </tr>
        </tbody>
      </table>
    </div>
  </section>

  <!-- 承诺 -->
  <section class="priv">
    <div class="wrap">
      <div class="sec-head reveal">
        <p class="eyebrow" data-zh="我们的底线" data-en="Our bottom line">我们的底线</p>
        <h2 data-zh="不设付费墙" data-en="No paywall">不设付费墙</h2>
        <p data-zh="专业版不定价、不订阅、不内购；我们接受任意金额的回馈，但它不是购买，不回馈也能通过贡献或宣传获得激活码。" data-en="Pro is not priced, has no subscriptions and no in-app purchases. We accept give-back of any amount, but it is not a purchase — you can also get an activation code through contributions or promotion.">专业版不定价、不订阅、不内购；我们接受任意金额的回馈，但它不是购买，不回馈也能通过贡献或宣传获得激活码。</p>
      </div>
      <div class="priv-grid">
        <div class="priv-card reveal"><h4 data-zh="无广告" data-en="No ads">无广告</h4><p data-zh="没有开屏广告、没有信息流、没有推广弹窗。" data-en="No splash ads, no feed, no promo pop-ups.">没有开屏广告、没有信息流、没有推广弹窗。</p></div>
        <div class="priv-card reveal"><h4 data-zh="不设付费墙" data-en="No paywall">不设付费墙</h4><p data-zh="专业版不设付费墙，也不靠广告或卖数据赚钱。" data-en="Pro has no paywall, and makes nothing from ads or data.">专业版不设付费墙，也不靠广告或卖数据赚钱。</p></div>
        <div class="priv-card reveal"><h4 data-zh="数据边界" data-en="Data boundaries">数据边界</h4><p data-zh="本地运行，数据存本机；仅代理与 LLM 请求经第三方转发。" data-en="Runs locally with data stored on-device; only proxy and LLM requests go through third parties.">本地运行，数据存本机；仅代理与 LLM 请求经第三方转发。</p></div>
        <div class="priv-card reveal"><h4 data-zh="随时回到社区版" data-en="Back to community anytime">随时回到社区版</h4><p data-zh="专业版与社区版同签名，可覆盖安装，也可随时装回社区版。" data-en="Pro shares the community signature, so you can install either over the other at any time.">专业版与社区版同签名，可覆盖安装，也可随时装回社区版。</p></div>
      </div>
    </div>
  </section>

  <!-- 为什么不开源 -->
  <section>
    <div class="wrap">
      <div class="sec-head reveal">
        <p class="eyebrow" data-zh="为什么不开源" data-en="Why closed source">为什么不开源</p>
        <h2 data-zh="开发有成本，需要保障可持续性" data-en="Development has costs — we need to keep it sustainable">开发有成本，需要保障可持续性</h2>
        <p data-zh="PocketEnv 是个人项目：社区版在 Gitee 及 GitHub 已经完整开放源代码，专业版只是把作者投入最大的五项能力留给愿意为本项目提供回馈的用户。" data-en="PocketEnv is a personal project: the community edition is fully open-sourced on Gitee and GitHub, while Pro keeps the five most expensive capabilities for users willing to give back to the project.">PocketEnv 是个人项目：社区版在 Gitee 及 GitHub 已经完整开放源代码，专业版只是把作者投入最大的五项能力留给愿意为本项目提供回馈的用户。</p>
      </div>
      <ol class="pro-steps">
        <li class="reveal">
          <h4 data-zh="研发成本" data-en="R&amp;D cost">研发成本</h4>
          <p data-zh="作者通过指挥 AI 智能体来编码、调试、重构，这个过程中持续消耗大模型费用。" data-en="The author directs AI agents to write, debug and refactor code, which continuously consumes paid model credits.">作者通过指挥 AI 智能体来编码、调试、重构，这个过程中持续消耗大模型费用。</p>
        </li>
        <li class="reveal">
          <h4 data-zh="时间成本" data-en="Time cost">时间成本</h4>
          <p data-zh="个人开发者没有商业团队，问题处理、文档编写与功能迭代全部由作者利用业余时间承担。" data-en="As an individual developer with no commercial team, the author handles issue triage, documentation and feature iterations in spare time.">个人开发者没有商业团队，问题处理、文档编写与功能迭代全部由作者利用业余时间承担。</p>
        </li>
        <li class="reveal">
          <h4 data-zh="价值交换" data-en="Value exchange">价值交换</h4>
          <p data-zh="开源不等于免费劳动。专业能力只设一道很轻的门槛：回馈后激活，任选其一（见下方说明）。通过回馈换激活促进社区共建，建立一个最小的可持续闭环。" data-en="Open source does not mean free labor. Pro capabilities have only one light gate: give back to activate — choose any option below. Give-back activation supports community co-building and forms a minimal sustainable loop.">开源不等于免费劳动。专业能力只设一道很轻的门槛：回馈后激活，任选其一（见下方说明）。通过回馈换激活促进社区共建，建立一个最小的可持续闭环。</p>
        </li>
      </ol>
    </div>
  </section>

  <!-- 下载引导 -->
  <section class="license" id="activate">
    <div class="wrap">
      <h2 class="reveal" data-zh="激活专业版" data-en="Activate Pro">激活专业版</h2>
      <p class="reveal" data-zh="下载 -pro.apk 覆盖安装后：① 打开设置页查看设备码；② 回馈任选其一（形式不限，不限于赞赏）：有效的代码贡献或 PR、文档或教程、在社交媒体发布含实机截图或演示的图文视频、微信赞赏任意金额；顺手点 Star 欢迎，但不作凭证。将截图凭证连同设备码发送到作者邮箱 {email}；③ 作者回复专业版激活码，输入后即可开启 Pro 能力。想回到社区版时，再安装 -oss.apk 即可。" data-en="Install the -pro.apk over your current build, then: 1) open settings to see your device code; 2) give back to activate (any form counts, not just donations): contribute valid code or a PR, write docs or tutorials, post text/image/video on social media with real-device screenshots or a demo, or tip any amount via WeChat; a star is welcome but does not count as proof. Email a screenshot along with your device code to {email}; 3) enter the Pro activation code the author replies with. Install -oss.apk to switch back to the community edition.">下载 -pro.apk 覆盖安装后：① 打开设置页查看设备码；② 回馈任选其一（形式不限，不限于赞赏）：有效的代码贡献或 PR、文档或教程、在社交媒体发布含实机截图或演示的图文视频、微信赞赏任意金额；顺手点 Star 欢迎，但不作凭证。将截图凭证连同设备码发送到作者邮箱 {email}；③ 作者回复专业版激活码，输入后即可开启 Pro 能力。想回到社区版时，再安装 -oss.apk 即可。</p>
      <p class="dl-note reveal" data-zh="激活规则：一个微信号/邮箱对应一个设备绑定，不重复发放；换机可申请一次解绑，说明原因即可；已激活用户可直接领取后续更新，无需重复回馈；专业版功能随版本可能调整，不承诺永久不变。" data-en="Activation rules: one WeChat ID or email maps to one device binding and is not issued repeatedly; changing devices allows one unbind request with a brief reason; activated users can get subsequent updates directly without another give-back; Pro features may change between versions and are not guaranteed to remain unchanged forever.">激活规则：一个微信号/邮箱对应一个设备绑定，不重复发放；换机可申请一次解绑，说明原因即可；已激活用户可直接领取后续更新，无需重复回馈；专业版功能随版本可能调整，不承诺永久不变。</p>
      <p class="dl-note reveal" data-zh="授权边界：专业版以源代码形式不开放，APK 仅供个人使用，禁止再分发与二次打包销售。" data-en="License boundary: Pro is not distributed in source form; the APK is for personal use only and may not be redistributed or repackaged for sale.">授权边界：专业版以源代码形式不开放，APK 仅供个人使用，禁止再分发与二次打包销售。</p>
      <div class="license-repos reveal">
        <a class="btn btn-primary" href="https://gitee.com/li_yu_jiang/PocketEnv/releases" target="_blank" rel="noopener" data-zh="Gitee 发行版" data-en="Gitee Releases">Gitee 发行版</a>
        <a class="btn btn-ghost" href="https://github.com/liyujiang-gzu/PocketEnv/releases" target="_blank" rel="noopener" data-zh="GitHub Releases" data-en="GitHub Releases">GitHub Releases</a>
      </div>
      <p class="dl-note reveal" data-zh="需要 arm64 Android 10（API 29）及以上；32 位设备与 Android 9 及以下因未适配而无法运行。rootfs 延后下载，可选快速源（约 30 MB），下载失败可在安装页重试或切换下载源。" data-en="Requires arm64 Android 10 (API 29) or newer; 32-bit devices and Android 9 or older are not supported due to lack of adaptation. The rootfs is downloaded later from selectable fast mirrors (about 30 MB); if the download fails, retry or switch download sources on the install page.">需要 arm64 Android 10（API 29）及以上；32 位设备与 Android 9 及以下因未适配而无法运行。rootfs 延后下载，可选快速源（约 30 MB），下载失败可在安装页重试或切换下载源。</p>
      <figure class="sponsor-qr reveal">
        <img src="/sponsor/wechat.jpg" alt="微信赞赏码" loading="lazy">
        <figcaption data-zh="微信赞赏" data-en="WeChat tip">微信赞赏</figcaption>
      </figure>
    </div>
  </section>

  <!-- 页脚 -->
  <SiteFooter />
</template>
